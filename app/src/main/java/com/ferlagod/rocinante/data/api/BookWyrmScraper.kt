/*
 * Rocinante - Cliente Android para BookWyrm
 * Copyright (C) 2026 ferlagod
 *
 * Este programa es software libre: usted puede redistribuirlo y/o modificarlo
 * bajo los términos de la Licencia Pública General GNU publicada
 * por la Fundación para el Software Libre, ya sea la versión 3
 * de la Licencia, o (a su elección) cualquier versión posterior.
 *
 * Este programa se distribuye con la esperanza de que sea útil, pero
 * SIN GARANTÍA ALGUNA; ni siquiera la garantía implícita
 * MERCANTIL o de APTITUD PARA UN PROPÓSITO DETERMINADO.
 * Consulte los detalles de la Licencia Pública General GNU para obtener
 * una información más detallada.
 *
 * Debería haber recibido una copia de la Licencia Pública General GNU
 * junto a este programa.
 * En caso contrario, consulte <https://www.gnu.org/licenses/>.
 */
package com.ferlagod.rocinante.data.api

import com.ferlagod.rocinante.data.model.ActivityPubActivity
import com.ferlagod.rocinante.data.model.ActivityPubObject
import com.ferlagod.rocinante.data.model.BookWyrmBookDetails
import com.ferlagod.rocinante.data.model.BookWyrmProfile
import com.ferlagod.rocinante.data.model.NotificationType
import com.ferlagod.rocinante.data.model.NotificationUiItem
import com.ferlagod.rocinante.data.model.AnnouncementDisplayType
import com.ferlagod.rocinante.data.model.ServerAnnouncementUiItem
import com.ferlagod.rocinante.data.model.ShelfBookCover
import com.ferlagod.rocinante.data.model.SuggestedUser
import com.ferlagod.rocinante.utils.BookWyrmUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody.Companion.toResponseBody

object BookWyrmScraper {

    /** Etiqueta de logcat para diagnosticar el borrado de notificaciones. */
    private const val TAG_CLEAR = "RocinanteNotif"

    /** Caché en memoria de portadas asociadas a URLs de libros para agilizar su renderizado. */
    val bookCoverCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Versión del formato de [com.ferlagod.rocinante.data.model.BookEnrichment].
     * Súbela al empezar a extraer campos nuevos de la página del libro: las entradas
     * cacheadas con una versión anterior se vuelven a leer una sola vez.
     * 2 → añade los identificadores para quitar el libro de su estantería.
     * 3 → añade la serie del libro: nombre, enlace y número dentro de ella.
     * 4 → añade la estantería en la que está, el aviso de otra edición ya guardada y las
     *     lecturas una a una.
     * 5 → añade el identificador (sin traducir) de la estantería donde está la otra edición.
     */
    const val ENRICHMENT_SCHEMA_VERSION = 5

    /**
     * Contexto temporal utilizado al actualizar el progreso de lectura.
     */
    data class ProgressContext(
        val readthroughId: String,
        val userId: String,
        val localBookId: String,
        // Token CSRF (masked) extraído del render de la página del libro.
        // BookWyrm (Django) valida este token de formulario contra la cookie csrftoken;
        // enviarlo como campo evita el 403 en instancias donde la cabecera X-CSRFToken
        // no es suficiente. Puede quedar vacío si no se encuentra en el HTML.
        val csrfToken: String = "",
        val startDate: String? = null
    )
    /**
     * Contexto temporal utilizado al vincular un usuario y un libro en una reseña.
     */
    data class ReviewContext(val userId: String, val bookId: String)

    /**
     * Extrae el user ID y el book ID ocultos en el HTML de la página del libro para enviar reseñas.
     */
    suspend fun getReviewContext(api: BookWyrmApi, bookUrl: String): ReviewContext? = withContext(Dispatchers.IO) {
        try {
            val localUrl = resolveLocalBookUrl(api, bookUrl) ?: bookUrl
            val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
            
            val html = fetchBookPage(api, localUrl, baseUrl)
            if (html.isEmpty()) return@withContext null

            val userId = extractHiddenFieldValue(html, "user")
            val formBookId = extractEditionId(html) ?: BookWyrmUtils.extractBookId(localUrl)

            if (userId != null) {
                ReviewContext(userId, formBookId)
            } else null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    /**
     * Resuelve la URL del actor de una reseña a su handle de seguimiento (@usuario@instancia).
     */
    suspend fun resolveActorHandle(api: BookWyrmApi, actorUrl: String, instanceHostUrl: String): String? = withContext(Dispatchers.IO) {
        try {
            if (actorUrl.isBlank()) return@withContext null
            val absolute = if (actorUrl.startsWith("http")) actorUrl
                           else instanceHostUrl.trimEnd('/') + "/" + actorUrl.trimStart('/')
            val raw = api.getRawJson(absolute).string()
            if (!raw.trimStart().startsWith("{")) return@withContext null
            val profile = NetworkClient.gson.fromJson(raw, BookWyrmProfile::class.java)
            val preferredUsername = profile.preferredUsername
                ?: profile.id?.substringAfterLast("/")
                ?: return@withContext null
            val host = try {
                java.net.URI(profile.id ?: absolute).host ?: ""
            } catch (_: Exception) { "" }
            if (host.isNotEmpty()) "@$preferredUsername@$host" else "@$preferredUsername"
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    /**
     * URL limpia y completa de un libro, sea cual sea lo que traiga cada pantalla: la
     * estantería da la URL entera, la búsqueda solo el número, y cualquiera de las dos puede
     * venir con el sufijo del título («/s/…») o con «.json».
     *
     * Es además la clave con la que se guarda el enriquecimiento, así que lo que se lee
     * abriendo un libro desde la búsqueda lo encuentra después la estantería.
     *
     * @return La URL normalizada; lo recibido tal cual si aún no se sabe de qué instancia se
     *   trata (sin sesión no hay forma de completar un identificador suelto).
     */
    /**
     * El identificador de la estantería a la que redirige BookWyrm tras crearla
     * (`/user/<nombre>/books/<identificador>`), o null si la redirección no es esa.
     *
     * Si el formulario no le vale, BookWyrm no devuelve un 200 sino otra redirección, a la lista
     * de estanterías (`/user/<nombre>/books`). Antes se tomaba lo que hubiera tras la última
     * barra, «books», como el nombre de una estantería nueva que no existía.
     */
    fun shelfIdentifierFromLocation(location: String?): String? {
        if (location.isNullOrBlank()) return null
        val path = location.substringBefore('#').substringBefore('?').trimEnd('/')
        return Regex("""/(?:books|shelf)/([\w-]+)$""").find(path)?.groupValues?.get(1)
    }

    fun canonicalBookUrl(bookUrl: String): String {
        val full = if (bookUrl.startsWith("http")) {
            bookUrl
        } else {
            val host = NetworkClient.lastInstanceHost?.takeIf { it.isNotBlank() } ?: return bookUrl
            "https://$host/book/${com.ferlagod.rocinante.utils.BookWyrmUtils.extractBookId(bookUrl)}"
        }
        return full.substringBefore("/s/").removeSuffix(".json").trimEnd('/')
    }

    /**
     * Resuelve un libro federado a su URL local siguiendo la redirección de resolve-book.
     *
     * Un libro que ya es de la instancia se devuelve tal cual, sin preguntar: resolve-book no
     * es una consulta sino un POST que *importa* el libro remoto a la base de datos local, así
     * que llamarlo para algo que ya está en casa es una petición de más por libro. Y son
     * muchas: los libros de las propias estanterías son todos locales.
     */
    suspend fun resolveLocalBookUrl(api: BookWyrmApi, bookUrl: String): String? {
        // Se normaliza a la entrada: la búsqueda llega con el identificador suelto («2350350»),
        // que sin completar no es una URL y hace fallar todo lo que viene detrás.
        @Suppress("NAME_SHADOWING") val bookUrl = canonicalBookUrl(bookUrl)
        if (isLocalBookUrl(bookUrl)) return bookUrl
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val response = api.resolveBook(bookUrl)
                // Una redirección al login (sesión caducada) o al reto de Anubis no es la URL del libro.
                if (BookWyrmUtils.isOkRedirect(response)) {
                    val location = response.headers()["Location"]
                    if (location != null) {
                        if (location.startsWith("http")) location else {
                            val hostUrl = java.net.URL(response.raw().request.url.toString()).let { "${it.protocol}://${it.host}" }
                            "$hostUrl$location"
                        }
                    } else bookUrl
                } else bookUrl
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                bookUrl
            }
        }
    }

    // ── La página del libro, pedida una sola vez ──
    // Al abrir una ficha, las reseñas y el enriquecimiento quieren la misma página en el mismo
    // instante, y cada uno la pedía por su cuenta. Se guarda la última leída unos segundos; el
    // candado hace además que quien llegue segundo espere al primero en vez de pedirla otra vez.
    private val bookPageLock = Mutex()
    private var bookPageKey: String? = null
    private var bookPageHtml: String = ""
    private var bookPageAt: Long = 0L
    private const val BOOK_PAGE_REUSE_MS = 15_000L

    /**
     * Clave con la que se reconoce que dos peticiones van a la misma página. Cada lado llega
     * con la URL que tiene a mano —una con el sufijo del título, otra sin él, otra con .json—
     * y todas son el mismo libro.
     */
    private fun bookPageKeyOf(url: String): String =
        url.substringBefore("/s/").removeSuffix(".json").trimEnd('/').lowercase()

    /**
     * Descarga la página HTML de un libro, reutilizando la última si es la misma y acaba de
     * leerse.
     *
     * @return El HTML, o "" si no se pudo leer (en cuyo caso no se guarda nada).
     */
    /**
     * Olvida la página guardada, para que la siguiente lectura vaya a la red.
     *
     * Hace falta después de cambiar algo que se lee de ella —crear una estantería, meter o
     * sacar un libro—: si no, se vuelve a mirar la copia de hace un momento, que es de antes
     * del cambio, y parece que no ha pasado nada.
     */
    suspend fun invalidateBookPage() {
        bookPageLock.withLock {
            bookPageKey = null
            bookPageHtml = ""
        }
    }

    /**
     * Olvida todo lo guardado de un libro tras cambiar su ficha: la página leída hace un momento
     * y lo que tenga la caché HTTP (su `.json`, sus ediciones), que si no se seguiría enseñando
     * hasta diez minutos.
     *
     * @param bookUrl la dirección del libro, o cualquiera que lleve `/book/<número>` (la del
     *   formulario de confirmación, por ejemplo).
     */
    suspend fun forgetBookEdits(bookUrl: String) {
        invalidateBookPage()
        withContext(Dispatchers.IO) { NetworkClient.evictCachedBook(bookUrl) }
    }

    suspend fun fetchBookPage(api: BookWyrmApi, url: String, baseUrl: String): String =
        bookPageLock.withLock {
            val key = bookPageKeyOf(url)
            val now = System.currentTimeMillis()
            if (bookPageKey == key && bookPageHtml.isNotEmpty() && now - bookPageAt < BOOK_PAGE_REUSE_MS) {
                return@withLock bookPageHtml
            }
            val html = fetchHtmlWithRedirects(api, url, baseUrl)
            if (html.isNotEmpty()) {
                bookPageKey = key
                bookPageHtml = html
                bookPageAt = now
            }
            html
        }

    /**
     * ¿Es este libro de la instancia con la que se ha iniciado sesión?
     *
     * @return false si no se sabe (aún no hay sesión) o la URL no se puede leer, de modo que
     *   ante la duda se resuelve como hasta ahora.
     */
    private fun isLocalBookUrl(bookUrl: String): Boolean {
        val instanceHost = NetworkClient.lastInstanceHost?.takeIf { it.isNotBlank() } ?: return false
        val host = runCatching { java.net.URL(bookUrl).host }.getOrNull()?.lowercase()
        return host != null && host == instanceHost
    }

    /**
     * Extrae el token CSRF (csrfmiddlewaretoken) del HTML de una página renderizada.
     * Django puede emitir los atributos en cualquier orden (name antes o después de value),
     * así que se intentan ambos patrones. Devuelve "" si no se encuentra.
     */
    private fun extractCsrfToken(html: String): String {
        return extractHiddenFieldValue(html, "csrfmiddlewaretoken") ?: ""
    }

    /**
     * Extrae el valor de un campo oculto (`<input name="..." value="...">`)
     * del HTML de una página renderizada. Django puede emitir los atributos en
     * cualquier orden (name antes o después de value), así que se intentan
     * ambos patrones. Devuelve null si no se encuentra.
     */
    private fun extractHiddenFieldValue(html: String, fieldName: String): String? {
        // Patrón 1: name antes de value  →  name="fieldName" ... value="XXX"
        val nameFirst = """name=["']${Regex.escape(fieldName)}["'][^>]*?value=["']([^"']+)["']""".toRegex()
        nameFirst.find(html)?.groupValues?.get(1)?.let { return it }
        // Patrón 2: value antes de name  →  value="XXX" ... name="fieldName"
        val valueFirst = """value=["']([^"']+)["'][^>]*?name=["']${Regex.escape(fieldName)}["']""".toRegex()
        valueFirst.find(html)?.groupValues?.get(1)?.let { return it }
        return null
    }

    /**
     * Extrae el ID de la edición del libro del HTML de la página.
     * En BookWyrm >= 0.8, las URLs a menudo son de "obras" (works) pero los formularios
     * exigen IDs de edición. BookWyrm resuelve la obra a la edición predeterminada al renderizar la página.
     */
    fun extractEditionId(html: String): String? {
        // 1. Inputs ocultos habituales: name="book", name="mention_books", name="edition"
        extractHiddenFieldValue(html, "book")?.takeIf { it.isNotBlank() }?.let { return it }
        extractHiddenFieldValue(html, "mention_books")?.takeIf { it.isNotBlank() }?.let { return it }
        extractHiddenFieldValue(html, "edition")?.takeIf { it.isNotBlank() }?.let { return it }

        // 2. data attributes de BookWyrm (botones de estantería y modales)
        val dataBookRegex = """data-(?:shelve-button-book|book-id|book|edition-id|edition)=["'](\d+)["']""".toRegex()
        dataBookRegex.find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }?.let { return it }

        // 3. Formularios con acción reading-status/<status>/<id>/
        val readingStatusRegex = """action=["'][^"']*/reading-status/[^/"']+/(\d+)/?["']""".toRegex()
        readingStatusRegex.find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }?.let { return it }

        // 4. Formulario de create-readthrough o add-readthrough mediante selector DOM
        val doc = org.jsoup.Jsoup.parse(html)
        doc.selectFirst("form[action*=create-readthrough] input[name=book]")
            ?.attr("value")?.trim()?.ifEmpty { null }?.let { return it }
        doc.selectFirst("#add-readthrough input[name=book]")
            ?.attr("value")?.trim()?.ifEmpty { null }?.let { return it }
        doc.selectFirst("form[name^=reading-progress-] input[name=book]")
            ?.attr("value")?.trim()?.ifEmpty { null }?.let { return it }

        return null
    }

    /**
     * Extrae el readthrough ID de la lectura **activa**: primero del formulario de progreso
     * (`<form name="reading-progress-...">`) y si no, del modal «Terminar de leer», que BookWyrm
     * rellena con la lectura en curso.
     *
     * Nunca se recurre a una lectura ya terminada: con ella, terminar una relectura copiaba la
     * fecha de inicio de la lectura anterior y actualizar el progreso tocaba una lectura cerrada.
     */
    internal fun extractReadthroughId(html: String): String? {
        val formRegex = """<form[^>]*name=["']reading-progress-[\s\S]*?</form>""".toRegex()
        val formBlock = formRegex.find(html)?.value
        if (formBlock != null) {
            extractHiddenFieldValue(formBlock, "id")?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return extractActiveReadthrough(html)?.id
    }

    /**
     * La lectura en curso tal y como la trae el modal «Terminar de leer» de la web
     * (`<form name="finish-reading-...">`): BookWyrm le pone el id de la lectura activa y su
     * fecha de inicio, que es justo lo que el propio formulario reenvía al terminar. Sin
     * lectura activa el id viene vacío y se devuelve null.
     */
    internal fun extractActiveReadthrough(html: String): Readthrough? {
        val doc = org.jsoup.Jsoup.parse(html)
        return doc.select("form[name^=finish-reading-]").firstNotNullOfOrNull { form ->
            val id = form.selectFirst("input[name=id]")?.attr("value")?.trim()?.ifEmpty { null }
                ?: return@firstNotNullOfOrNull null
            Readthrough(
                id = id,
                startDate = form.selectFirst("input[name=start_date]")
                    ?.attr("value")?.trim()?.ifEmpty { null },
                finishDate = null
            )
        }
    }

    /**
     * Obtiene el contexto necesario para actualizar el progreso (readthrough ID y user ID).
     */
    suspend fun getProgressContext(api: BookWyrmApi, bookUrl: String): ProgressContext? {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val localUrl = resolveLocalBookUrl(api, bookUrl) ?: bookUrl
                val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
                val html = fetchBookPage(api, localUrl, baseUrl)
                if (html.isEmpty()) return@withContext null

                val localBookId = BookWyrmUtils.extractBookId(localUrl)
                val readthroughId = extractReadthroughId(html)
                val userId = extractHiddenFieldValue(html, "user")
                val startDate = if (!readthroughId.isNullOrBlank()) {
                    parseReadDates(html).readthroughs.firstOrNull { it.id == readthroughId }?.startDate
                        ?: extractActiveReadthrough(html)?.takeIf { it.id == readthroughId }?.startDate
                } else null
                val formBookId = extractEditionId(html) ?: localBookId

                if (readthroughId != null && userId != null) {
                    ProgressContext(readthroughId, userId, formBookId, extractCsrfToken(html), startDate)
                } else null
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            }
        }
    }

    /**
     * Progreso de lectura actual de un libro para el usuario logueado.
     * @property progress Valor numérico (páginas si mode == "PG", porcentaje si "PCT").
     * @property mode "PG" (páginas) o "PCT" (porcentaje).
     */
    data class ReadingProgressInfo(
        val progress: Int,
        val mode: String
    )

    /**
     * Obtiene el progreso de lectura actual leyendo el formulario de actualización
     * (reading-progress-…) que BookWyrm renderiza pre-rellenado con readthrough.progress.
     * Devuelve null si el libro no está en lectura o no se encuentra el progreso.
     */
    suspend fun getReadingProgress(api: BookWyrmApi, bookUrl: String): ReadingProgressInfo? {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val localUrl = resolveLocalBookUrl(api, bookUrl) ?: bookUrl
                val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
                val html = fetchHtmlWithRedirects(api, localUrl, baseUrl)
                if (html.isEmpty()) return@withContext null
                parseReadingProgress(html)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            }
        }
    }

    /**
     * Extrae progreso y modo del bloque <form name="reading-progress-…">.
     * El input de progreso se acota a su propia etiqueta para no confundirlo
     * con el campo oculto "id" (readthrough) cuando el progreso está vacío.
     */
    private fun parseReadingProgress(html: String): ReadingProgressInfo? {
        val formBlock = """<form[^>]*name=["']reading-progress-[\s\S]*?</form>"""
            .toRegex().find(html)?.value ?: return null
        val inputTag = """<input[^>]*name=["']progress["'][^>]*>"""
            .toRegex().find(formBlock)?.value ?: return null
        val progress = """value=["'](\d+)["']"""
            .toRegex().find(inputTag)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val isPct = """value=["']PCT["']\s*selected""".toRegex().containsMatchIn(formBlock)
        return ReadingProgressInfo(progress, if (isPct) "PCT" else "PG")
    }

    /**
     * Raspa de la página HTML del libro los datos que NO están en el .json de la estantería:
     * nombre del autor, valoración del usuario (admite medias estrellas) y fechas de lectura
     * en ISO. Reutiliza la misma descarga de página que [getProgressContext]/[getReadingProgress].
     *
     * @param bookUrl id/URL del libro (se usa tal cual como clave de caché).
     * @return [com.ferlagod.rocinante.data.model.BookEnrichment] o null si la página no se pudo leer.
     */
    suspend fun scrapeBookEnrichment(
        api: BookWyrmApi,
        bookUrl: String
    ): com.ferlagod.rocinante.data.model.BookEnrichment? = withContext(Dispatchers.IO) {
        try {
            val localUrl = resolveLocalBookUrl(api, bookUrl) ?: bookUrl
            val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
            val html = fetchBookPage(api, localUrl, baseUrl)
            if (html.isEmpty()) return@withContext null
            val doc = org.jsoup.Jsoup.parse(html)

            // Autor: microdatos schema.org en el subtítulo; reserva a la meta DC.Creator del <head>.
            val authorName = doc.select("a.author span[itemprop=name]")
                .map { it.text().trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString(", ")
                .ifEmpty {
                    doc.select("meta[name=DC.Creator]")
                        .mapNotNull { it.attr("content").trim().ifEmpty { null } }
                        .distinct()
                        .joinToString(", ")
                }
                .ifEmpty { null }

            // Valoración del usuario: el formulario "rate" pre-marca (checked) todos los radios
            // hasta el valor actual; la valoración = máximo valor marcado (admite medias estrellas).
            val rating = doc.select("form[name=rate] input[name=rating]")
                .filter { it.hasAttr("checked") }
                .mapNotNull { it.attr("value").toDoubleOrNull() }
                .maxOrNull()

            // Cada lectura por separado, desde los modales edit_readthrough_<id>: son los únicos
            // sitios de la página con las fechas en ISO. Lo que se ve escrito en la lista está
            // traducido y redondeado («ayer», «14 de julio»), así que no sirve para leerlo.
            val readthroughs = doc.select("[id^=edit_readthrough_]").mapNotNull { modal ->
                val id = modal.id().removePrefix("edit_readthrough_").trim().ifEmpty { null }
                    ?: return@mapNotNull null
                val start = modal.selectFirst("input[name=start_date]")
                    ?.attr("value")?.trim()?.ifEmpty { null }
                val finish = modal.selectFirst("input[name=finish_date]")
                    ?.attr("value")?.trim()?.ifEmpty { null }
                if (start == null && finish == null) null
                else com.ferlagod.rocinante.data.model.ReadthroughDates(id, start, finish)
            }.sortedWith(compareBy(nullsLast()) { it.started ?: it.finished })

            // Resumen de todas las lecturas: el inicio más antiguo y el fin más reciente. Es lo
            // que enseñan las listas, y lo que ya había antes de guardarlas una a una.
            val finished = readthroughs.mapNotNull { it.finished }.maxOrNull()
            val started = readthroughs.mapNotNull { it.started }.minOrNull()

            // Idioma legible (microdatos schema.org), p. ej. "Danish".
            val language = doc.selectFirst("meta[itemprop=inLanguage]")
                ?.attr("content")?.trim()?.ifEmpty { null }

            // Número de páginas (microdatos schema.org o meta)
            val pages = doc.selectFirst("[itemprop=numberOfPages]")?.text()?.filter { it.isDigit() }?.toIntOrNull()
                ?: doc.selectFirst("meta[property=books:page_count]")?.attr("content")?.toIntOrNull()

            // Formulario oculto para quitar el libro de su estantería. Solo se renderiza
            // cuando el libro está en una, así que su ausencia deja ambos campos a null.
            val unshelveForm = doc.selectFirst("form[name^=unshelve-]")
            val shelfBookId = unshelveForm?.selectFirst("input[name=book]")
                ?.attr("value")?.trim()?.ifEmpty { null }
            val shelfId = unshelveForm?.selectFirst("input[name=shelf]")
                ?.attr("value")?.trim()?.ifEmpty { null }

            // En qué estantería está. El botón grande de la página no dice dónde está el libro
            // sino adónde va el siguiente paso («Empezar a leer», «Terminar»...): de todas las
            // opciones deja visible una sola, la del paso siguiente, y esconde el resto. Se lee
            // esa y se deshace la cuenta. Es lo único de la página que lo dice sin depender del
            // idioma, y sin ello un libro abierto desde la búsqueda o la actividad no sabe que
            // ya se está leyendo.
            val nextStep = doc.selectFirst("[data-shelve-button-book]")
                ?.select("[data-shelf-identifier]")
                ?.firstOrNull { !it.hasClass("is-hidden") && !it.attr("style").replace(" ", "").contains("display:none") }
                ?.attr("data-shelf-identifier")?.trim()
            val shelfSlug = when (nextStep) {
                "reading" -> "to-read"
                "read" -> "reading"
                "complete" -> "read"
                "stopped-reading-complete" -> "stopped-reading"
                // "to-read" (o nada) es el paso siguiente tanto del libro que no está en ninguna
                // estantería como del que está en una propia del usuario; los distingue [shelfId].
                else -> null
            }

            // Otra edición del mismo libro ya en una estantería. El aviso está traducido, pero
            // sus dos enlaces no: uno lleva a la edición que el usuario tiene y el otro a la
            // estantería en la que está. Se localiza por el formulario de cambiar de edición,
            // que la instancia mete en el mismo párrafo.
            val otherEditionBlock = doc.selectFirst("form[name=switch-edition]")?.parent()
            val otherEditionUrl = otherEditionBlock?.select("a[href*=/book/]")
                ?.firstOrNull()?.attr("href")?.trim()?.ifEmpty { null }
                ?.let { if (it.startsWith("http")) it else baseUrl.trimEnd('/') + it }
            val otherEditionShelfLink = otherEditionBlock?.select("a[href*=/books/]")?.firstOrNull()
            val otherEditionShelfName = otherEditionShelfLink?.text()?.trim()?.ifEmpty { null }
            // El nombre del aviso lo escribe la instancia en su idioma («Read»), así que se
            // guarda además el identificador de la estantería, que sale del enlace y no está
            // traducido: con él la app puede decirlo con sus propias palabras.
            val otherEditionShelfSlug = otherEditionShelfLink?.attr("href")?.trim()
                ?.trimEnd('/')?.substringAfterLast('/')?.ifEmpty { null }

            // Serie del libro. Viene marcada con microdatos schema.org, así que el nombre, el
            // número y el enlace son propiedades y no hay que leerlos del texto, que está
            // traducido y cambia de idioma en idioma:
            //   <span itemprop="isPartOf" itemtype=".../BookSeries">
            //     Book <span itemprop="position">5</span> in <em><a href="/series/…">Nombre</a></em>
            //   </span>
            // Se exige que el bloque lleve el enlace a la serie: las plantillas antiguas también
            // marcaban isPartOf en un <meta> suelto, que no lleva ninguno de los tres datos.
            val seriesBlock = doc.select("[itemprop=isPartOf]")
                .firstOrNull { it.selectFirst("a[href*=/series/]") != null }
            val seriesLink = seriesBlock?.selectFirst("a[href*=/series/]")
            val seriesName = seriesLink?.text()?.trim()?.ifEmpty { null }
            // La instancia da el enlace relativo; se guarda absoluto porque es la clave con la
            // que se agrupan los libros de una misma serie.
            val seriesUrl = seriesLink?.attr("href")?.trim()?.ifEmpty { null }
                ?.let { if (it.startsWith("http")) it else baseUrl.trimEnd('/') + it }
            val seriesPosition = seriesBlock?.selectFirst("[itemprop=position]")
                ?.text()?.trim()?.toIntOrNull()

            com.ferlagod.rocinante.data.model.BookEnrichment(
                // Clave normalizada, no lo que trajera quien llamó: así lo que se lee abriendo
                // un libro desde la búsqueda lo encuentra luego la estantería, que lo tiene
                // apuntado con su URL completa.
                bookId = canonicalBookUrl(localUrl),
                authorName = authorName,
                rating = rating,
                finished = finished,
                started = started,
                language = language,
                pages = pages,
                shelfBookId = shelfBookId,
                shelfId = shelfId,
                seriesName = seriesName,
                seriesUrl = seriesUrl,
                seriesPosition = seriesPosition,
                shelfSlug = shelfSlug,
                otherEditionUrl = otherEditionUrl,
                otherEditionShelfName = otherEditionShelfName,
                otherEditionShelfSlug = otherEditionShelfSlug,
                readthroughs = readthroughs.ifEmpty { null },
                schemaVersion = ENRICHMENT_SCHEMA_VERSION,
                fetchedAt = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    // Tope de páginas de ediciones que se recorren. Con las 15 por página de BookWyrm da para
    // 150 ediciones del mismo libro, muy por encima de lo que tiene ninguno.
    private const val MAX_EDITION_PAGES = 10

    /**
     * Una de las ediciones del mismo libro: la danesa, la inglesa, el audiolibro...
     *
     * @property id ID numérico, que es lo que espera `switch-edition`.
     * @property isCurrent Si es la edición desde la que se ha abierto la lista.
     */
    data class EditionOption(
        val id: String,
        val url: String,
        val title: String,
        val coverUrl: String? = null,
        val language: String? = null,
        val format: String? = null,
        val pages: Int? = null,
        val published: String? = null,
        val isCurrent: Boolean = false
    )

    /**
     * Las ediciones de un libro y los idiomas en los que existe.
     *
     * @property languages Todos los idiomas de la obra, los tenga la lista o no: la instancia
     *   los saca de todas las ediciones a la vez, así que valen para filtrar aunque el
     *   recuento por páginas se haya dejado alguna por el camino.
     */
    data class Editions(
        val editions: List<EditionOption> = emptyList(),
        val languages: List<String> = emptyList()
    )

    /**
     * Las ediciones del libro, leídas de la página `/book/<obra>/editions`.
     *
     * Cuesta una petición aparte, así que no va con el enriquecimiento: se pide solo cuando
     * alguien abre la lista. Un libro con una sola edición devuelve esa sola, y quien llame
     * decide si vale la pena enseñar la lista.
     *
     * Ojo con las ediciones de más: la instancia las ordena por un ranking con muchos empates
     * y las sirve de quince en quince, y en dos peticiones seguidas los empates no salen en el
     * mismo orden, así que al pasar de página se pierde alguna. Por eso está [language]: un
     * filtro deja el resultado en una sola página y ahí no hay nada que perder.
     *
     * @param language Idioma por el que filtrar (tal y como lo escribe la instancia, p. ej.
     *   "Danish"), o null para pedirlas todas.
     * @return Las ediciones en el orden en que las da la instancia; vacío si la página no se
     *   pudo leer o el libro no tiene enlace a sus ediciones.
     */
    suspend fun getEditions(
        api: BookWyrmApi,
        bookUrl: String,
        language: String? = null
    ): Editions = withContext(Dispatchers.IO) {
        try {
            val current = canonicalBookUrl(bookUrl)
            val localUrl = resolveLocalBookUrl(api, current) ?: current
            val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
            fun absolute(href: String): String =
                if (href.startsWith("http")) href else baseUrl.trimEnd('/') + href

            // El enlace a las ediciones está en la propia página del libro y lleva el id de la
            // obra, que no es el del ejemplar: se saca de ahí en vez de componerlo a mano.
            val bookHtml = fetchBookPage(api, localUrl, baseUrl)
            if (bookHtml.isEmpty()) return@withContext Editions()
            val editionsHref = org.jsoup.Jsoup.parse(bookHtml)
                .selectFirst("a[href~=/editions/?$]")
                ?.attr("href")?.trim()?.ifEmpty { null }
                ?: return@withContext Editions()
            val firstHref = if (language.isNullOrBlank()) editionsHref else {
                editionsHref + "?language=" + java.net.URLEncoder.encode(language, "UTF-8")
            }

            // La instancia pagina las ediciones, y de un libro muy publicado hay varias páginas:
            // quedarse con la primera escondería justo la edición que se busca. Se siguen los
            // «siguiente» hasta que se acaben, con un tope por si alguna vez se enredan.
            val pages = mutableListOf<org.jsoup.nodes.Document>()
            var nextHref: String? = firstHref
            while (nextHref != null && pages.size < MAX_EDITION_PAGES) {
                val html = fetchHtmlWithRedirects(api, absolute(nextHref), baseUrl)
                if (html.isEmpty()) break
                val page = org.jsoup.Jsoup.parse(html)
                pages += page
                nextHref = page.selectFirst("a.pagination-next:not(.is-disabled)[href]")
                    ?.attr("href")?.trim()?.ifEmpty { null }
            }
            if (pages.isEmpty()) return@withContext Editions()

            // Los idiomas del desplegable de filtros: la instancia los saca de todas las
            // ediciones de la obra a la vez, así que están todos aunque la lista no lo esté.
            val languages = pages.first().select("select#id_language option[value]")
                .mapNotNull { it.attr("value").trim().ifEmpty { null } }
                .distinct()

            // Cada edición es una fila con su enlace, su portada y los mismos microdatos que
            // la ficha (formato, páginas, idioma, fecha), que son los que la distinguen.
            val editions = pages.flatMap { it.select("div.columns.is-gapless") }.mapNotNull { row ->
                val link = row.selectFirst("h2 a[href*=/book/]")
                    ?: row.selectFirst("a[href*=/book/]")
                    ?: return@mapNotNull null
                val url = canonicalBookUrl(absolute(link.attr("href").trim()))
                val id = com.ferlagod.rocinante.utils.BookWyrmUtils.extractBookId(url)
                if (id.isBlank()) return@mapNotNull null
                val title = link.text().trim().ifEmpty {
                    row.selectFirst("h2")?.text()?.trim().orEmpty()
                }
                if (title.isEmpty()) return@mapNotNull null
                EditionOption(
                    id = id,
                    url = url,
                    title = title,
                    coverUrl = row.selectFirst("img.book-cover")?.attr("src")
                        ?.trim()?.ifEmpty { null }?.let { absolute(it) },
                    language = row.selectFirst("meta[itemprop=inLanguage]")
                        ?.attr("content")?.trim()?.ifEmpty { null },
                    format = row.selectFirst("meta[itemprop=bookFormat]")
                        ?.attr("content")?.trim()?.ifEmpty { null },
                    pages = row.selectFirst("meta[itemprop=numberOfPages]")
                        ?.attr("content")?.trim()?.toIntOrNull(),
                    published = row.selectFirst("meta[itemprop=datePublished]")
                        ?.attr("content")?.trim()?.ifEmpty { null },
                    isCurrent = url == canonicalBookUrl(localUrl)
                )
            }.distinctBy { it.id }
            Editions(editions = editions, languages = languages)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Editions()
        }
    }

    /**
     * El formulario de edición de un libro, con todos sus campos tal y como los tiene la
     * instancia y en el mismo orden.
     *
     * @property actionUrl Adónde se envía.
     * @property fields Pares nombre/valor, con repeticiones incluidas: idiomas, temas y
     *   editoriales son varios campos con el mismo nombre.
     */
    data class BookEditForm(
        val actionUrl: String,
        val fields: List<Pair<String, String>>
    )

    /**
     * Trae el formulario de edición de un libro.
     *
     * @return null si la instancia no lo da: hace falta permiso para editar libros, y sin él
     *   la página responde 403.
     */
    suspend fun getBookEditForm(
        api: BookWyrmApi,
        bookUrl: String
    ): BookEditForm? = withContext(Dispatchers.IO) {
        try {
            val current = canonicalBookUrl(bookUrl)
            val localUrl = resolveLocalBookUrl(api, current) ?: current
            val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
            val editUrl = "${localUrl.trimEnd('/')}/edit"
            val html = fetchHtmlWithRedirects(api, editUrl, baseUrl)
            if (html.isEmpty()) return@withContext null
            parseEditForm(html, baseUrl, editUrl)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    /**
     * Pone el número de páginas de un libro.
     *
     * El número de páginas es del libro, no de quien lo lee, así que esto cambia la ficha para
     * toda la instancia. Y el formulario de BookWyrm es un ModelForm: lo que no se envíe se
     * guarda vacío, o sea que enviar solo las páginas borraría el resto de la ficha. Por eso se
     * devuelve entero, con un único campo cambiado, que es justo lo que hace el navegador.
     *
     * @return true si la instancia lo guardó. Un formulario con errores se devuelve a sí mismo
     *   sin guardar nada, y eso se reconoce porque la respuesta sigue estando en /edit.
     */
    suspend fun setBookPages(
        api: BookWyrmApi,
        bookUrl: String,
        pages: Int
    ): Boolean = setBookField(api, bookUrl, "pages", pages.toString())

    /**
     * Escribe **un** campo de la ficha del libro y deja los demás como estaban.
     *
     * Se manda el formulario de edición entero porque es lo que la instancia espera: mandar
     * solo el campo suelto borraría todo lo que no viajara con él.
     *
     * Ojo: esto cambia la ficha para toda la instancia, igual que editarla desde la web.
     *
     * @param field nombre del campo tal y como lo llama el formulario ("pages", "languages",
     *   "physical_format"…).
     */
    suspend fun setBookField(
        api: BookWyrmApi,
        bookUrl: String,
        field: String,
        value: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val form = getBookEditForm(api, bookUrl) ?: return@withContext false
            // El campo puede no venir en el formulario —una instancia más vieja, un campo que
            // ya no está—, y entonces se añade en vez de perderse por el camino.
            var written = false
            val body = okhttp3.FormBody.Builder().apply {
                for ((name, current) in form.fields) {
                    if (name == field) {
                        written = true
                        add(name, value)
                    } else {
                        add(name, current)
                    }
                }
                if (!written) add(field, value)
            }.build()
            val response = api.postForm(form.actionUrl, body)
            // Guardado, la instancia redirige a la ficha del libro; el cliente de la app no
            // sigue las redirecciones, así que un 302 es que se guardó. Un formulario con algo
            // mal se devuelve a sí mismo con un 200 y no ha guardado nada.
            BookWyrmUtils.isOkRedirect(response).also { saved -> if (saved) forgetBookEdits(form.actionUrl) }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
    }

    /**
     * Lo que la instancia acepta en un campo de lista de la ficha del libro.
     *
     * Se lee del propio formulario en vez de traerlo escrito en la aplicación: los formatos
     * que admite BookWyrm son cosa de la instancia y de su versión, y una lista copiada aquí
     * envejecería sin avisar. Vacía si el campo no es una lista, y entonces se escribe a mano.
     *
     * @return pares de valor y texto visible, en el orden en que los da la instancia y sin la
     *   opción vacía que encabeza estas listas.
     */
    suspend fun getBookFieldOptions(
        api: BookWyrmApi,
        bookUrl: String,
        field: String
    ): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        try {
            val current = canonicalBookUrl(bookUrl)
            val localUrl = resolveLocalBookUrl(api, current) ?: current
            val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
            val html = fetchHtmlWithRedirects(api, "${localUrl.trimEnd('/')}/edit", baseUrl)
            if (html.isEmpty()) return@withContext emptyList()
            org.jsoup.Jsoup.parse(html)
                .select("select[name=$field] option")
                .mapNotNull { option ->
                    val value = option.attr("value").trim()
                    if (value.isEmpty()) return@mapNotNull null
                    value to option.text().trim().ifEmpty { value }
                }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            emptyList()
        }
    }

    /**
     * Saca el formulario de edición de un HTML ya descargado, sea el de la página de edición o
     * el que la instancia devuelve al pedir confirmación.
     */
    private fun parseEditForm(
        html: String,
        baseUrl: String,
        fallbackAction: String
    ): BookEditForm? {
        val doc = org.jsoup.Jsoup.parse(html)
        // El formulario bueno es el que trae el número de páginas; la página tiene además el de
        // buscar y el de la portada.
        val form = doc.select("form").firstOrNull { it.selectFirst("[name=pages]") != null }
            ?: return null

        val fields = mutableListOf<Pair<String, String>>()
        for (el in form.select("input[name], select[name], textarea[name]")) {
            val name = el.attr("name").trim()
            if (name.isEmpty()) continue
            when (el.tagName()) {
                "input" -> {
                    val type = el.attr("type").lowercase().ifEmpty { "text" }
                    // El fichero de la portada no se puede reenviar, y sin él la instancia deja
                    // la que ya había. Los botones no son datos.
                    if (type in setOf("file", "submit", "button", "image", "reset")) continue
                    // Una casilla sin marcar no se envía; enviarla marcaría cosas como «quitar
                    // este autor». Lo mismo con los redondeles de la confirmación, que se
                    // añaden aparte con lo que se haya elegido.
                    if (type in setOf("checkbox", "radio") && !el.hasAttr("checked")) continue
                    fields += name to el.attr("value")
                }
                "textarea" -> fields += name to el.wholeText()
                "select" -> {
                    val chosen = el.select("option[selected]").firstOrNull()
                        ?: el.select("option").firstOrNull()
                    if (chosen != null) {
                        fields += name to (if (chosen.hasAttr("value")) chosen.attr("value") else chosen.text())
                    }
                }
            }
        }
        if (fields.none { it.first == "pages" }) return null

        val action = form.attr("action").trim().ifEmpty { fallbackAction }
        return BookEditForm(
            actionUrl = if (action.startsWith("http")) action else baseUrl.trimEnd('/') + action,
            fields = fields
        )
    }

    /**
     * Una de las opciones que ofrece la instancia al añadir un autor.
     *
     * Son de tres clases y no dos, que es lo que despista: además de los autores que ya tienen
     * ficha en la instancia y de dar de alta a uno nuevo, BookWyrm propone candidatos sacados
     * del registro ISNI, cuyo identificador es una dirección web y no un número.
     *
     * @property field Nombre del campo del redondel (author_match-0, -1...).
     * @property value Lo que hay que enviar.
     * @property label El nombre, tal y como lo enseña la instancia.
     * @property help La línea de debajo, que es lo que distingue a unos de otros cuando se
     *   llaman igual: «Autor de tal libro», o de dónde sale el candidato.
     * @property kind De qué clase es.
     */
    data class AuthorOption(
        val field: String,
        val value: String,
        val label: String,
        val help: String,
        val kind: Kind
    ) {
        enum class Kind {
            /** Ya tiene ficha en la instancia. Elegirlo es lo que evita duplicados. */
            EXISTING,

            /** Ficha nueva rellenada con los datos del registro ISNI. */
            ISNI,

            /** Ficha nueva con solo el nombre escrito. */
            NEW
        }
    }

    /** En qué punto ha quedado el intento de ponerle autor a un libro. */
    sealed class AddAuthorResult {
        /** Guardado sin más preguntas. */
        object Saved : AddAuthorResult()

        /**
         * La instancia quiere saber a quién se refiere uno antes de guardar. Hay que volver con
         * [confirmBookAuthor] y la opción elegida.
         */
        data class NeedsChoice(
            val form: BookEditForm,
            val options: List<AuthorOption>
        ) : AddAuthorResult()

        object Failed : AddAuthorResult()
    }

    /**
     * Propone un autor para un libro que no tiene ninguno.
     *
     * BookWyrm no lo guarda a la primera: como un autor es una ficha suya y no un campo del
     * libro, responde con una pantalla de confirmación preguntando si es alguno de los que ya
     * tiene —y ahí es donde se evitan los duplicados, que esta instancia ya arrastra (la misma
     * persona dada de alta dos veces)—. Por eso esto devuelve la elección en vez de decidir.
     */
    suspend fun proposeBookAuthor(
        api: BookWyrmApi,
        bookUrl: String,
        authorName: String
    ): AddAuthorResult = withContext(Dispatchers.IO) {
        try {
            val form = getBookEditForm(api, bookUrl) ?: return@withContext AddAuthorResult.Failed
            val body = okhttp3.FormBody.Builder().apply {
                var written = false
                for ((name, value) in form.fields) {
                    if (name == "add_author") {
                        if (!written) { add(name, authorName); written = true }
                    } else {
                        add(name, value)
                    }
                }
                if (!written) add("add_author", authorName)
            }.build()
            val response = api.postForm(form.actionUrl, body)
            if (BookWyrmUtils.isOkRedirect(response)) {
                forgetBookEdits(form.actionUrl)
                return@withContext AddAuthorResult.Saved
            }

            val html = runCatching { response.body()?.string() }.getOrNull().orEmpty()
            if (html.isEmpty()) return@withContext AddAuthorResult.Failed
            val baseUrl = java.net.URL(form.actionUrl).let { "${it.protocol}://${it.host}/" }
            val confirmForm = parseEditForm(html, baseUrl, form.actionUrl)
                ?: return@withContext AddAuthorResult.Failed

            val doc = org.jsoup.Jsoup.parse(html)
            val options = doc.select("input[type=radio][name^=author_match-]").map { radio ->
                val value = radio.attr("value").trim()
                val label = radio.parent()
                val name = (label?.text() ?: "").trim()
                // Debajo de cada nombre la instancia pone en qué se distingue («Autor de tal
                // libro», o de dónde sale el candidato). Con cinco autores que se llaman igual
                // es lo único con lo que se puede elegir.
                val help = generateSequence(label?.nextElementSibling()) { it.nextElementSibling() }
                    .takeWhile { it.tagName() == "p" && it.hasClass("help") }
                    .map { it.text().trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" · ")
                val kind = when {
                    value.toLongOrNull() != null -> AuthorOption.Kind.EXISTING
                    value.startsWith("http") -> AuthorOption.Kind.ISNI
                    else -> AuthorOption.Kind.NEW
                }
                AuthorOption(
                    field = radio.attr("name").trim(),
                    value = value,
                    label = name.ifEmpty { value },
                    help = help,
                    kind = kind
                )
            // Primero los que ya existen, que son los que hay que elegir para no duplicar;
            // dar de alta a uno nuevo, al final.
            }.sortedBy { it.kind.ordinal }
            if (options.isEmpty()) AddAuthorResult.Failed
            else AddAuthorResult.NeedsChoice(confirmForm, options)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            AddAuthorResult.Failed
        }
    }

    /**
     * Contesta a la pregunta de la instancia y guarda el autor elegido.
     */
    suspend fun confirmBookAuthor(
        api: BookWyrmApi,
        form: BookEditForm,
        option: AuthorOption
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = okhttp3.FormBody.Builder().apply {
                for ((name, value) in form.fields) add(name, value)
                add(option.field, option.value)
            }.build()
            BookWyrmUtils.isOkRedirect(api.postForm(form.actionUrl, body))
                .also { saved -> if (saved) forgetBookEdits(form.actionUrl) }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
    }

    /**
     * Resultado del intento de crear un libro manualmente en BookWyrm.
     */
    sealed class CreateBookResult {
        /** El libro se creó directamente en la instancia. */
        data class Created(val bookUrl: String, val bookId: String) : CreateBookResult()

        /**
         * La instancia solicita desambiguación del autor: existen coincidencias o sugerencias
         * (autor existente en la instancia, ISNI, o crear autor nuevo).
         */
        data class NeedsAuthorConfirmation(
            val form: BookEditForm,
            val options: List<AuthorOption>
        ) : CreateBookResult()

        /** Ocurrió un error devuelto por la instancia o problema de red. */
        data class Error(val message: String) : CreateBookResult()
    }

    /**
     * Envía los datos para crear un nuevo libro en la instancia de BookWyrm (/create-book).
     *
     * Si no hay nada que confirmar, BookWyrm devuelve un 302 hacia la ficha del nuevo libro.
     * Lo normal con un libro nuevo es que pida confirmación (autores, si es una edición de una
     * obra que ya tiene, serie): devuelve un 200 con los campos ocultos del libro y las opciones
     * de cada pregunta.
     *
     * @param authorNames Un nombre por autor. BookWyrm lee `add_author` como una lista y, al
     *   confirmar, pregunta por cada uno por separado.
     * @param publishers Editoriales separadas por comas, como en el formulario web.
     */
    suspend fun createBookManually(
        api: BookWyrmApi,
        instanceUrl: String,
        title: String,
        authorNames: List<String>,
        subtitle: String = "",
        isbn13: String = "",
        pages: String = "",
        publishedDate: String = "",
        description: String = "",
        languages: String = "",
        physicalFormat: String = "",
        publishers: String = "",
        series: String = "",
        seriesNumber: String = "",
        coverBytes: ByteArray? = null,
        coverMimeType: String = "image/jpeg"
    ): CreateBookResult = withContext(Dispatchers.IO) {
        try {
            val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl.trimEnd('/') else "https://${instanceUrl.trimEnd('/')}"
            val createUrl = "$cleanBase/create-book"

            // El formulario se pide siempre, no solo por el token: trae oculto `last_edited_by`
            // con el id del usuario, y BookWyrm lo exige. Sin él la instancia rechaza el libro con
            // «no se pudo guardar, mira los errores de abajo» y no enseña ningún error debajo,
            // porque la plantilla no pinta los de ese campo.
            var csrfToken = NetworkClient.currentCsrfToken().orEmpty()
            var lastEditedBy: String? = null
            try {
                val getResp = api.getRawHtmlResponse(createUrl)
                val html = runCatching { getResp.body()?.string() }.getOrNull().orEmpty()
                lastEditedBy = extractLastEditedBy(html)
                if (csrfToken.isEmpty()) csrfToken = NetworkClient.currentCsrfToken() ?: extractCsrfToken(html)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }

            val fields = buildCreateBookFields(
                lastEditedBy = lastEditedBy,
                csrfToken = csrfToken,
                title = title,
                authorNames = authorNames,
                subtitle = subtitle,
                isbn = isbn13,
                pages = pages,
                publishedDate = publishedDate,
                description = description,
                languages = languages,
                physicalFormat = physicalFormat,
                publishers = publishers,
                series = series,
                seriesNumber = seriesNumber
            )

            // Si hay portada se envía MultipartBody; si no, FormBody estándar
            val initialRequestBody: okhttp3.RequestBody = if (coverBytes != null && coverBytes.isNotEmpty()) {
                val mediaType = (coverMimeType.ifBlank { "image/jpeg" }).toMediaTypeOrNull()
                val builder = okhttp3.MultipartBody.Builder().setType(okhttp3.MultipartBody.FORM)
                fields.forEach { (name, value) -> builder.addFormDataPart(name, value) }
                builder.addFormDataPart("cover", "cover.jpg", coverBytes.toRequestBody(mediaType))
                builder.build()
            } else {
                val builder = okhttp3.FormBody.Builder()
                fields.forEach { (name, value) -> builder.add(name, value) }
                builder.build()
            }

            val response = api.postForm(createUrl, initialRequestBody)

            // Caso A: Se creó de inmediato (302)
            if (response.code() in 301..303) {
                val location = response.headers()["Location"].orEmpty()
                BookWyrmUtils.closeQuietly(response)
                val fullUrl = if (location.startsWith("http")) location else "$cleanBase/${location.trimStart('/')}"
                val bookId = fullUrl.substringAfterLast("/book/").substringBefore("/").substringBefore("-").substringBefore("?")
                return@withContext CreateBookResult.Created(fullUrl, bookId)
            }

            val html = runCatching { response.body()?.string() }.getOrNull().orEmpty()
            if (html.isEmpty()) {
                return@withContext CreateBookResult.Error("Error (${response.code()})")
            }

            when (val step = parseCreateConfirmation(html, createUrl, cleanBase)) {
                is ConfirmationStep.Failed -> CreateBookResult.Error(step.message.ifBlank { "Error (${response.code()})" })
                is ConfirmationStep.Ask -> CreateBookResult.NeedsAuthorConfirmation(step.form, step.options)
                // Nada que elegir (instancias antiguas sin candidatos): se confirma con las
                // opciones por defecto, que es lo que haría la web al pulsar «Confirmar».
                is ConfirmationStep.Auto -> sendConfirmCreateBook(api, step.form.actionUrl, step.form.fields, coverBytes, coverMimeType)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            CreateBookResult.Error(e.message ?: "Unknown error")
        }
    }

    /**
     * Campos del formulario de alta. Los enteros y fechas opcionales (pages, published_date)
     * se omiten cuando están vacíos para evitar que Django reciba "" en un IntegerField o
     * DateField y devuelva un 500/502.
     */
    /**
     * El id del usuario que el formulario de alta lleva oculto en `last_edited_by`, o null si la
     * página no lo trae (sesión caducada, instancia muy antigua).
     */
    internal fun extractLastEditedBy(html: String): String? =
        org.jsoup.Jsoup.parse(html)
            .select("input[name=last_edited_by]")
            .map { it.attr("value").trim() }
            .firstOrNull { it.isNotEmpty() }

    internal fun buildCreateBookFields(
        csrfToken: String,
        title: String,
        authorNames: List<String>,
        subtitle: String = "",
        isbn: String = "",
        pages: String = "",
        publishedDate: String = "",
        description: String = "",
        languages: String = "",
        physicalFormat: String = "",
        publishers: String = "",
        series: String = "",
        seriesNumber: String = "",
        lastEditedBy: String? = null
    ): List<Pair<String, String>> {
        val fields = mutableListOf(
            "csrfmiddlewaretoken" to csrfToken,
            "title" to title.trim(),
            "subtitle" to subtitle.trim()
        )
        // Obligatorio para BookWyrm (ver createBookManually); la web lo manda siempre.
        lastEditedBy?.takeIf { it.isNotBlank() }?.let { fields += "last_edited_by" to it }
        val authors = authorNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (authors.isEmpty()) fields += "add_author" to ""
        authors.forEach { fields += "add_author" to it }
        fields += "description" to description.trim()
        fields += "languages" to languages.trim()
        fields += "physical_format" to physicalFormat.trim()
        // Solo si se rellenan: en instancias con series como modelo aparte, mandar el campo
        // vacío es inocuo, pero no hace falta añadir ruido al formulario.
        if (publishers.isNotBlank()) fields += "publishers" to publishers.trim()
        if (series.isNotBlank()) {
            fields += "series" to series.trim()
            if (seriesNumber.isNotBlank()) fields += "series_number" to seriesNumber.trim()
        }
        val cleanIsbn = isbn.replace("-", "").replace(" ", "").trim().uppercase()
        if (cleanIsbn.length == 10) {
            fields += "isbn_10" to cleanIsbn
        } else if (cleanIsbn.isNotEmpty()) {
            fields += "isbn_13" to cleanIsbn
        }
        val trimmedPages = pages.trim().filter { it.isDigit() }
        if (trimmedPages.isNotEmpty() && trimmedPages.toLongOrNull()?.let { it > 0 } == true) {
            fields += "pages" to trimmedPages
        }
        if (publishedDate.isNotBlank()) {
            // BookWyrm pinta la fecha con un SelectDateWidget (año, mes y día por separado) y
            // solo entiende fechas a medias si llegan así: un «2019» suelto en published_date
            // lo rechaza. Lo que falte va vacío, igual que deja la web el desplegable sin tocar.
            val parts = splitPublishedDate(publishedDate)
            if (parts != null) {
                fields += "published_date_year" to parts.year
                fields += "published_date_month" to parts.month
                fields += "published_date_day" to parts.day
            } else {
                fields += "published_date" to publishedDate.trim()
            }
        }
        return fields
    }

    /** Fecha de publicación troceada como la espera el formulario; mes y día pueden ir vacíos. */
    data class DateParts(val year: String, val month: String, val day: String)

    /**
     * Acepta AAAA, AAAA-MM y AAAA-MM-DD (con o sin ceros delante). Devuelve null si no es
     * ninguna de esas o si el mes o el día no existen.
     */
    fun splitPublishedDate(raw: String): DateParts? {
        val match = Regex("""^(\d{4})(?:-(\d{1,2}))?(?:-(\d{1,2}))?$""").find(raw.trim()) ?: return null
        val year = match.groupValues[1]
        val month = match.groupValues[2].toIntOrNull()
        val day = match.groupValues[3].toIntOrNull()
        if (month == null) return if (day == null) DateParts(year, "", "") else null
        if (month !in 1..12) return null
        if (day == null) return DateParts(year, month.toString(), "")
        val valid = runCatching { java.time.LocalDate.of(year.toInt(), month, day) }.isSuccess
        return if (valid) DateParts(year, month.toString(), day.toString()) else null
    }

    /** Qué hacer con la página que devuelve BookWyrm al crear o confirmar un libro. */
    internal sealed class ConfirmationStep {
        /** Hay preguntas con más de una respuesta: que elija el usuario. */
        data class Ask(val form: BookEditForm, val options: List<AuthorOption>) : ConfirmationStep()

        /** Nada que elegir: se puede confirmar con las respuestas por defecto. */
        data class Auto(val form: BookEditForm) : ConfirmationStep()

        data class Failed(val message: String) : ConfirmationStep()
    }

    /**
     * Lee la pantalla de confirmación de BookWyrm (book/edit/edit_book.html en confirm_mode).
     *
     * Puede hacer tres preguntas, cada una un grupo de redondeles:
     * - `author_match-N`: a quién se refiere cada autor escrito (uno por autor).
     * - `parent_work`: si es una edición de una obra que ya está en la instancia («0» es obra nueva).
     * - `series_match`: si es de una serie que ya existe («0» es serie nueva).
     */
    internal fun parseCreateConfirmation(html: String, pageUrl: String, cleanBase: String): ConfirmationStep {
        val doc = org.jsoup.Jsoup.parse(html, pageUrl)

        // Comprobar si la sesión no es válida (redirigió o devolvió login)
        if (doc.selectFirst("input[name=username]") != null && doc.selectFirst("input[name=password]") != null) {
            return ConfirmationStep.Failed("Sesión expirada o no iniciada en la instancia")
        }

        val fieldErrors = extractFormErrors(doc)
        if (fieldErrors.isNotEmpty()) {
            return ConfirmationStep.Failed(fieldErrors.joinToString("\n"))
        }

        // Localizar el formulario en la página (en confirm_mode la acción es create-book/confirm)
        val form = doc.selectFirst("form[action*='confirm']")
            ?: doc.selectFirst("form[name='create-book']")
            ?: doc.selectFirst("form[action*='create-book']")
            ?: doc.selectFirst("form")
            ?: return ConfirmationStep.Failed("")

        // Los redondeles de las preguntas no van aquí: se mandan aparte, con lo que se elija.
        val formFields = mutableListOf<Pair<String, String>>()
        for (el in form.select("input[name], select[name], textarea[name]")) {
            val name = el.attr("name").trim()
            if (name.isEmpty() || name == "cover") continue
            when (el.tagName()) {
                "input" -> {
                    val type = el.attr("type").lowercase().ifEmpty { "text" }
                    if (type in setOf("file", "submit", "button", "image", "reset")) continue
                    if (type == "radio" && isConfirmationGroup(name)) continue
                    if (type in setOf("checkbox", "radio")) {
                        if (el.hasAttr("checked")) formFields += name to el.attr("value")
                    } else {
                        formFields += name to el.attr("value")
                    }
                }
                "textarea" -> formFields += name to el.wholeText()
                "select" -> {
                    val chosen = el.select("option[selected]").firstOrNull() ?: el.select("option").firstOrNull()
                    if (chosen != null) {
                        formFields += name to (if (chosen.hasAttr("value")) chosen.attr("value") else chosen.text())
                    }
                }
            }
        }

        val rawAction = form.attr("action").trim().ifEmpty { "/create-book/confirm" }
        val actionUrl = if (rawAction.startsWith("http")) rawAction else "$cleanBase/${rawAction.trimStart('/')}"

        val options = form.select("input[type=radio]")
            .filter { isConfirmationGroup(it.attr("name").trim()) }
            .map { radio -> confirmationOption(radio) }

        val groups = options.groupBy { it.field }
        val needsChoice = groups.any { (field, groupOptions) ->
            // Los autores se preguntan siempre (es donde se evitan los duplicados); la obra y la
            // serie solo si hay alguna existente que elegir.
            field.startsWith("author_match-") ||
                groupOptions.any { it.kind != AuthorOption.Kind.NEW }
        }

        val bookForm = BookEditForm(actionUrl, formFields)
        if (needsChoice) {
            val sorted = groups.flatMap { (field, groupOptions) ->
                if (field.startsWith("author_match-")) {
                    // Primero los que ya existen, que son los que hay que elegir para no duplicar.
                    groupOptions.sortedBy { it.kind.ordinal }
                } else {
                    // Obra o serie nueva primero: es lo que se hacía antes de preguntar.
                    groupOptions.sortedBy { if (it.kind == AuthorOption.Kind.NEW) 0 else 1 }
                }
            }
            return ConfirmationStep.Ask(bookForm, sorted)
        }

        // Sin nada que elegir, las respuestas por defecto: obra y serie nuevas.
        val autoFields = formFields.toMutableList()
        groups.keys.forEach { field -> if (autoFields.none { it.first == field }) autoFields += field to "0" }
        if (autoFields.none { it.first == "parent_work" }) autoFields += "parent_work" to "0"
        if (form.selectFirst("input[name=series_match]") != null && autoFields.none { it.first == "series_match" }) {
            autoFields += "series_match" to "0"
        }
        return ConfirmationStep.Auto(BookEditForm(actionUrl, autoFields))
    }

    private fun isConfirmationGroup(name: String): Boolean =
        name.startsWith("author_match-") || name == "parent_work" || name == "series_match"

    private fun confirmationOption(radio: org.jsoup.nodes.Element): AuthorOption {
        val field = radio.attr("name").trim()
        val value = radio.attr("value").trim()
        val label = radio.parent()
        val name = (label?.text() ?: "").trim()
        val help = generateSequence(label?.nextElementSibling()) { it.nextElementSibling() }
            .takeWhile { it.tagName() == "p" && (it.hasClass("help") || it.hasClass("is-danger")) }
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
        val kind = when {
            // Para la obra y la serie, «0» es la nueva; para un autor, la nueva es su nombre.
            field == "parent_work" || field == "series_match" ->
                if (value == "0" || value.isBlank()) AuthorOption.Kind.NEW else AuthorOption.Kind.EXISTING
            value.toLongOrNull() != null -> AuthorOption.Kind.EXISTING
            value.startsWith("http") -> AuthorOption.Kind.ISNI
            else -> AuthorOption.Kind.NEW
        }
        return AuthorOption(field = field, value = value, label = name.ifEmpty { value }, help = help, kind = kind)
    }

    /**
     * Confirma la creación del libro con una respuesta por pregunta ([selections]: una opción
     * por cada `author_match-N`, `parent_work` y `series_match` que se haya preguntado).
     */
    suspend fun confirmCreateBook(
        api: BookWyrmApi,
        form: BookEditForm,
        selections: List<AuthorOption>,
        coverBytes: ByteArray? = null,
        coverMimeType: String? = null
    ): CreateBookResult = withContext(Dispatchers.IO) {
        try {
            val fields = buildConfirmFields(form, selections)

            // Si el servidor BookWyrm ya guardó la portada en su caché de sesión (file_resubmit),
            // no es necesario volver a subir los bytes del archivo en multipart.
            val effectiveCover = if (fields.any { it.first.contains("cover-clearable_file_input_cache-key") }) {
                null
            } else {
                coverBytes
            }

            sendConfirmCreateBook(api, form.actionUrl, fields, effectiveCover, coverMimeType)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            CreateBookResult.Error(e.message ?: "Unknown error")
        }
    }

    /** Campos que se mandan al confirmar, con las respuestas elegidas. */
    internal fun buildConfirmFields(form: BookEditForm, selections: List<AuthorOption>): List<Pair<String, String>> {
        val chosen = selections.associateBy { it.field }
        val fields = form.fields.filter { (name, _) -> name !in chosen.keys }.toMutableList()

        // El autor N corresponde al N-ésimo add_author. Si para él se eligió una ficha que ya
        // existe (o del ISNI), se quita su add_author para que ninguna versión de BookWyrm cree
        // además uno nuevo con ese nombre.
        val dropAuthorIndexes = chosen.values
            .filter { it.field.startsWith("author_match-") && it.kind != AuthorOption.Kind.NEW }
            .mapNotNull { it.field.substringAfter("author_match-").toIntOrNull() }
            .toSet()
        if (dropAuthorIndexes.isNotEmpty()) {
            var authorIndex = -1
            fields.removeAll { (name, value) ->
                if (name != "add_author" || value.isBlank()) return@removeAll false
                authorIndex++
                authorIndex in dropAuthorIndexes
            }
        }
        chosen.values.forEach { fields += it.field to it.value }

        // Asegurar que parent_work="0" (nueva obra) esté seleccionado si no se preguntó
        if (fields.none { it.first == "parent_work" }) fields += "parent_work" to "0"

        // Sin author-match-count BookWyrm no lee las respuestas de autor
        if (fields.none { it.first == "author-match-count" }) {
            val count = chosen.keys.count { it.startsWith("author_match-") }
            if (count > 0) fields += "author-match-count" to count.toString()
        }

        // Asegurar que series_match esté presente si hay campo de series
        if (fields.any { it.first == "series" && it.second.isNotBlank() } && fields.none { it.first == "series_match" }) {
            fields += "series_match" to "0"
        }

        // Limpiar campos enteros, fechas e ISBN vacíos que podrían causar 502/500
        // en Django al recibir "" en un IntegerField/DateField o fallar validación de ISBN.
        fields.removeAll { (name, value) ->
            (name == "pages" && (value.isBlank() || value.filter { it.isDigit() }.toLongOrNull()?.let { it <= 0 } != false)) ||
            (name == "published_date" && value.isBlank()) ||
            (name == "isbn_10" && value.isBlank()) ||
            (name == "isbn_13" && value.isBlank())
        }
        return fields
    }

    /**
     * Pone en una estantería un libro recién creado: «to-read» o «reading». Pasa por el estado
     * de lectura, como la ficha del libro, para que «Leyendo» abra la lectura con la fecha de hoy;
     * si la instancia no lo acepta, se usa la estantería a secas.
     */
    suspend fun shelveCreatedBook(api: BookWyrmApi, bookId: String, shelfSlug: String): Boolean = withContext(Dispatchers.IO) {
        val status = when (shelfSlug) {
            "to-read" -> "want"
            "reading" -> "start"
            else -> return@withContext false
        }
        try {
            val today = java.time.LocalDate.now().toString()
            // Como en la ficha del libro: se publica con la privacidad del usuario, o nada.
            val privacy = com.ferlagod.rocinante.data.repository.PostPrivacy.defaultFor(api)
            val response = api.updateReadingStatus(
                status = status,
                bookId = bookId,
                postStatus = privacy?.let { "on" },
                privacy = privacy,
                startDate = today.takeIf { status == "start" }
            )
            val ok = BookWyrmUtils.isWriteSuccess(response)
            BookWyrmUtils.closeQuietly(response)
            if (ok) return@withContext true
            val fallback = api.shelveBook(bookId, shelfSlug)
            BookWyrmUtils.isWriteSuccess(fallback).also { BookWyrmUtils.closeQuietly(fallback) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            false
        }
    }

    /**
     * La confirmación se cortó sin respuesta clara. Si el libro tiene ISBN se mira, tras una
     * pausa, si la instancia ya lo tiene; si no, se avisa de que puede haberse creado en lugar
     * de reenviar el formulario a ciegas.
     */
    private suspend fun afterInterruptedConfirm(
        api: BookWyrmApi,
        actionUrl: String,
        fields: List<Pair<String, String>>,
        code: Int?
    ): CreateBookResult {
        val isbn = fields.firstOrNull { it.first == "isbn_13" && it.second.isNotBlank() }?.second
            ?: fields.firstOrNull { it.first == "isbn_10" && it.second.isNotBlank() }?.second
        if (isbn != null) {
            kotlinx.coroutines.delay(3_000L)
            findBookUrlByIsbn(api, isbn)?.let { url ->
                val bookId = url.substringAfterLast("/book/").substringBefore("/").substringBefore("-").substringBefore("?")
                return CreateBookResult.Created(url, bookId)
            }
        }
        val reason = if (code != null) "Error $code" else "Tiempo de espera agotado"
        return CreateBookResult.Error(
            "$reason: la instancia tardó demasiado en confirmar el libro y puede que se haya creado. " +
                "Búscalo antes de volver a intentarlo para no duplicarlo."
        )
    }

    /**
     * Dirección del libro con ese ISBN en la instancia (solo su base de datos, sin conectores),
     * o null si no lo tiene o no se pudo consultar.
     */
    suspend fun findBookUrlByIsbn(api: BookWyrmApi, isbn: String): String? = withContext(Dispatchers.IO) {
        val clean = com.ferlagod.rocinante.utils.IsbnUtils.normalize(isbn)
        if (clean.isEmpty()) return@withContext null
        try {
            val response = api.searchByIsbn(clean)
            if (!response.isSuccessful) {
                BookWyrmUtils.closeQuietly(response)
                return@withContext null
            }
            val body = response.body()?.string()?.trimStart().orEmpty()
            if (!body.startsWith("[")) return@withContext null
            @Suppress("DEPRECATION")
            com.google.gson.JsonParser().parse(body).asJsonArray
                .mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject?.get("key")?.takeIf { k -> k.isJsonPrimitive }?.asString }
                .firstOrNull { it.contains("/book/") }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    /**
     * Extrae mensajes de error visibles del formulario BookWyrm, ignorando plantillas y elementos
     * ocultos como `#status-error-message` que existen de forma fija en layout.html.
     */
    internal fun extractFormErrors(doc: org.jsoup.nodes.Document): List<String> {
        val visible = doc.select(".notification.is-danger, .message.is-danger, .help.is-danger, ul.errorlist li")
            .filter { el ->
                !el.hasClass("is-hidden") &&
                el.id() != "status-error-message" &&
                el.closest("#live-messages") == null &&
                el.parents().none { it.hasClass("is-hidden") }
            }
        // Los errores de verdad van dentro del formulario, junto a su campo. Fuera solo queda el
        // aviso de «no se pudo guardar, mira los errores de abajo», que llega traducido al idioma
        // de la instancia y no dice nada por sí solo: si hay errores dentro, el aviso sobra.
        val inForm = visible.filter { it.closest("form") != null }
        val chosen = inForm.ifEmpty { visible }
        return chosen
            .map { el -> withFieldLabel(doc, el, el.text().trim()) }
            .filter { it.isNotEmpty() && !it.contains("see errors below", ignoreCase = true) }
            .distinct()
    }

    /**
     * Antepone el nombre del campo al error («Fecha de publicación: Introduzca una fecha
     * válida»). BookWyrm mete los errores de cada campo en un `div` con id `id_<campo>_error`.
     */
    private fun withFieldLabel(doc: org.jsoup.nodes.Document, el: org.jsoup.nodes.Element, message: String): String {
        if (message.isEmpty()) return message
        val holderId = el.parents().firstOrNull { it.id().matches(Regex("""^id_.+_error$""")) }?.id()
            ?: return message
        val field = holderId.removePrefix("id_").removeSuffix("_error")
        val label = (doc.selectFirst("label[for=id_$field]") ?: doc.selectFirst("label[for^=id_${field}_]"))
            ?.ownText()?.trim()?.trimEnd(':')?.trim()
            .orEmpty()
            .ifEmpty { field.replace('_', ' ') }
        return "$label: $message"
    }

    /**
     * Envía la confirmación final de la creación del libro (/create-book/confirm).
     */
    private suspend fun sendConfirmCreateBook(
        api: BookWyrmApi,
        actionUrl: String,
        fields: List<Pair<String, String>>,
        coverBytes: ByteArray?,
        coverMimeType: String?
    ): CreateBookResult = withContext(Dispatchers.IO) {
        // BookWyrm ConfirmEditBook puede tardar mucho cuando seleccionas un autor existente:
        // hace llamadas síncronas a isni.oclc.org, procesa la imagen con Pillow y escribe en DB.
        // Si se corta (timeout, o 502/504 del proxy), el servidor puede haber creado el libro
        // igualmente: volver a enviar el formulario lo duplicaría. En vez de eso se busca por
        // ISBN si ya está, y si no se puede saber, se avisa en lugar de reintentar.
        val maxAttempts = 1
        var lastException: Exception? = null

        for (attempt in 1..maxAttempts) {
            try {
                val csrfToken = NetworkClient.currentCsrfToken().orEmpty()

                val requestBody: okhttp3.RequestBody = if (coverBytes != null && coverBytes.isNotEmpty()) {
                    val mediaType = (coverMimeType ?: "image/jpeg").toMediaTypeOrNull()
                    val multipart = okhttp3.MultipartBody.Builder().setType(okhttp3.MultipartBody.FORM)
                    var hasCsrf = false
                    for ((name, value) in fields) {
                        if (name == "csrfmiddlewaretoken") {
                            multipart.addFormDataPart(name, csrfToken.ifEmpty { value })
                            hasCsrf = true
                        } else {
                            multipart.addFormDataPart(name, value)
                        }
                    }
                    if (!hasCsrf && csrfToken.isNotEmpty()) {
                        multipart.addFormDataPart("csrfmiddlewaretoken", csrfToken)
                    }
                    multipart.addFormDataPart("cover", "cover.jpg", coverBytes.toRequestBody(mediaType))
                    multipart.build()
                } else {
                    val formBody = okhttp3.FormBody.Builder()
                    var hasCsrf = false
                    for ((name, value) in fields) {
                        if (name == "csrfmiddlewaretoken") {
                            formBody.add(name, csrfToken.ifEmpty { value })
                            hasCsrf = true
                        } else {
                            formBody.add(name, value)
                        }
                    }
                    if (!hasCsrf && csrfToken.isNotEmpty()) {
                        formBody.add("csrfmiddlewaretoken", csrfToken)
                    }
                    formBody.build()
                }

                val response = api.postForm(actionUrl, requestBody)
                if (response.code() in 301..303) {
                    val location = response.headers()["Location"].orEmpty()
                    val fullUrl = if (location.startsWith("http")) {
                        location
                    } else {
                        val base = java.net.URL(actionUrl)
                        "${base.protocol}://${base.host}/${location.trimStart('/')}"
                    }
                    val bookId = fullUrl.substringAfterLast("/book/").substringBefore("/").substringBefore("-").substringBefore("?")
                    return@withContext CreateBookResult.Created(fullUrl, bookId)
                }

                // Un 502/504 puede ser timeout del proxy inverso (nginx) esperando a BookWyrm
                // mientras éste consulta ISNI: puede que el libro se haya creado.
                if (response.code() in setOf(502, 504)) {
                    BookWyrmUtils.closeQuietly(response)
                    return@withContext afterInterruptedConfirm(api, actionUrl, fields, response.code())
                }

                val html = runCatching { response.body()?.string() }.getOrNull().orEmpty()

                // Otra ronda de preguntas (BookWyrm vuelve a preguntar por la serie si al decir
                // «serie nueva» encuentra alguna parecida de los mismos autores).
                if (response.code() == 200 && html.isNotEmpty()) {
                    val cleanBase = java.net.URL(actionUrl).let { "${it.protocol}://${it.host}" }
                    val step = parseCreateConfirmation(html, actionUrl, cleanBase)
                    if (step is ConfirmationStep.Ask) {
                        return@withContext CreateBookResult.NeedsAuthorConfirmation(step.form, step.options)
                    }
                }

                val doc = org.jsoup.Jsoup.parse(html, actionUrl)
                val errors = extractFormErrors(doc)

                val errorMsg = errors.joinToString("\n")
                val fallbackError = when (response.code()) {
                    502, 504 -> "El servidor o proxy de BookWyrm tardó demasiado en responder (Error ${response.code()}). Puede que la instancia esté sobrecargada."
                    else -> "Error del servidor (${response.code()})"
                }
                return@withContext CreateBookResult.Error(errorMsg.ifBlank { fallbackError })
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                lastException = e
                // El servidor tardó demasiado (p. ej. consultando isni.oclc.org): puede que el
                // libro se haya creado de todos modos.
                if (e is java.net.SocketTimeoutException) {
                    return@withContext afterInterruptedConfirm(api, actionUrl, fields, null)
                }
                val isTimeout = e is java.net.SocketTimeoutException
                val msg = if (isTimeout) {
                    "Tiempo de espera agotado al confirmar el libro. La instancia puede estar saturada o tardando en verificar el autor."
                } else {
                    e.message ?: "Unknown error"
                }
                return@withContext CreateBookResult.Error(msg)
            }
        }
        val isTimeout = lastException is java.net.SocketTimeoutException
        val finalMsg = if (isTimeout) {
            "Tiempo de espera agotado al confirmar el libro. La instancia tardó demasiado en procesar la solicitud."
        } else {
            lastException?.message ?: "Unknown error"
        }
        CreateBookResult.Error(finalMsg)
    }

    /**
     * Una lectura (readthrough) ya registrada en la página del libro.
     * Las fechas vienen en ISO (yyyy-MM-dd) y cualquiera de las dos puede faltar.
     */
    data class Readthrough(
        val id: String,
        val startDate: String?,
        val finishDate: String?
    )

    /**
     * Todo lo necesario para poner o cambiar las fechas de lectura de un libro: las lecturas
     * que ya tiene (con su id, para editarlas) y los identificadores ocultos que espera el
     * formulario «Add read dates» de BookWyrm.
     */
    data class ReadDatesContext(
        val bookId: String,
        val userId: String,
        val csrfToken: String,
        val readthroughs: List<Readthrough>
    )

    /** Lo que la página del libro cuenta de sus fechas de lectura. */
    data class ParsedReadDates(
        val bookId: String?,
        val userId: String?,
        val readthroughs: List<Readthrough>
    )

    /**
     * Extrae del HTML de la página del libro las lecturas registradas y los identificadores
     * del formulario. BookWyrm dibuja un modal de edición por lectura, con el id oculto y
     * las fechas ya puestas, y siempre uno de alta con el libro y el usuario, haya lecturas
     * o no. Los modales se buscan por la acción de su formulario porque el id del modal lo
     * comparten también trozos suyos que no llevan las fechas (p. ej. la cabecera).
     */
    fun parseReadDates(html: String): ParsedReadDates {
        val doc = org.jsoup.Jsoup.parse(html)

        val editForms = doc.select("form[action*=edit-readthrough]")
            .ifEmpty { doc.select("[id^=edit_readthrough_]:has(input[name=start_date])") }
            .ifEmpty { doc.select("form:has(input[name=start_date]):has(input[name=id])") }
        val readthroughs = editForms
            .mapNotNull { form ->
                val id = form.selectFirst("input[name=id]")
                    ?.attr("value")?.trim()?.ifEmpty { null } ?: return@mapNotNull null
                Readthrough(
                    id = id,
                    startDate = form.selectFirst("input[name=start_date]")
                        ?.attr("value")?.trim()?.ifEmpty { null },
                    finishDate = form.selectFirst("input[name=finish_date]")
                        ?.attr("value")?.trim()?.ifEmpty { null }
                )
            }
            .distinctBy { it.id }

        val addForm = doc.selectFirst("form[action*=create-readthrough]")
            ?: doc.selectFirst("#add-readthrough")
        val bookId = addForm?.selectFirst("input[name=book]")?.attr("value")?.trim()?.ifEmpty { null }
            ?: extractEditionId(html)
        val userId = addForm?.selectFirst("input[name=user]")?.attr("value")?.trim()?.ifEmpty { null }
            ?: extractHiddenFieldValue(html, "user")

        return ParsedReadDates(bookId, userId, readthroughs)
    }

    /**
     * Descarga la página del libro y devuelve lo necesario para poner o cambiar sus fechas.
     *
     * @return null si la página no se pudo leer o no trae el formulario (sesión caducada).
     */
    /**
     * Una estantería propia del usuario en la que está este libro, tal y como la declara el
     * formulario oculto de quitarlo de ella.
     *
     * @property identifier El nombre en el sistema («favoritter-4337»), que es lo que pide
     *   `shelve/` para meter el libro.
     * @property shelfId El número de la estantería, que es lo que pide `unshelve/` para
     *   sacarlo. No son lo mismo y no se pueden intercambiar.
     * @property bookId El número del libro en esa página, el otro campo del formulario.
     */
    data class ShelfPlacement(
        val identifier: String,
        val shelfId: String,
        val bookId: String
    )

    /**
     * Todas las estanterías en las que está el libro, no solo la primera.
     *
     * La página trae un formulario de quitar por cada una, y un libro puede estar a la vez en
     * «Leídos» y en una propia: eso es justo lo que hace posible marcarlo como favorito sin
     * sacarlo de donde estaba. Se lee de la misma página que ya se descarga para lo demás,
     * así que no cuesta una petición aparte.
     */
    /** Los cuatro identificadores que crea BookWyrm en toda cuenta nueva. */
    val SYSTEM_SHELVES = setOf("to-read", "reading", "read", "stopped-reading")

    /**
     * Una estantería del usuario.
     *
     * @property identifier Lo que pide `shelve/` («read», «favoritter-315769»).
     * @property name El nombre que se le ve.
     * @property isSystem Si es una de las cuatro de BookWyrm. **Solo eso las distingue**: no
     *   se puede deducir de la forma del identificador, porque una propia puede llamarse
     *   «did-not-finish» sin número detrás.
     */
    data class UserShelf(
        val identifier: String,
        val name: String,
        val isSystem: Boolean
    )

    /**
     * Todas las estanterías del usuario, las de serie y las suyas.
     *
     * Salen de la fila de pestañas de «tus libros», que es la única lista completa que da la
     * instancia. **No sirve el desplegable de la página del libro**: allí lo que se ve son los
     * pasos de lectura —«empezar», «terminar»—, no las estanterías, y confundirlos ofrece
     * «Finish reading» como si fuera un sitio donde guardar libros.
     */
    suspend fun getUserShelves(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String
    ): List<UserShelf> = withContext(Dispatchers.IO) {
        try {
            val base = (if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl")
                .trimEnd('/')
            val user = username.removePrefix("@").substringBefore("@").trim()
            val html = fetchHtmlWithRedirects(api, "$base/user/$user/books", "$base/")
            if (html.isEmpty()) return@withContext emptyList()
            org.jsoup.Jsoup.parse(html)
                .select("#tour-user-shelves a[href*=/books/]")
                .mapNotNull { link ->
                    val identifier = link.attr("href").trimEnd('/').substringAfterLast("/books/")
                        .substringAfterLast('/').trim()
                    // «Todos los libros» apunta a /books sin nada detrás: no es una estantería.
                    if (identifier.isEmpty() || identifier == "books") return@mapNotNull null
                    UserShelf(
                        identifier = identifier,
                        name = link.text().trim().ifEmpty { identifier },
                        isSystem = identifier in SYSTEM_SHELVES
                    )
                }
                .distinctBy { it.identifier }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            emptyList()
        }
    }

    /** Lo que pide el formulario de crear una estantería, aparte del nombre. */
    data class ShelfCreateContext(val userId: String, val csrfToken: String)

    /**
     * Saca de la página de «tus libros» lo que hace falta para crear una estantería.
     *
     * El formulario está ahí escondido, con el usuario y el token ya puestos. Es preferible a
     * sacarlos de la página de un libro, que es de donde se cogían: crear una estantería no
     * tiene por qué depender de tener un libro delante.
     */
    suspend fun getShelfCreateContext(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String
    ): ShelfCreateContext? = withContext(Dispatchers.IO) {
        try {
            val base = (if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl")
                .trimEnd('/')
            val user = username.removePrefix("@").substringBefore("@").trim()
            val html = fetchHtmlWithRedirects(api, "$base/user/$user/books", "$base/")
            if (html.isEmpty()) return@withContext null
            val form = org.jsoup.Jsoup.parse(html).selectFirst("form[name=create-shelf]")
                ?: return@withContext null
            val userId = form.selectFirst("input[name=user]")?.attr("value")?.trim()
            val csrf = form.selectFirst("input[name=csrfmiddlewaretoken]")?.attr("value")?.trim()
            if (userId.isNullOrEmpty() || csrf.isNullOrEmpty()) null
            else ShelfCreateContext(userId, csrf)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    /**
     * El número de una estantería, que es lo único que acepta `unshelve/`.
     *
     * Se lee del formulario de quitar de la propia página de la estantería. **No se deduce del
     * identificador**: «favoritter-315769» acaba en su número por casualidad, y
     * «did-not-finish» no acaba en ninguno.
     *
     * @return null si la estantería está vacía —entonces no hay formulario, pero tampoco hay
     *   nada que quitar— o si no se pudo leer.
     */
    suspend fun getShelfNumber(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String,
        identifier: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            val base = (if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl")
                .trimEnd('/')
            val user = username.removePrefix("@").substringBefore("@").trim()
            val html = fetchHtmlWithRedirects(api, "$base/user/$user/books/$identifier", "$base/")
            if (html.isEmpty()) return@withContext null
            org.jsoup.Jsoup.parse(html)
                .select("form[action$=/unshelve/], form[action=/unshelve/]")
                .firstNotNullOfOrNull { form ->
                    form.selectFirst("input[name=shelf]")?.attr("value")?.trim()?.ifEmpty { null }
                }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    suspend fun getShelfPlacements(
        api: BookWyrmApi,
        bookUrl: String
    ): List<ShelfPlacement> = withContext(Dispatchers.IO) {
        try {
            val localUrl = resolveLocalBookUrl(api, bookUrl) ?: bookUrl
            val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
            val html = fetchBookPage(api, localUrl, baseUrl)
            if (html.isEmpty()) return@withContext emptyList()
            val doc = org.jsoup.Jsoup.parse(html)
            doc.select("form[name^=unshelve-]").mapNotNull { form ->
                val identifier = form.attr("name").removePrefix("unshelve-").trim()
                val shelfId = form.selectFirst("input[name=shelf]")?.attr("value")?.trim()
                val bookId = form.selectFirst("input[name=book]")?.attr("value")?.trim()
                if (identifier.isEmpty() || shelfId.isNullOrEmpty() || bookId.isNullOrEmpty()) {
                    null
                } else {
                    ShelfPlacement(identifier, shelfId, bookId)
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            emptyList()
        }
    }

    suspend fun getReadDatesContext(
        api: BookWyrmApi,
        bookUrl: String
    ): ReadDatesContext? = withContext(Dispatchers.IO) {
        try {
            val localUrl = resolveLocalBookUrl(api, bookUrl) ?: bookUrl
            val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
            val html = fetchBookPage(api, localUrl, baseUrl)
            if (html.isEmpty()) return@withContext null

            val parsed = parseReadDates(html)
            // Sin el id del libro en el formulario se intenta extraer el de la edición;
            // como último recurso el de la propia URL.
            val bookId = parsed.bookId
                ?: extractEditionId(html)
                ?: BookWyrmUtils.extractBookId(localUrl).takeIf { it.isNotEmpty() }
                ?: return@withContext null
            val userId = parsed.userId
                ?: extractHiddenFieldValue(html, "user")
                ?: return@withContext null

            // Token sin enmascarar de la cookie: es el que Django compara siempre bien.
            // Si el jar aún no lo tiene, sirve el del propio formulario de la página.
            val csrfToken = NetworkClient.currentCsrfToken() ?: extractCsrfToken(html)

            ReadDatesContext(bookId, userId, csrfToken, parsed.readthroughs)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    suspend fun scrapeHomeFeed(
        api: BookWyrmApi,
        instanceUrl: String,
        maxPages: Int = 2
    ): List<com.ferlagod.rocinante.data.model.TimelineUiItem> = withContext(Dispatchers.IO) {
        val allItems = mutableListOf<com.ferlagod.rocinante.data.model.TimelineUiItem>()
        val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
        val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"

        for (page in 1..maxPages) {
            val pageItems = scrapeHomeFeedPage(api, baseUrl, page)
            if (pageItems.isNullOrEmpty()) break
            allItems.addAll(pageItems)
        }

        allItems.distinctBy { 
            val key = it.id.takeIf { id -> id.isNotBlank() && !id.startsWith("scraped-") }
                ?: it.objectId.takeIf { oid -> oid.isNotBlank() && !oid.startsWith("scraped-") }
                ?: "${it.actorName}_${it.published}_${it.type}_${it.bookUrl.orEmpty()}_${it.content.take(30)}"
            key
        }
    }

    /**
     * Una página del feed de inicio. Devuelve null si no se pudo leer (red, sesión, HTML vacío)
     * y una lista, quizá vacía, si se leyó. Ojo: el paginador de Django que usa BookWyrm
     * responde a una página que no existe con la última, así que quien pagina debe parar cuando
     * una página no trae nada nuevo, no cuando viene vacía.
     */
    suspend fun scrapeHomeFeedPage(
        api: BookWyrmApi,
        instanceUrl: String,
        page: Int
    ): List<com.ferlagod.rocinante.data.model.TimelineUiItem>? = withContext(Dispatchers.IO) {
        val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
        val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
        try {
            val feedUrl = if (page <= 1) baseUrl else "${baseUrl}?page=$page"
            val html = fetchHtmlWithRedirects(api, feedUrl, baseUrl)
            if (html.isEmpty()) return@withContext null
            parseStatusCards(org.jsoup.Jsoup.parse(html), baseUrl)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    /**
     * Lo que el usuario ha publicado sobre un libro: sus reseñas, comentarios y citas.
     *
     * Sale de las mismas pestañas que enseña la ficha del libro en la web («Tus reseñas», «Tus
     * comentarios», «Tus citas»), que BookWyrm sirve en `/book/<id>/review`, `/comment` y
     * `/quote` con los estados del usuario que mira, sea cual sea su privacidad. Antes se sacaba
     * del outbox, que a quien no es otra instancia de BookWyrm le da las reseñas como `Article`
     * y los comentarios y citas como `Note`, y solo con lo público: nunca aparecía lo publicado
     * solo para seguidores. Solo la primera página de cada una (15 estados).
     *
     * @return los estados, del más reciente al más antiguo; null si no se pudo leer ninguna de
     *   las tres páginas, para que quien llama recurra a otra fuente.
     */
    suspend fun scrapeOwnBookStatuses(
        api: BookWyrmApi,
        bookUrl: String
    ): List<com.ferlagod.rocinante.data.model.TimelineUiItem>? = withContext(Dispatchers.IO) {
        try {
            val localUrl = canonicalBookUrl(resolveLocalBookUrl(api, bookUrl) ?: bookUrl)
            val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
            var anyRead = false
            val dated = mutableListOf<Pair<java.time.LocalDate?, com.ferlagod.rocinante.data.model.TimelineUiItem>>()
            for (kind in listOf("review", "comment", "quote")) {
                val html = fetchHtmlWithRedirects(api, "$localUrl/$kind", baseUrl)
                if (html.isEmpty()) continue
                anyRead = true
                val doc = org.jsoup.Jsoup.parse(html)
                val language = doc.selectFirst("html")?.attr("lang")?.trim()?.ifEmpty { null }
                parseOwnStatusesPage(doc, baseUrl).forEach { item ->
                    dated += BookWyrmUtils.parseReviewDate(item.published, language) to item
                }
            }
            if (!anyRead) return@withContext null
            // Cada pestaña viene ya ordenada; juntas hay que ordenarlas por fecha. Las que no
            // se entienden van al final, en el orden en que llegaron.
            dated.sortedByDescending { it.first ?: java.time.LocalDate.MIN }
                .map { it.second }
                .distinctBy { it.id }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    /**
     * Los estados de una de esas pestañas: cada uno es un `div.block` dentro de `#reviews` que
     * envuelve la tarjeta (`article.card`) del estado.
     */
    internal fun parseOwnStatusesPage(
        doc: org.jsoup.nodes.Document,
        baseUrl: String
    ): List<com.ferlagod.rocinante.data.model.TimelineUiItem> {
        val cards = doc.select("#reviews .block:has(> article.card)")
        return parseStatusCards(doc, baseUrl, cards)
    }

    suspend fun fetchHtmlWithRedirects(
        api: BookWyrmApi,
        url: String,
        baseUrl: String
    ): String {
        var currentUrl = url
        for (i in 0..3) {
            val response = api.getRawHtmlResponse(currentUrl)
            if (response.isSuccessful) {
                return response.body()?.string() ?: ""
            }
            // Lo que no se lee se cierra, o la conexión se queda ocupada en el pool.
            BookWyrmUtils.closeQuietly(response)
            if (response.code() in 300..399) {
                val location = response.headers()["Location"]
                // Sesión caducada: Django manda al login. Antes se seguía y se devolvía el HTML
                // del formulario de entrada como si fuera la página pedida, y cada pantalla se
                // quedaba vacía sin decir por qué. El cliente ya avisa de la caducidad.
                if (NetworkClient.isLoginLocation(location, response.raw().request.url)) break
                if (location?.contains(AnubisClearance.CHALLENGE_PATH) == true) break
                if (location != null) {
                    currentUrl = if (location.startsWith("http")) location else {
                        val base = try {
                            val uri = java.net.URI(currentUrl)
                            "${uri.scheme}://${uri.host}"
                        } catch (_: Exception) {
                            baseUrl.trimEnd('/')
                        }
                        "$base/${location.trimStart('/')}"
                    }
                } else break
            } else break
        }
        return ""
    }

    /**
     * Lee los estados de una página de BookWyrm.
     *
     * @param cards las envolturas de cada estado, si quien llama ya sabe dónde están; si no, se
     *   buscan como en el feed de inicio.
     */
    private fun parseStatusCards(
        document: org.jsoup.nodes.Document,
        baseUrl: String,
        cards: List<org.jsoup.nodes.Element>? = null
    ): List<com.ferlagod.rocinante.data.model.TimelineUiItem> {
        val items = mutableListOf<com.ferlagod.rocinante.data.model.TimelineUiItem>()
        val cleanBase = baseUrl.trimEnd('/')

        var elements: List<org.jsoup.nodes.Element> = cards ?: document.select("#feed > .block:has(.status-info, [itemprop=author], .media, time), .column.is-two-thirds > .block:has(.status-info, [itemprop=author], .media, time)")
        
        if (elements.isEmpty() && cards == null) {
            val statusElements = document.select(
                "[data-date], .block[data-id], .is-flex.is-align-items-stretch:has([itemprop=author], time)"
            )
            elements = if (statusElements.isEmpty()) document.select(".block:has(time):has([itemprop=author], img)") else statusElements
        }

        for (element in elements) {
            try {
                val timeElement = element.selectFirst("time")
                val breadcrumbDate = element.selectFirst(".breadcrumb li a")?.text() ?: ""
                val publishedDate = timeElement?.attr("datetime")?.takeIf { it.isNotBlank() } 
                    ?: timeElement?.text()?.takeIf { it.isNotBlank() } 
                    ?: breadcrumbDate



                val permalinkElement = element.select("a").firstOrNull { a ->
                    val href = a.attr("href")
                    href.contains("/status/") || href.contains("/review/") ||
                    href.contains("/comment/") || href.contains("/quotation/") ||
                    href.contains("/reviewrating/") || href.contains("/generatednote/") ||
                    href.contains("/boost/")
                }
                val statusId = permalinkElement?.attr("href")?.let { href ->
                    resolveUrl(href, cleanBase)
                } ?: "scraped-${publishedDate.hashCode()}-${items.size}"

                val avatarImg = element.selectFirst(".media-left img")
                    ?: element.selectFirst("img.avatar")
                    ?: element.selectFirst("img[src*=avatar]")
                val avatarSrc = avatarImg?.attr("src") ?: ""
                val avatarUrl = resolveUrl(avatarSrc, cleanBase)

                val actorLink = element.selectFirst("[itemprop=author] a[itemprop=url]")
                    ?: element.selectFirst("[itemprop=author] a")
                    ?: element.selectFirst(".status-info a")
                    ?: element.selectFirst("a[href*='/user/']")
                    
                val actorNameElement = element.selectFirst("[itemprop=author] [itemprop=name]")
                val actorName = actorNameElement?.text()?.trim() 
                    ?: actorLink?.text()?.trim() 
                    ?: ""
                    
                val actorUrl = actorLink?.attr("href")?.let { href ->
                    resolveUrl(href, cleanBase)
                } ?: ""

                val statusType = detectStatusType(element, statusId)

                var rawContent = ""
                if (statusType == "Quotation") {
                    val quoteDiv = element.selectFirst(".quote.block")
                    val quoteElement = quoteDiv?.selectFirst("blockquote") ?: element.selectFirst("blockquote")
                    val quoteText = quoteElement?.text()?.trim() ?: ""
                    
                    val pText = quoteDiv?.selectFirst("p")?.text()?.trim() ?: ""
                    val parenMatches = "\\([^)]*\\d+[^)]*\\)".toRegex().findAll(pText).toList()
                    val pageText = parenMatches.lastOrNull()?.value ?: ""
                    
                    val commentElement = element.selectFirst("[itemprop=reviewBody]")
                        ?: element.selectFirst(".content .e-content")
                        ?: element.selectFirst(".e-content")
                    var commentContent = ""
                    
                    if (commentElement != null) {
                        val commentClone = commentElement.clone()
                        commentClone.select(".quote.block").remove()
                        commentClone.select("blockquote").remove()
                        commentContent = commentClone.text().trim()
                    }
                    
                    if (quoteText.isNotEmpty()) {
                        rawContent = "«$quoteText»"
                        if (pageText.isNotEmpty()) {
                            rawContent += " $pageText"
                        }
                        if (commentContent.isNotEmpty()) {
                            rawContent += " — $commentContent"
                        }
                    } else {
                        rawContent = commentContent
                    }
                    
                    if (rawContent.isBlank()) {
                        val fallbackContent = element.selectFirst("div.content")
                        rawContent = fallbackContent?.text() ?: ""
                    }
                } else {
                    val contentElement = element.selectFirst("[itemprop=reviewBody]")
                        ?: element.selectFirst(".content .quote .e-content")
                        ?: element.selectFirst(".content .e-content")
                        ?: element.selectFirst(".e-content")
                        ?: element.selectFirst("blockquote")
                        ?: element.selectFirst("div.content")
                    rawContent = contentElement?.html() ?: ""
                }

                val reviewTitle = element.selectFirst("h3[itemprop=name]")?.text()
                    ?: element.selectFirst(".review-title")?.text()
                    ?: ""

                val fullContent = if (reviewTitle.isNotEmpty() && rawContent.isNotEmpty()) {
                    "$reviewTitle — $rawContent"
                } else if (reviewTitle.isNotEmpty()) {
                    reviewTitle
                } else {
                    rawContent
                }

                val cleanContent = com.ferlagod.rocinante.utils.HtmlUtils.stripHtml(fullContent)

                val headerText = element.selectFirst(".status-info")?.text()
                    ?: element.selectFirst(".card-header-title")?.text()
                    ?: ""
                val displayContent = if (cleanContent.isBlank() && headerText.isNotBlank()) {
                    com.ferlagod.rocinante.utils.HtmlUtils.stripHtml(headerText)
                } else {
                    cleanContent
                }

                val coverImg = element.selectFirst(".media-right img")
                    ?: element.selectFirst(".book-cover img, .cover img, .cover-container img, figure.image img")
                    ?: element.selectFirst("img[src*='/covers/'], img[src*='images/covers'], img[src*='/images/'], img[src*='/media/']")
                    ?: element.selectFirst("img[alt*='cover' i], img[alt*='portada' i]")
                    ?: element.selectFirst("img.book-preview-image, [itemprop=image] img, .is-cover img, img.is-cover")
                    ?: element.selectFirst("a[href*='/book/'] img, a[href*='/edition/'] img, a[href*='/work/'] img")
                val coverSrc = coverImg?.attr("src")?.ifEmpty { coverImg.attr("data-src") }?.ifEmpty { coverImg.attr("data-original") } ?: ""
                
                val bookLink = element.selectFirst("a[href*='/book/'], a[href*='/edition/'], a[href*='/work/']")
                val bookUrl = bookLink?.attr("href")?.let { href ->
                    resolveUrl(href, cleanBase)
                }

                var bookCoverUrl = resolveUrl(coverSrc, cleanBase).takeIf { it.isNotEmpty() }
                if (bookCoverUrl == null && bookUrl != null) {
                    bookCoverUrl = bookCoverCache[bookUrl] ?: bookCoverCache[canonicalBookUrl(bookUrl)]
                } else if (bookCoverUrl != null && bookUrl != null) {
                    bookCoverCache[bookUrl] = bookCoverUrl
                    bookCoverCache[canonicalBookUrl(bookUrl)] = bookCoverUrl
                }

                var localId: String? = null
                var isLikedByMe = false
                var isBoostedByMe = false
                
                // Bookwyrm renders BOTH favorite and unfavorite forms. 
                // The active one doesn't have the 'is-hidden' class.
                val anyFavForm = element.selectFirst("form[action*=/favorite/], form[action*=/unfavorite/]")
                if (anyFavForm != null) {
                    val action = anyFavForm.attr("action")
                    val match = """/(favorite|unfavorite)/(\d+)""".toRegex().find(action)
                    if (match != null) {
                        localId = match.groupValues[2]
                    }
                }
                
                val isHidden = { form: org.jsoup.nodes.Element -> form.hasClass("is-hidden") || form.attr("style").replace(" ", "").contains("display:none") }
                
                val unfavForm = element.select("form[name=unfavorite], form[action*=/unfavorite/]").firstOrNull { !isHidden(it) }
                if (unfavForm != null) {
                    isLikedByMe = true
                }

                val unboostForm = element.select("form[name=unboost], form[action*=/unboost/]").firstOrNull { !isHidden(it) }
                if (unboostForm != null) {
                    isBoostedByMe = true
                }

                if (localId == null) {
                    val anyBoostForm = element.selectFirst("form[action*=/boost/], form[action*=/unboost/]")
                    if (anyBoostForm != null) {
                        val action = anyBoostForm.attr("action")
                        val match = """/(boost|unboost)/(\d+)""".toRegex().find(action)
                        if (match != null) {
                            localId = match.groupValues[2]
                        }
                    }
                }
                if (localId == null) {
                    val replyPanel = element.selectFirst("[id^=show_comment_]")
                    if (replyPanel != null) {
                        val idAttr = replyPanel.attr("id")
                        val extracted = idAttr.removePrefix("show_comment_")
                        if (extracted.all { it.isDigit() }) {
                            localId = extracted
                        }
                    }
                }

                val bookInfo = parseStatusBookInfo(element)
                // Una nota generada («terminó de leer») no tiene texto propio: lo que salía era
                // la cabecera repetida, con fecha y privacidad. Con el libro y la acción ya a la
                // vista, sobra.
                // Lo mismo una valoración sin reseña («valoró *Libro*: ★★★»): las estrellas ya
                // están en la tarjeta.
                val isRatingOnly = statusId.contains("/reviewrating/")
                val shownContent = if (cleanContent.isBlank() && (statusType == "Add" || isRatingOnly) &&
                    bookInfo.title != null && bookInfo.actionPhrase != null
                ) "" else displayContent

                val item = com.ferlagod.rocinante.data.model.TimelineUiItem(
                    id = statusId,
                    type = statusType,
                    published = publishedDate,
                    content = shownContent,
                    bookCoverUrl = bookCoverUrl,
                    bookUrl = bookUrl,
                    actorName = actorName,
                    actorAvatarUrl = avatarUrl.takeIf { it.isNotEmpty() },
                    objectId = localId ?: statusId,
                    isLikedByMe = isLikedByMe,
                    isBoostedByMe = isBoostedByMe,
                    bookTitle = bookInfo.title,
                    bookAuthor = bookInfo.author,
                    rating = bookInfo.rating,
                    contentWarning = bookInfo.contentWarning,
                    actionLabel = if (statusType == "Add" || isRatingOnly) bookInfo.actionPhrase else null
                )
                
                // Ítem vacío (sin autor y sin texto y sin libro): no aporta nada, se descarta.
                val isMeaningless = (item.actorName.isBlank() && item.actorAvatarUrl.isNullOrEmpty()) || 
                    (item.content.isBlank() && item.bookUrl.isNullOrEmpty() && item.bookCoverUrl.isNullOrEmpty())
                if (isMeaningless) {
                    continue
                }
                
                items.add(item)
            } catch (_: Exception) {
                continue
            }
        }

        return items
    }

    /** Lo que una tarjeta del feed cuenta del libro, además del texto. */
    internal data class StatusBookInfo(
        val title: String?,
        val author: String?,
        val rating: Double?,
        val contentWarning: String?,
        val actionPhrase: String? = null
    )

    /**
     * Libro, autor, nota y aviso de spoiler de un estado del feed.
     *
     * BookWyrm los pone en la cabecera («citó *Libro* de *Autor*», «valoró *Libro*: ★★★★»),
     * dentro del h3 que lleva el enlace al libro; se busca por los enlaces y no por el texto,
     * que va en el idioma de quien mira. La nota de una reseña va además en su metadato
     * schema.org, que es lo más fiable. El spoiler es el bloque `show_status_cw_<id>` que la
     * web esconde detrás de «Mostrar más», con el aviso escrito justo antes.
     */
    internal fun parseStatusBookInfo(element: org.jsoup.nodes.Element): StatusBookInfo {
        val header = element.select("h3").firstOrNull { it.selectFirst("a[href*='/book/']") != null }
        val title = header?.selectFirst("a[href*='/book/']")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val author = header?.select("a[href*='/author/']")
            ?.map { it.text().trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString(", ")

        val metaRating = element.selectFirst("[itemprop=reviewRating] meta[itemprop=ratingValue]")
            ?.attr("content")?.replace(',', '.')?.toDoubleOrNull()
        val headerRating = header?.selectFirst(".stars")?.let { stars ->
            val full = stars.select(".icon-star-full").size
            val half = stars.select(".icon-star-half").size
            (full + half * 0.5).takeIf { it > 0 }
        }
        val rating = (metaRating ?: headerRating)?.takeIf { it in 0.5..5.0 }

        val hidden = element.selectFirst("[id^=show_status_cw_]")
        val contentWarning = hidden?.let {
            val button = element.selectFirst("[data-controls^=show_status_cw]")
            val holder = button?.parent()
            val text = holder?.clone()?.also { clone ->
                // Si el botón cuelga de un bloque más grande, que no se cuele el propio spoiler.
                clone.select("button, [data-controls], [id^=show_status_cw_]").remove()
            }?.text()?.trim().orEmpty()
            text.take(200)
        }
        // Lo que hizo quien publica, tal y como lo escribe la cabecera entre su nombre y el
        // libro («terminó de leer», «finished reading», «ha iniziato a leggere»). Ya viene en
        // el idioma de quien mira, así que no hay que adivinarlo a partir de palabras sueltas.
        val actionPhrase = header?.let { h3 ->
            val bookLink = h3.selectFirst("a[href*='/book/']") ?: return@let null
            val sb = StringBuilder()
            var started = h3.selectFirst("[itemprop=author]") == null
            for (node in h3.childNodes()) {
                if (node is org.jsoup.nodes.Element && node.hasAttr("itemprop") && node.attr("itemprop") == "author") {
                    started = true
                    continue
                }
                if (node == bookLink || (node is org.jsoup.nodes.Element && node.selectFirst("a[href*='/book/']") != null)) break
                if (started) {
                    sb.append(if (node is org.jsoup.nodes.TextNode) node.text() else (node as? org.jsoup.nodes.Element)?.text().orEmpty())
                }
            }
            sb.toString().replace(Regex("\\s+"), " ").trim().trimEnd(':').trim().takeIf { it.isNotEmpty() && it.length <= 60 }
        }
        return StatusBookInfo(title, author, rating, contentWarning, actionPhrase)
    }

    /**
     * El tipo de un estado del feed. Se decide por lo que no depende del idioma —la dirección
     * del estado y la forma de la página— porque BookWyrm pinta el feed en el idioma de quien
     * lo mira: buscar «started reading» o «compartió» solo funcionaba en inglés y en español.
     * El texto queda como último recurso, para plantillas antiguas.
     */
    private fun detectStatusType(element: org.jsoup.nodes.Element, statusId: String): String {
        return when {
            statusId.contains("/review/") -> "Review"
            statusId.contains("/reviewrating/") -> "Review"
            statusId.contains("/comment/") -> "Comment"
            statusId.contains("/quotation/") -> "Quotation"
            // Las notas que genera BookWyrm al cambiar de estantería («empezó a leer»…).
            statusId.contains("/generatednote/") -> "Add"
            statusId.contains("/boost/") || isBoostCard(element) -> "Announce"
            element.selectFirst("[itemprop=reviewBody]") != null -> "Review"
            element.selectFirst("[itemprop=ratingValue]") != null -> "Review"
            element.selectFirst("blockquote") != null -> "Quotation"
            element.text().let { text ->
                text.contains("wants to read", ignoreCase = true) ||
                text.contains("quiere leer", ignoreCase = true) ||
                text.contains("started reading", ignoreCase = true) ||
                text.contains("empezó a leer", ignoreCase = true) ||
                text.contains("finished reading", ignoreCase = true) ||
                text.contains("terminó de leer", ignoreCase = true)
            } -> "Add"
            element.text().let { text ->
                text.contains("boosted", ignoreCase = true) ||
                text.contains("compartió", ignoreCase = true)
            } -> "Announce"
            else -> "Note"
        }
    }

    /**
     * ¿Es una difusión? BookWyrm la pinta como el enlace al perfil de quien difunde, la palabra
     * «boosted» traducida y, debajo, la tarjeta del estado difundido. Lo único que no depende del
     * idioma es eso: un enlace a un perfil **fuera** de la tarjeta. En un estado normal todo,
     * también el autor, va dentro de ella.
     */
    internal fun isBoostCard(element: org.jsoup.nodes.Element): Boolean {
        if (element.selectFirst(".card") == null) return false
        return element.select("a[href*=/user/]").any { link ->
            link.parents().none { it.hasClass("card") }
        }
    }

    private fun resolveUrl(src: String, cleanBase: String): String {
        if (src.isEmpty()) return ""
        return if (src.startsWith("http")) src else {
            val base = if (cleanBase.endsWith("/")) cleanBase.dropLast(1) else cleanBase
            val path = if (src.startsWith("/")) src else "/$src"
            "$base$path"
        }
    }

    suspend fun scrapeBookReviews(api: BookWyrmApi, bookUrl: String): List<ActivityPubActivity> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = runCatching {
                java.net.URL(bookUrl).let { "${it.protocol}://${it.host}/" }
            }.getOrNull() ?: return@withContext emptyList()
            val html = fetchBookPage(api, bookUrl, baseUrl)
            if (html.isEmpty()) return@withContext emptyList()
            val document = org.jsoup.Jsoup.parse(html)

            val reviewsList = mutableListOf<ActivityPubActivity>()
            val statusElements = document.select("#reviews article.card, #reviews .block.is-flex .media")

            for ((index, element) in statusElements.withIndex()) {
                val authorElement = element.selectFirst("[itemprop=author] a") ?: element.selectFirst(".card-header-title a")
                val authorName = element.selectFirst("[itemprop=name]")?.text() ?: authorElement?.text()?.trim() ?: "Unknown"
                val actorUrl = authorElement?.attr("href") ?: ""

                val contentElement = element.selectFirst("[itemprop=reviewBody]") ?: element.selectFirst("div.content")
                val contentText = contentElement?.html() ?: ""

                val titleElement = element.selectFirst("h3[itemprop=name]")
                val titleText = titleElement?.html()?.trim() ?: ""

                val finalContent = if (titleText.isNotEmpty()) {
                    "<strong>$titleText</strong><br><br>$contentText"
                } else {
                    contentText
                }

                val ratingMeta = element.selectFirst("meta[itemprop=ratingValue]")
                // Se conserva el decimal: con toInt() un 4,5 se quedaba en 4.
                val ratingValue = ratingMeta?.attr("content")?.toDoubleOrNull()

                val dateElement = element.selectFirst("time")
                var publishedDate = dateElement?.attr("datetime") ?: ""
                if (publishedDate.isEmpty()) {
                    val dateLink = element.select("a").firstOrNull {
                        it.attr("href").contains("/reviewrating/") || it.attr("href").contains("/review/") || it.attr("href").contains("/status/")
                    }
                    if (dateLink != null) {
                        publishedDate = dateLink.text()
                    }
                }

                val avatarElement = element.selectFirst(".media-left img") ?: element.selectFirst("img.avatar") ?: element.selectFirst("img")
                val avatarSrc = avatarElement?.attr("src") ?: ""
                val avatarUrl = if (avatarSrc.isNotEmpty()) {
                    if (avatarSrc.startsWith("http")) avatarSrc else {
                        val hostUrl = java.net.URL(bookUrl).let { "${it.protocol}://${it.host}" }
                        val cleanHost = hostUrl.trimEnd('/')
                        val cleanSrc = avatarSrc.trimStart('/')
                        "$cleanHost/$cleanSrc"
                    }
                } else ""

                val activity = ActivityPubActivity(
                    id = "$bookUrl/review/$index",
                    type = "Review",
                    actor = actorUrl,
                    name = authorName,
                    published = publishedDate,
                    rawObjectData = com.google.gson.Gson().toJsonTree(ActivityPubObject(
                        id = "$bookUrl/review/$index/object",
                        type = "Note",
                        content = finalContent,
                        name = null,
                        rating = ratingValue
                    )),
                    actorAvatarUrl = avatarUrl
                )
                reviewsList.add(activity)
            }

            reviewsList
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun getSuggestedUsers(api: BookWyrmApi, instanceUrl: String): List<SuggestedUser> = withContext(Dispatchers.IO) {
        try {
            val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
            val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
            val url = "${baseUrl}get-started/users/"
            
            val response = api.getRawHtmlResponse(url)
            if (!response.isSuccessful) return@withContext emptyList()
            
            val html = response.body()?.string() ?: return@withContext emptyList()
            val document = org.jsoup.Jsoup.parse(html)
            val users = mutableListOf<SuggestedUser>()
            
            val userElements = document.select(".column.is-flex .box a.has-text-default")
            for (element in userElements) {
                var profileUrl = element.attr("href")
                if (profileUrl.isNotEmpty() && !profileUrl.startsWith("http")) {
                    val cleanSrc = profileUrl.trimStart('/')
                    profileUrl = "$baseUrl$cleanSrc"
                }

                val nameElement = element.selectFirst("span.has-text-weight-bold")
                val name = nameElement?.attr("title")?.ifEmpty { nameElement.text() } ?: ""
                
                val handleSpan = element.select("span").lastOrNull { it.text().startsWith("@") }
                val handle = handleSpan?.attr("title")?.ifEmpty { handleSpan.text() } ?: ""
                
                val avatarImg = element.select("img").firstOrNull()
                var avatarUrl = avatarImg?.attr("src") ?: ""
                if (avatarUrl.isNotEmpty() && !avatarUrl.startsWith("http")) {
                    val cleanSrc = avatarUrl.trimStart('/')
                    avatarUrl = "$baseUrl$cleanSrc"
                }
                
                users.add(SuggestedUser(name, handle, avatarUrl, profileUrl))
            }
            users
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun getUnreadNotificationCount(api: BookWyrmApi, instanceUrl: String): Int = withContext(Dispatchers.IO) {
        try {
            val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
            val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"

            // Primero el contador que usa la propia web para refrescar el globo
            // (`{"count": n, ...}`): unos bytes en lugar de la portada entera cada pocos minutos.
            notificationCountFromApi(api, baseUrl)?.let { return@withContext it }

            // Si la instancia no lo tiene (o no contesta JSON), la portada como siempre.
            val html = fetchHtmlWithRedirects(api, baseUrl, baseUrl)
            if (html.isEmpty()) return@withContext 0
            
            val document = org.jsoup.Jsoup.parse(html)
            val badge = document.select("strong[data-poll=notifications]").first()
            val text = badge?.text()?.trim() ?: ""
            if (text.isNotEmpty()) text.toIntOrNull() ?: 0 else 0
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            0
        }
    }

    /** Notificaciones sin leer según `api/updates/notifications`, o null si no se pudo leer. */
    private suspend fun notificationCountFromApi(api: BookWyrmApi, baseUrl: String): Int? {
        return try {
            val response = api.getRawJsonResponse("${baseUrl}api/updates/notifications")
            if (!response.isSuccessful) {
                BookWyrmUtils.closeQuietly(response)
                return null
            }
            val raw = response.body()?.string()?.trim().orEmpty()
            if (!raw.startsWith("{")) return null
            @Suppress("DEPRECATION")
            val count = com.google.gson.JsonParser().parse(raw).asJsonObject.get("count")
            if (count != null && count.isJsonPrimitive && count.asJsonPrimitive.isNumber) count.asInt else null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    /**
     * Resultado estructurado del scraping de la vista de notificaciones, incluyendo notificaciones
     * personales de usuario y avisos globales del servidor emitidos por la administración.
     */
    data class ScrapedNotificationsResult(
        val notifications: List<NotificationUiItem>,
        val serverAnnouncements: List<ServerAnnouncementUiItem>
    )

    /**
     * Parsea los avisos o anuncios globales del servidor presentes en el layout HTML de BookWyrm.
     */
    fun parseServerAnnouncements(document: org.jsoup.nodes.Document, baseUrl: String): List<ServerAnnouncementUiItem> {
        val announcements = mutableListOf<ServerAnnouncementUiItem>()
        val elements = document.select("aside[data-hide^=hide_announcement_], aside.notification:has(a[data-id^=hide_announcement_])")
        for (element in elements) {
            val dataHide = element.attr("data-hide")
            val dismissLink = element.select("a[data-id^=hide_announcement_]").firstOrNull()
            val dataId = dismissLink?.attr("data-id") ?: ""
            val id = when {
                dataHide.startsWith("hide_announcement_") -> dataHide.removePrefix("hide_announcement_")
                dataId.startsWith("hide_announcement_") -> dataId.removePrefix("hide_announcement_")
                else -> java.util.UUID.randomUUID().toString()
            }

            val summaryEl = element.select("summary").firstOrNull()
            val eventDate = summaryEl?.select("strong")?.firstOrNull()?.text()?.trim()?.trimEnd(':')

            val preview = if (summaryEl != null) {
                val cloned = summaryEl.clone()
                cloned.select("strong, .details-close, span[aria-hidden]").remove()
                cloned.text().trim()
            } else {
                element.text().trim()
            }

            val contentBox = element.select(".box, div[id^=announcement_]").firstOrNull()
            val contentHtml = contentBox?.html()?.trim()?.takeIf { it.isNotEmpty() }
            val contentText = contentBox?.text()?.trim()?.takeIf { it.isNotEmpty() }

            val classNames = element.classNames()
            val displayType = when {
                classNames.any { it.contains("danger") } -> AnnouncementDisplayType.DANGER
                classNames.any { it.contains("warning") } -> AnnouncementDisplayType.WARNING
                classNames.any { it.contains("success") } -> AnnouncementDisplayType.SUCCESS
                classNames.any { it.contains("link") } -> AnnouncementDisplayType.INFO
                classNames.any { it.contains("primary") } -> AnnouncementDisplayType.PRIMARY
                else -> AnnouncementDisplayType.INFO
            }

            val userLink = element.select(".help a[href*='/user/'], a[href*='/user/']").firstOrNull()
            val postedByName = userLink?.text()?.trim()
            var postedByUrl = userLink?.attr("href")?.trim() ?: ""
            if (postedByUrl.isNotEmpty() && !postedByUrl.startsWith("http")) {
                val cleanBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
                postedByUrl = "$cleanBase${postedByUrl.trimStart('/')}"
            }

            if (preview.isNotBlank() || !contentHtml.isNullOrBlank()) {
                announcements.add(
                    ServerAnnouncementUiItem(
                        id = id,
                        preview = preview.ifBlank { "Aviso del servidor" },
                        contentText = contentText,
                        contentHtml = contentHtml,
                        eventDate = eventDate,
                        displayType = displayType,
                        postedByName = postedByName,
                        postedByUrl = postedByUrl.takeIf { it.isNotEmpty() }
                    )
                )
            }
        }
        return announcements
    }

    suspend fun scrapeNotificationsResult(api: BookWyrmApi, instanceUrl: String): ScrapedNotificationsResult = withContext(Dispatchers.IO) {
        val notifications = mutableListOf<NotificationUiItem>()
        val announcements = mutableListOf<ServerAnnouncementUiItem>()
        try {
            val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
            val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
            val notifUrl = "${baseUrl}notifications"
            
            val html = fetchHtmlWithRedirects(api, notifUrl, baseUrl)
            if (html.isEmpty()) return@withContext ScrapedNotificationsResult(emptyList(), emptyList())
            
            val document = org.jsoup.Jsoup.parse(html)
            announcements.addAll(parseServerAnnouncements(document, baseUrl))

            // La vista previa del estado (respuestas, menciones, likes, difusiones) es otro
            // div.notification metido dentro del de la notificación. Antes se recorrían los dos y
            // el de dentro se intentaba fusionar con el anterior; si su texto (el de la reseña)
            // parecía de otro tipo, salía como una notificación más. Ahora solo cuentan las de
            // primer nivel y la vista previa se añade a su contenido.
            val elements = document.select("div.notification:not(.live-message)")
                .filter { el -> el.parents().none { it.hasClass("notification") } }
            for (rawElement in elements) {
                val previews = rawElement.select("div.notification").filter { it !== rawElement }
                // Sin la vista previa: su texto y sus enlaces no son de la notificación.
                val element = if (previews.isEmpty()) rawElement else rawElement.clone().also { copy ->
                    copy.select("div.notification").filter { it !== copy }.forEach { it.remove() }
                }
                val previewHtml = previews.joinToString("<br>") { preview ->
                    (preview.selectFirst(".column.is-clipped") ?: preview).html()
                }
                val id = element.attr("id").ifEmpty { java.util.UUID.randomUUID().toString() }
                // BookWyrm marca las no leídas con has-background-primary; «unread» se conserva
                // por compatibilidad.
                val isUnread = element.hasClass("unread") || element.hasClass("has-background-primary")
                
                val contentHtml = element.select(".content").firstOrNull()?.html() ?: element.text()
                
                val avatarImg = element.select(".avatar img, img").firstOrNull()
                var avatarUrl = avatarImg?.attr("src") ?: ""
                if (avatarUrl.isNotEmpty() && !avatarUrl.startsWith("http")) {
                    avatarUrl = "$baseUrl${avatarUrl.trimStart('/')}"
                }
                
                val actorName = element.select("strong").firstOrNull { it.text().isNotBlank() }?.text()
                    ?: element.select(".avatar img").firstOrNull()?.attr("alt")?.takeIf { it.isNotBlank() }
                    ?: element.select("a[href*='/user/']").firstOrNull { it.text().isNotBlank() }?.text()
                    ?: element.select("a").firstOrNull { it.text().isNotBlank() }?.text() 
                    ?: "Unknown"
                    
                val timeElement = element.select("time").firstOrNull()
                val date = timeElement?.text() ?: ""

                val followRequestForm = element.select("form[action*='accept-follow-request'], form[action*='delete-follow-request'], form[action*='follow-request']").firstOrNull()
                val hasFollowRequestForm = followRequestForm != null || element.hasClass("follow-request")
                val formUserId = followRequestForm?.select("input[name='user']")?.firstOrNull()?.attr("value")?.takeIf { it.isNotBlank() }

                val fullText = element.text().lowercase()

                // El icono principal dice el tipo sin depender del idioma (plantillas de
                // notifications/items): el texto traducido no siempre lleva las palabras que se
                // buscan abajo («ha impulsado», «te ha mencionado»…).
                val primaryIcon = element.selectFirst("a.icon")
                val iconType = when {
                    primaryIcon == null -> null
                    primaryIcon.select(".icon-boost").isNotEmpty() -> NotificationType.BOOST
                    primaryIcon.select(".icon-heart").isNotEmpty() -> NotificationType.FAVORITE
                    primaryIcon.select(".icon-comments").isNotEmpty() -> NotificationType.REPLY
                    primaryIcon.select(".icon-comment").isNotEmpty() -> NotificationType.MENTION
                    else -> null
                }

                val isFollowRequestText = fullText.contains("requested to follow") ||
                    fullText.contains("solicit") ||
                    fullText.contains("petición de seguimiento") ||
                    fullText.contains("petició de seguiment") ||
                    fullText.contains("demande") ||
                    fullText.contains("anfrage") ||
                    fullText.contains("richiesta") ||
                    fullText.contains("pediu para") ||
                    fullText.contains("wil je volgen") ||
                    fullText.contains("chce cię") ||
                    fullText.contains("chce sledovat") ||
                    fullText.contains("хоче стежити") ||
                    fullText.contains("haluaa seurata") ||
                    fullText.contains("vill följa") ||
                    fullText.contains("vil følge")

                // Las plantillas de seguimiento (follow.html y follow_request.html) son las únicas
                // cuyo icono enlaza a «/user/<yo>/followers». Es la señal fiable: el texto cambia
                // con el idioma (en español es «te ha seguido», que antes no se reconocía y la
                // notificación acababa pegada a la anterior, sin poder abrirse).
                val isFollowNotificationIcon = element.select("a.icon[href]").any {
                    it.attr("href").substringBefore("?").removeSuffix("/").endsWith("/followers")
                }

                val isFollowText = fullText.contains("follow") ||
                    fullText.contains("ha seguido") ||
                    fullText.contains("han seguido") ||
                    fullText.contains("seguir-vos") ||
                    fullText.contains("seguiute") ||
                    fullText.contains("seguíronte") ||
                    fullText.contains("seguironte") ||
                    fullText.contains("gevolgd") ||
                    fullText.contains("fulgte") ||
                    fullText.contains("siguió") ||
                    fullText.contains("sigue") ||
                    fullText.contains("seguirte") ||
                    fullText.contains("seguinte") ||
                    fullText.contains("segui-te") ||
                    fullText.contains("segue") ||
                    fullText.contains("suivre") ||
                    fullText.contains("suit") ||
                    fullText.contains("folgt") ||
                    fullText.contains("seguirti") ||
                    fullText.contains("volgt") ||
                    fullText.contains("obserwować") ||
                    fullText.contains("obserwuje") ||
                    fullText.contains("sledovat") ||
                    fullText.contains("sleduje") ||
                    fullText.contains("стежити") ||
                    fullText.contains("підписався") ||
                    fullText.contains("seurata") ||
                    fullText.contains("seuraa") ||
                    fullText.contains("följa") ||
                    fullText.contains("följer") ||
                    fullText.contains("følge") ||
                    fullText.contains("følger")

                val type = when {
                    hasFollowRequestForm -> NotificationType.FOLLOW_REQUEST
                    // Sin botones ya no hay solicitud que atender (se aceptó o rechazó): se trata
                    // como un seguidor más, para poder abrir su ficha y seguirle.
                    isFollowNotificationIcon -> NotificationType.FOLLOW
                    iconType != null -> iconType
                    isFollowRequestText -> NotificationType.FOLLOW_REQUEST
                    fullText.contains("replied") || fullText.contains("respondió") || fullText.contains("respondeu") || fullText.contains("répondu") || fullText.contains("geantwortet") -> NotificationType.REPLY
                    fullText.contains("mention") || fullText.contains("mencionó") || fullText.contains("mencionou") || fullText.contains("mentionné") || fullText.contains("erwähnt") -> NotificationType.MENTION
                    fullText.contains("favorite") || fullText.contains("favorito") || fullText.contains("gusta") || fullText.contains("aimé") || fullText.contains("gefällt") -> NotificationType.FAVORITE
                    fullText.contains("boost") || fullText.contains("compartió") || fullText.contains("partilhou") || fullText.contains("partagé") || fullText.contains("geteilt") || fullText.contains("reblog") -> NotificationType.BOOST
                    isFollowText -> NotificationType.FOLLOW
                    else -> NotificationType.UNKNOWN
                }

                // 1. Enlace a la publicación (para replies, boosts, menciones, favoritos)
                var permalink = element.select("a.time, .status-link").firstOrNull()?.attr("href")?.let {
                    if (it.startsWith("http")) it else "$baseUrl${it.trimStart('/')}"
                }

                // Extraer todos los usuarios vinculados a esta notificación (soporta notificaciones agrupadas "User 1 and User 2 followed you")
                val relatedUsers = mutableListOf<com.ferlagod.rocinante.data.model.SuggestedUser>()
                val namedFromText = mutableSetOf<String>()
                val userAnchors = element.select("a[href*='/user/'], a[href*='/users/'], a[href*='/@']")
                    .filter { anchor ->
                        val href = anchor.attr("href").removeSuffix("/").lowercase()
                        !anchor.hasClass("icon") &&
                        // Solo perfiles: el enlace a «tu reseña» (/user/yo/review/12) no es un usuario.
                        isProfileHref(href) &&
                        !href.endsWith("/followers") &&
                        !href.endsWith("/following") &&
                        !href.endsWith("/books") &&
                        !href.endsWith("/shelves") &&
                        !href.endsWith("/reading-status") &&
                        !href.contains("/notifications") &&
                        !href.endsWith("/group") &&
                        !href.contains("/groups/")
                    }

                for (anchor in userAnchors) {
                    val href = anchor.attr("href").trim()
                    val fullProfileUrl = if (href.startsWith("http")) href else "$baseUrl${href.trimStart('/')}"
                    // BookWyrm pone primero el enlace del avatar (sin texto) y luego el del nombre:
                    // si ya se tenía al usuario sin nombre de verdad, se toma el del enlace de texto.
                    val existingIndex = relatedUsers.indexOfFirst { it.profileUrl == fullProfileUrl }
                    if (existingIndex >= 0) {
                        val text = anchor.text().trim()
                        if (text.isNotBlank() && anchor.select("img").isEmpty() && !namedFromText.contains(fullProfileUrl)) {
                            relatedUsers[existingIndex] = relatedUsers[existingIndex].copy(name = text)
                            namedFromText.add(fullProfileUrl)
                        }
                        continue
                    }
                    val avatarImg = anchor.selectFirst("img.avatar, img")
                        ?: element.select("a[href='$href'] img").firstOrNull()
                    var userAvatar = avatarImg?.attr("src") ?: ""
                    if (userAvatar.isNotEmpty() && !userAvatar.startsWith("http")) {
                        userAvatar = "$baseUrl${userAvatar.trimStart('/')}"
                    }

                    val slug = fullProfileUrl.removeSuffix(".json").removeSuffix("/").substringAfterLast("/user/").substringAfterLast("/users/").substringAfterLast("/@")

                    val anchorText = anchor.text().trim()
                    if (anchorText.isNotBlank()) namedFromText.add(fullProfileUrl)
                    // El alt del avatar es «avatar for usuario» (traducido); si lleva el usuario
                    // dentro, mejor el usuario que la frase.
                    val altText = avatarImg?.attr("alt")?.trim().orEmpty()
                    val name = anchorText.takeIf { it.isNotBlank() }
                        ?: altText.takeIf { it.isNotBlank() && slug.isNotBlank() && it.contains(slug, ignoreCase = true) && !it.equals(slug, ignoreCase = true) }
                            ?.let { slug.removePrefix("@").substringBefore("@") }
                        ?: altText.takeIf { it.isNotBlank() }
                        ?: ""
                    val permalinkUri = try { java.net.URI(fullProfileUrl) } catch (_: Exception) { null }
                    val myUri = try { java.net.URI(baseUrl) } catch (_: Exception) { null }
                    val isRemote = permalinkUri?.host != null && myUri?.host != null && !permalinkUri.host.equals(myUri.host, ignoreCase = true)

                    val handle = when {
                        slug.contains("@") -> if (slug.startsWith("@")) slug else "@$slug"
                        isRemote && permalinkUri?.host != null -> "@$slug@${permalinkUri.host}"
                        slug.isNotEmpty() && !slug.startsWith("http") -> "@$slug"
                        else -> name.takeIf { it.isNotEmpty() && !it.contains(" ") }?.let { if (it.startsWith("@")) it else "@$it" } ?: ""
                    }

                    relatedUsers.add(
                        com.ferlagod.rocinante.data.model.SuggestedUser(
                            name = name.ifEmpty { slug },
                            handle = handle,
                            avatarUrl = userAvatar,
                            profileUrl = fullProfileUrl,
                            isFollowRequest = type == NotificationType.FOLLOW_REQUEST,
                            formUserId = formUserId
                        )
                    )
                }

                val finalAvatarUrl = relatedUsers.firstOrNull { it.avatarUrl.isNotBlank() }?.avatarUrl
                    ?: avatarUrl.ifEmpty { null }

                val finalActorName = when {
                    relatedUsers.size > 1 -> relatedUsers.joinToString(" & ") { it.name }
                    relatedUsers.size == 1 -> relatedUsers.first().name.ifEmpty { actorName }
                    else -> actorName
                }

                // Para notificaciones de seguimiento, el permalink principal es el perfil del usuario
                if (type == NotificationType.FOLLOW || type == NotificationType.FOLLOW_REQUEST || permalink == null) {
                    permalink = relatedUsers.firstOrNull()?.profileUrl ?: permalink
                }
                
                // Maquetaciones antiguas sin icono podían traer el estado como un bloque suelto tras
                // la cabecera: ese bloque se une a la notificación anterior. Una notificación de
                // verdad (con su icono) de un tipo que no se conoce, como una importación
                // terminada, se muestra por sí misma en vez de pegarse a otra.
                val isEmbeddedPost = primaryIcon == null &&
                    (element.select("article, .status").isNotEmpty() || type == NotificationType.UNKNOWN)
                if (isEmbeddedPost && notifications.isNotEmpty()) {
                    val prev = notifications.removeAt(notifications.lastIndex)
                    val embeddedHtml = element.select(".content").firstOrNull()?.html() ?: element.html()
                    val mergedContent = prev.content + "<br><br>" + embeddedHtml
                    notifications.add(prev.copy(content = mergedContent))
                    continue
                }
                
                notifications.add(
                    NotificationUiItem(
                        id = id.ifEmpty { java.util.UUID.randomUUID().toString() },
                        isUnread = isUnread,
                        type = type,
                        actorName = finalActorName,
                        actorAvatarUrl = finalAvatarUrl,
                        date = date,
                        content = if (previewHtml.isBlank()) contentHtml else "$contentHtml<br><br>$previewHtml",
                        permalink = permalink,
                        formUserId = formUserId,
                        relatedUsers = relatedUsers
                    )
                )
            }
            ScrapedNotificationsResult(notifications, announcements)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            e.printStackTrace()
            ScrapedNotificationsResult(emptyList(), emptyList())
        }
    }

    /**
     * Si [href] apunta a un perfil (/user/nombre, /user/nombre@servidor, /users/nombre, /@nombre)
     * y no a algo suyo (/user/nombre/review/12, /user/nombre/followers…).
     */
    internal fun isProfileHref(href: String): Boolean {
        val path = href.substringBefore("?").substringBefore("#").removeSuffix("/")
        val rest = when {
            path.contains("/user/") -> path.substringAfter("/user/")
            path.contains("/users/") -> path.substringAfter("/users/")
            path.contains("/@") -> path.substringAfter("/@")
            else -> return false
        }
        return rest.isNotBlank() && !rest.contains("/")
    }

    suspend fun scrapeNotifications(api: BookWyrmApi, instanceUrl: String): List<NotificationUiItem> =
        scrapeNotificationsResult(api, instanceUrl).notifications

    /**
     * Resultado de [clearNotifications]. [detail] indica el motivo del fallo (código HTTP o
     * etapa) para poder informar al usuario en lugar de fallar en silencio.
     */
    data class ClearResult(val success: Boolean, val detail: String)

    /**
     * Borra en el servidor las notificaciones ya leídas.
     *
     * @param api el cliente de sesión (el de Hilt, que es también el que devuelve
     *   [NetworkClient.createAuthenticatedApi]): es el que tiene el tarro de cookies que se
     *   consulta para el token CSRF.
     */
    suspend fun clearNotifications(api: BookWyrmApi, instanceUrl: String): ClearResult = withContext(Dispatchers.IO) {
        try {
            val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
            val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
            val notifUrl = "${baseUrl}notifications"
            
            // Esta descarga también marca las notificaciones como leídas: BookWyrm solo borra
            // las leídas (`notification_set.filter(read=True).delete()`) al recibir el POST.
            val html = fetchHtmlWithRedirects(api, notifUrl, baseUrl)
            if (html.isEmpty()) {
                android.util.Log.w(TAG_CLEAR, "GET $notifUrl devolvió HTML vacío")
                return@withContext ClearResult(false, "HTML")
            }

            // Se envía el valor de la cookie csrftoken, no el token enmascarado del HTML:
            // Django valida el campo del formulario contra la cookie que viaja en la petición,
            // y solo el CookieJar de [NetworkClient] refleja las rotaciones de csrftoken.
            // El token del HTML queda como respaldo. Mismo criterio que la actualización de
            // progreso (BookDetailsDialog). El POST debe hacerlo el mismo cliente cuyo tarro se
            // consulta aquí; ahora hay uno solo para toda la app.
            val csrfToken = NetworkClient.currentCsrfToken()
                ?: org.jsoup.Jsoup.parse(html).select("input[name=csrfmiddlewaretoken]").attr("value")

            if (csrfToken.isEmpty()) {
                android.util.Log.w(TAG_CLEAR, "no se encontró ningún token CSRF")
                return@withContext ClearResult(false, "CSRF")
            }

            val response = api.postClearNotifications(csrfToken)
            // La vista de BookWyrm borra y termina con `redirect("/notifications")`, así que la
            // respuesta normal es un 302. El cliente de sesión no sigue redirecciones
            // (followRedirects(false)), por lo que un 3xx cuenta como éxito igual que un 2xx.
            val success = BookWyrmUtils.isWriteSuccess(response)
            if (!success) {
                android.util.Log.w(
                    TAG_CLEAR,
                    "POST notifications → HTTP ${response.code()} " +
                        "cuerpo=${response.errorBody()?.string()?.take(200)?.replace("\n", " ")}"
                )
            }
            ClearResult(success, "HTTP ${response.code()}")
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            android.util.Log.e(TAG_CLEAR, "clearNotifications falló", e)
            ClearResult(false, e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Extrae el perfil completo de un usuario raspando el HTML de /user/<username>.
     * Utilizado como fallback en instancias con Secure Mode / Authorized Fetch (como comelibros.club)
     * donde los endpoints ActivityPub .json requieren firma HTTP RSA.
     */
    suspend fun scrapeUserProfile(api: BookWyrmApi, username: String, instanceUrl: String): BookWyrmProfile? = withContext(Dispatchers.IO) {
        val cleanUser = username.removePrefix("@").substringBefore("@").trim()
        val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl.trimEnd('/') else "https://${instanceUrl.trimEnd('/')}"
        val profileUrl = "$cleanBase/user/$cleanUser"
        
        try {
            val html = fetchHtmlWithRedirects(api, profileUrl, "$cleanBase/")
            if (html.isEmpty()) return@withContext null
            scrapeUserProfileFromHtml(html, cleanUser, "$cleanBase/")
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    fun scrapeUserProfileFromHtml(html: String, username: String, baseUrl: String): BookWyrmProfile {
        val doc = org.jsoup.Jsoup.parse(html)
        val cleanBase = baseUrl.trimEnd('/')
        
        // 1. Nombre visible
        val nameEl = doc.selectFirst("div.media.block .media-content p:first-child, .profile-card h1, h1.title, .title")
        val extractedName = nameEl?.text()?.trim()?.takeIf { it.isNotBlank() && it != "User Profile" && it != "Perfil de usuario" }
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.substringBefore(" (")?.substringBefore(" - ")?.trim()
            ?: username

        // 2. Avatar
        val avatarEl = doc.selectFirst("img.avatar, .avatar img, .profile-card img, img[alt*='avatar']")
        val avatarRaw = avatarEl?.attr("src")?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=og:image]")?.attr("content")?.takeIf { it.isNotBlank() }
        val avatarUrl = if (avatarRaw != null && !avatarRaw.startsWith("http")) {
            "$cleanBase/${avatarRaw.trimStart('/')}"
        } else avatarRaw

        // 3. Bio / Resumen
        val bioEl = doc.selectFirst(".preserve-whitespace, .user-summary, .bio, .summary, .user-bio, [data-user-bio], div.box.has-background-tertiary")
        val summary = bioEl?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()?.takeIf { it.isNotBlank() && !it.equals("None", ignoreCase = true) }

        // 4. Contadores de seguidores y seguidos
        var followersCount: Int? = null
        var followingCount: Int? = null
        doc.select("a[href*=/followers], a[href*=/following]").forEach { a ->
            val href = a.attr("href")
            val text = a.text()
            val count = "\\b(\\d+)\\b".toRegex().find(text)?.groupValues?.get(1)?.toIntOrNull()
            if (href.contains("/followers")) {
                if (followersCount == null || (count != null && count > 0)) followersCount = count ?: 0
            }
            if (href.contains("/following")) {
                if (followingCount == null || (count != null && count > 0)) followingCount = count ?: 0
            }
        }

        // 5. Reto de lectura anual
        val progressEl = doc.selectFirst("progress")
        val readingGoal = if (progressEl != null) {
            val v = progressEl.attr("value").toIntOrNull()
            val m = progressEl.attr("max").toIntOrNull()
            if (v != null && m != null) {
                com.ferlagod.rocinante.data.model.ReadingGoal(max = m, value = v)
            } else null
        } else null

        val actorId = "$cleanBase/user/$username"

        return BookWyrmProfile(
            id = actorId,
            type = "Person",
            name = extractedName,
            summary = summary,
            outbox = "$actorId/outbox",
            inbox = "$actorId/inbox",
            icon = avatarUrl?.let { com.ferlagod.rocinante.data.model.ProfileIcon(it) },
            preferredUsername = username,
            followers = "$actorId/followers",
            following = "$actorId/following",
            followersCountLocal = followersCount,
            followingCountLocal = followingCount,
            readingGoal = readingGoal
        )
    }

    /**
     * Raspa los libros de una estantería desde su página HTML.
     * Sirve de fallback cuando /books/<slug>.json devuelve 403 (Secure Mode de ActivityPub).
     * Devuelve null si la petición falló completamente, o una lista (posiblemente vacía si la estantería no tiene libros) si tuvo éxito.
     */
    suspend fun scrapeShelfPage(api: BookWyrmApi, shelfHtmlUrl: String, baseUrl: String): List<com.ferlagod.rocinante.data.model.ShelfBookItem>? = withContext(Dispatchers.IO) {
        try {
            val html = fetchHtmlWithRedirects(api, shelfHtmlUrl, baseUrl)
            if (html.isEmpty()) return@withContext null
            scrapeShelfPageFromHtml(html, baseUrl)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    fun scrapeShelfPageFromHtml(html: String, baseUrl: String): List<com.ferlagod.rocinante.data.model.ShelfBookItem> {
        val doc = org.jsoup.Jsoup.parse(html)
        val cleanBase = baseUrl.trimEnd('/')
        val items = mutableListOf<com.ferlagod.rocinante.data.model.ShelfBookItem>()

        val rows = doc.select("tr.book-preview, .book-preview, .book-row, li:has(a[href*=/book/]), tr:has(a[href*=/book/])")
        for (row in rows) {
            val bookLink = row.selectFirst("a[href*=/book/]") ?: continue
            val href = bookLink.attr("href")
            val rawId = href.substringAfter("/book/").substringBefore("/")
            if (rawId.isBlank()) continue
            val bookId = "$cleanBase/book/$rawId"

            // Título
            val titleEl = row.selectFirst("td[data-title=Title] a, td[data-title=Títol] a, td[data-title=Título] a, td[data-title*='itle'] a, td[data-title*='ítol'] a, td[data-title*='ítulo'] a, h3 a, .title a, a[href*=/book/] em, a[href*=/book/] strong")
                ?: row.select("a[href*=/book/]").firstOrNull { it.text().isNotBlank() }
            var title = titleEl?.text()?.trim().orEmpty()
            if (title.isBlank()) {
                val em = row.selectFirst("em")
                title = em?.text()?.trim() ?: href.substringAfterLast("/s/").replace("-", " ").replaceFirstChar { it.uppercase() }
            }

            // Portada
            val img = row.selectFirst("img.book-cover, img.cover, picture img, img")
            val coverRaw = img?.attr("src")
            val coverUrl = if (coverRaw != null && !coverRaw.startsWith("http")) {
                "$cleanBase/${coverRaw.trimStart('/')}"
            } else coverRaw

            // Autor
            val authorEl = row.selectFirst("a[href*=/author/]")
            val authorUrl = authorEl?.attr("href")?.let {
                if (it.startsWith("http")) it else "$cleanBase/${it.trimStart('/')}"
            }

            // Páginas, de los microdatos schema.org y no del texto: la palabra «páginas» va en
            // el idioma de la instancia, y solo se buscaba en cinco. La tabla de la estantería
            // de BookWyrm no las trae; las pone luego el enriquecimiento con la ficha del libro.
            val pages = row.selectFirst("[itemprop=numberOfPages]")
                ?.let { it.attr("content").ifBlank { it.text() } }
                ?.filter { it.isDigit() }
                ?.toIntOrNull()

            items.add(
                com.ferlagod.rocinante.data.model.ShelfBookItem(
                    id = bookId,
                    title = title,
                    sortTitle = title,
                    cover = coverUrl?.let { com.ferlagod.rocinante.data.model.ShelfBookCover(it) },
                    pages = pages,
                    authors = if (authorUrl != null) listOf(authorUrl) else null
                )
            )
        }
        return items.distinctBy { it.id }
    }

    /**
     * Una fila de la estantería propia con sus fechas tal y como las pinta la página.
     *
     * @property shelved la fecha de archivado ya en ISO, o null si no se entendió.
     * @property hasFinish si la columna de fin trae algo: el texto no hace falta, solo saber
     *   que BookWyrm tiene una fecha de fin para ese libro.
     */
    data class ShelvedRow(
        val bookUrl: String,
        val title: String,
        val shelved: String?,
        val hasFinish: Boolean
    )

    /**
     * Lo que interesa de una página de la estantería para sacar las fechas de archivado.
     *
     * @property hasDateColumns false si la página no trae las columnas de fechas, que BookWyrm
     *   solo enseña a quien mira su propia estantería con la sesión iniciada.
     * @property previousPage número de la página anterior, o null si es la primera.
     */
    data class ShelvedDatesPage(
        val rows: List<ShelvedRow>,
        val hasDateColumns: Boolean,
        val previousPage: Int?
    )

    /**
     * Trocea una página HTML de la estantería propia. Las tres columnas de fechas (archivado,
     * inicio y fin, por ese orden) son las únicas celdas con la clase `nowrap-date-whitespace`;
     * su `data-title` está traducido, así que se distinguen por la posición.
     */
    fun parseShelvedDatesPage(
        html: String,
        baseUrl: String,
        today: java.time.LocalDate
    ): ShelvedDatesPage {
        val doc = org.jsoup.Jsoup.parse(html)
        val cleanBase = baseUrl.trimEnd('/')
        val language = doc.selectFirst("html")?.attr("lang")?.trim()?.ifEmpty { null }
        var hasDateColumns = false
        val rows = doc.select("tr.book-preview").mapNotNull { row ->
            val link = row.select("a[href*=/book/]").firstOrNull { it.text().isNotBlank() }
                ?: row.selectFirst("a[href*=/book/]")
                ?: return@mapNotNull null
            val rawId = link.attr("href").substringAfter("/book/").substringBefore("/").substringBefore("?")
            if (rawId.isBlank()) return@mapNotNull null
            val cells = row.select("td.nowrap-date-whitespace")
            if (cells.size < 3) return@mapNotNull null
            hasDateColumns = true
            val shelved = com.ferlagod.rocinante.utils.ShelvedDateParser
                .parse(cells[0].text(), language, today)
                ?.toString()
            ShelvedRow(
                bookUrl = "$cleanBase/book/$rawId",
                title = link.text().trim(),
                shelved = shelved,
                hasFinish = cells[2].text().isNotBlank()
            )
        }
        val previousPage = doc.selectFirst("a.pagination-previous[href]")
            ?.attr("href")
            ?.let { Regex("""[?&]page=(\d+)""").find(it)?.groupValues?.get(1)?.toIntOrNull() }
        return ShelvedDatesPage(rows, hasDateColumns, previousPage)
    }

    /**
     * Las fechas de archivado de los libros de una estantería propia que no tienen fecha de fin.
     *
     * Se pide la estantería ordenada por fecha de fin, de la más reciente a la más antigua: los
     * libros sin ella quedan todos al final. Se empieza por una página fuera de rango, que el
     * paginador de Django contesta con la última, y se va hacia atrás hasta llegar a una página
     * en la que ya hay libros con fecha de fin. Así se piden solo las páginas que hacen falta,
     * y no la estantería entera, que puede tener cientos de libros.
     *
     * @return las fechas encontradas, o null si la página no se pudo leer o no trae las fechas
     *   (sesión caducada, o una versión de BookWyrm que no las pinte).
     */
    suspend fun scrapeShelvedDates(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String,
        identifier: String = "read",
        today: java.time.LocalDate = java.time.LocalDate.now(),
        maxPages: Int = 100
    ): com.ferlagod.rocinante.utils.ShelvedDates? = withContext(Dispatchers.IO) {
        try {
            val base = (if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl")
                .trimEnd('/')
            val user = username.removePrefix("@").substringBefore("@").trim()
            val byUrl = mutableMapOf<String, String>()
            val byTitle = mutableMapOf<String, String>()
            var page: Int? = LAST_PAGE
            var fetched = 0
            while (page != null && fetched < maxPages) {
                val html = fetchHtmlWithRedirects(
                    api,
                    "$base/user/$user/books/$identifier?sort=-finish_date&page=$page",
                    "$base/"
                )
                if (html.isEmpty()) return@withContext if (fetched == 0) null else
                    com.ferlagod.rocinante.utils.ShelvedDates(byUrl, byTitle)
                fetched++
                val parsed = parseShelvedDatesPage(html, base, today)
                if (fetched == 1 && !parsed.hasDateColumns) return@withContext null
                parsed.rows.filter { !it.hasFinish }.forEach { row ->
                    val date = row.shelved ?: return@forEach
                    byUrl[com.ferlagod.rocinante.utils.ShelvedDates.normalizeUrl(row.bookUrl)] = date
                    if (row.title.isNotEmpty()) {
                        byTitle[com.ferlagod.rocinante.utils.ShelvedDates.titleKey(row.title)] = date
                    }
                }
                // Con una fecha de fin en la página, lo de antes ya la tiene toda.
                if (parsed.rows.isEmpty() || parsed.rows.any { it.hasFinish }) break
                page = parsed.previousPage?.takeIf { it < (page ?: 0) }
            }
            com.ferlagod.rocinante.utils.ShelvedDates(byUrl, byTitle)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }

    /** Una página que no existe: el paginador de BookWyrm devuelve entonces la última. */
    private const val LAST_PAGE = 99999

    /**
     * Raspa la ficha básica de un libro desde su página HTML como fallback cuando el endpoint
     * ActivityPub .json devuelve 403 Forbidden ("Invalid signature") o falla.
     */
    suspend fun scrapeBookDetails(
        api: BookWyrmApi,
        bookUrl: String
    ): BookWyrmBookDetails? = withContext(Dispatchers.IO) {
        try {
            val localUrl = resolveLocalBookUrl(api, bookUrl) ?: bookUrl
            val baseUrl = java.net.URL(localUrl).let { "${it.protocol}://${it.host}/" }
            val html = fetchBookPage(api, localUrl, baseUrl)
            if (html.isEmpty()) return@withContext null
            scrapeBookDetailsFromHtml(html, localUrl, baseUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun scrapeBookDetailsFromHtml(html: String, bookUrl: String, baseUrl: String): BookWyrmBookDetails {
        val doc = org.jsoup.Jsoup.parse(html)
        val title = doc.selectFirst("h1")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: doc.title().substringBefore(" | ").substringBefore(" - ").trim()
        val subtitle = doc.selectFirst(".subtitle")?.text()?.trim()
            ?: doc.selectFirst("[itemprop=alternativeHeadline]")?.text()?.trim()
        val description = doc.selectFirst(".book-description")?.text()?.trim()
            ?: doc.selectFirst("[itemprop=description]")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
        val publishedDate = doc.selectFirst("[itemprop=datePublished]")?.text()?.trim()
            ?: doc.selectFirst("meta[name=DC.Date]")?.attr("content")?.trim()
        val pages = doc.selectFirst("[itemprop=numberOfPages]")?.text()?.filter { it.isDigit() }?.toIntOrNull()
        val coverSrc = doc.selectFirst("img.cover")?.attr("src")
            ?: doc.selectFirst("[itemprop=image]")?.attr("src")
            ?: doc.selectFirst("meta[property=og:image]")?.attr("content")
        val cover = coverSrc?.takeIf { it.isNotBlank() }?.let {
            val cleanBase = baseUrl.trimEnd('/')
            val fullUrl = if (it.startsWith("http")) it else if (it.startsWith("/")) "$cleanBase$it" else "$cleanBase/$it"
            ShelfBookCover(url = fullUrl)
        }
        val authors = doc.select("a.author").mapNotNull { a ->
            val href = a.attr("href").trim()
            if (href.isNotEmpty()) {
                val cleanBase = baseUrl.trimEnd('/')
                if (href.startsWith("http")) href else if (href.startsWith("/")) "$cleanBase$href" else "$cleanBase/$href"
            } else null
        }.distinct().takeIf { it.isNotEmpty() }

        return BookWyrmBookDetails(
            title = title,
            subtitle = subtitle,
            description = description,
            publishedDate = publishedDate,
            pages = pages,
            cover = cover,
            authors = authors
        )
    }
}

/**
 * Función de extensión que empaqueta una petición multipart para editar el perfil (Avatar, biografía).
 */
suspend fun com.ferlagod.rocinante.data.api.BookWyrmApi.editProfile(
    name: String,
    summary: String,
    csrfToken: String
): retrofit2.Response<okhttp3.ResponseBody> {
    val getResponse = this.getProfilePreferences()
    if (!getResponse.isSuccessful) {
        return getResponse
    }

    val html = getResponse.body()?.string() ?: return getResponse
    val fields = BookWyrmScraper.buildProfileFormFields(html, name, summary)
        ?: return retrofit2.Response.error(400, "Form not found".toByteArray().toResponseBody(null))

    val formBuilder = okhttp3.MultipartBody.Builder().setType(okhttp3.MultipartBody.FORM)
    formBuilder.addFormDataPart("csrfmiddlewaretoken", csrfToken)
    fields.forEach { (fieldName, value) -> formBuilder.addFormDataPart(fieldName, value) }

    return this.submitProfilePreferences(formBuilder.build())
}

/**
 * Los campos del formulario de preferencias del perfil, listos para reenviarlos, con el nombre
 * y la biografía cambiados y todo lo demás tal y como lo tiene la instancia.
 *
 * El formulario es un ModelForm de Django: lo que no viaja se guarda vacío, y dos de sus listas
 * (la zona horaria y la privacidad por defecto) no admiten quedarse en blanco, así que con una
 * sola que falte la instancia rechaza el formulario entero. Por eso de cada lista se manda la
 * opción que trae marcada, y no un `value` que un `<select>` no tiene.
 *
 * @return Pares nombre/valor sin el token CSRF, que pone quien envía; null si la página no trae
 *   el formulario (sesión caducada, o una versión de BookWyrm que lo llame de otro modo).
 */
internal fun BookWyrmScraper.buildProfileFormFields(
    html: String,
    name: String,
    summary: String
): List<Pair<String, String>>? {
    val document = org.jsoup.Jsoup.parse(html)
    // Se busca por su nombre: el primer formulario POST de la página puede ser otro, como el
    // de cerrar sesión del menú de usuario. El de reserva es para plantillas antiguas sin nombre.
    val form = document.selectFirst("form[name=edit-profile]")
        ?: document.select("form[method=post]").firstOrNull { it.selectFirst("[name=summary]") != null }
        ?: return null

    val fields = mutableListOf<Pair<String, String>>()
    for (input in form.select("input[name], textarea[name], select[name]")) {
        val fieldName = input.attr("name").trim()
        if (fieldName.isEmpty() || fieldName == "csrfmiddlewaretoken") continue

        // El nombre y la biografía son lo único que se cambia desde la app.
        if (fieldName == "name") {
            fields += fieldName to name
            continue
        }
        if (fieldName == "summary" || fieldName == "bio" || fieldName == "description") {
            fields += fieldName to summary
            continue
        }

        when (input.tagName()) {
            "select" -> {
                // La opción marcada, o la primera si no hay ninguna, que es la que daría por
                // buena el navegador. Una lista sin opciones no se envía.
                val chosen = input.selectFirst("option[selected]") ?: input.selectFirst("option")
                if (chosen != null) {
                    fields += fieldName to (if (chosen.hasAttr("value")) chosen.attr("value") else chosen.text())
                }
            }
            // wholeText y no text: text() junta los saltos de línea en espacios.
            "textarea" -> fields += fieldName to input.wholeText()
            else -> {
                val type = input.attr("type").lowercase()
                // La foto no se puede reenviar (sin ella la instancia deja la que había), y los
                // botones no son datos.
                if (type in setOf("file", "submit", "button", "image", "reset")) continue
                if (type == "checkbox" || type == "radio") {
                    // Una casilla sin marcar no se envía, igual que en el navegador.
                    if (input.hasAttr("checked")) fields += fieldName to input.attr("value").ifEmpty { "on" }
                } else {
                    fields += fieldName to input.attr("value")
                }
            }
        }
    }
    return fields
}
