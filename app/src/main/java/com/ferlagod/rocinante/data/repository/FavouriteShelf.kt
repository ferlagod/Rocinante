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
package com.ferlagod.rocinante.data.repository

import com.ferlagod.rocinante.data.api.BookWyrmApi
import com.ferlagod.rocinante.data.api.BookWyrmScraper

/**
 * Poner y quitar libros de las estanterías del usuario, y encontrar la que hace de favoritos.
 *
 * BookWyrm distingue cuatro estanterías suyas —«por leer», «leyendo», «leídos», «dejado a
 * medias»— de las que se crea el usuario. Las primeras son estados de lectura y se excluyen
 * entre sí; las demás son sitios donde guardar, y un libro puede estar en varias a la vez.
 *
 * Favoritos no es un concepto de BookWyrm: es una de esas estanterías propias, con un hjerte
 * delante en la aplicación. En la web se comporta como cualquier otra, que es justo lo que se
 * quiere.
 */
object FavouriteShelf {

    /** Cómo llega el libro a una estantería. */
    enum class Mode {
        /** Se añade y se queda además donde estuviera. */
        COPY,

        /** Se añade y se va de donde venía. Nunca desde «leídos». */
        MOVE
    }

    /**
     * Busca la estantería de favoritos entre las del usuario.
     *
     * @param stored Identificador que ya se conocía, o null. Se comprueba que siga existiendo:
     *   el usuario puede haberla borrado desde la web.
     * @param name Cómo se llama en el idioma de la aplicación.
     * @return Su identificador, o null si no se encuentra ninguna que encaje.
     */
    suspend fun find(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String,
        stored: String?,
        name: String
    ): String? {
        val shelves = BookWyrmScraper.getUserShelves(api, instanceUrl, username)
        if (shelves.isEmpty()) return null
        stored?.takeIf { s -> shelves.any { it.identifier == s } }?.let { return it }
        val match = shelves.firstOrNull { !it.isSystem && it.name.equals(name, ignoreCase = true) }
        return match?.identifier
    }

    /**
     * Crea la estantería y devuelve su identificador.
     *
     * El identificador lo dice la propia respuesta: BookWyrm redirige a la estantería recién
     * hecha, así que sale de la cabecera `Location`. Antes se volvía a pedir la lista y se
     * buscaba por nombre, y eso creaba una estantería nueva en cada intento cuando la búsqueda
     * fallaba.
     *
     * @param privacy "public", "unlisted", "followers" o "direct".
     */
    suspend fun create(
        api: BookWyrmApi,
        bookUrl: String,
        instanceUrl: String,
        username: String,
        name: String,
        description: String = "",
        privacy: String = "direct"
    ): String? {
        // Nunca crear a ciegas: si ya hay una que encaje, esa. Sin esta comprobación, un
        // opslag fallido deja una estantería nueva por cada toque, y ya ha pasado dos veces.
        find(api, instanceUrl, username, stored = null, name = name)?.let { return it }

        val context = BookWyrmScraper.getReadDatesContext(api, bookUrl) ?: return null
        val response = api.createShelf(
            name = name,
            description = description,
            privacy = privacy,
            user = context.userId,
            csrfToken = context.csrfToken
        )
        // Solo la redirección a la estantería nueva quiere decir que se creó: si algo no le
        // vale, BookWyrm redirige a la lista de estanterías.
        if (!com.ferlagod.rocinante.utils.BookWyrmUtils.isOkRedirect(response)) return null
        return BookWyrmScraper.shelfIdentifierFromLocation(response.headers()["Location"])
    }

    /**
     * ¿Está el libro en esta estantería?
     *
     * Lo dice la estantería, no la página del libro: esa solo menciona la de lectura.
     */
    suspend fun contains(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String,
        identifier: String,
        bookUrl: String
    ): Boolean {
        val wanted = BookWyrmScraper.canonicalBookUrl(bookUrl)
        var found = false
        walkShelfPages(fetchPage = { page -> shelfPageIds(api, instanceUrl, username, identifier, page) }) { ids ->
            found = wanted in ids
            !found
        }
        return found
    }

    /** Tope de páginas que se recorren de una estantería, por si alguna vez se enredan. */
    private const val MAX_SHELF_PAGES = 1000

    /**
     * Una página de la estantería ya reducida a direcciones.
     *
     * @property ids Las direcciones (ya normalizadas) de los libros de la página.
     * @property hasNext Lo que dice la instancia de si hay otra página; null si no lo dice.
     */
    internal data class IdsPage(val ids: List<String>, val hasNext: Boolean?)

    /**
     * Recorre las páginas de una estantería hasta que se acaban.
     *
     * Que se acaben lo dice la instancia con el enlace a la página siguiente. Solo si no lo da
     * (página raspada de la web) se deduce de que una página no traiga ningún libro nuevo: el
     * paginador de Django que usa BookWyrm responde a una página que no existe con la última.
     * Fiarse de eso con el `.json` cortaba la estantería a mitad cuando la instancia repetía
     * libros entre páginas, que pasa si varios comparten fecha.
     *
     * @param fetchPage La página pedida, o null si no se pudo leer.
     * @param onPage Recibe cada página con libros nuevos; si devuelve false, se deja de pedir.
     * @return Todas las direcciones vistas.
     * @throws java.io.IOException si una página no se pudo leer: una lista a medias no debe
     *   pasar por la estantería entera, ni guardarse como tal.
     */
    internal suspend fun walkShelfPages(
        fetchPage: suspend (Int) -> IdsPage?,
        onPage: (List<String>) -> Boolean = { true }
    ): Set<String> {
        val seen = mutableSetOf<String>()
        for (page in 1..MAX_SHELF_PAGES) {
            val result = fetchPage(page)
                ?: throw java.io.IOException("No se pudo leer la página $page de la estantería")
            val fresh = result.ids.filter { it !in seen }
            seen += fresh
            if (fresh.isNotEmpty() && !onPage(fresh)) break
            val more = when {
                result.ids.isEmpty() -> false
                result.hasNext != null -> result.hasNext
                else -> fresh.isNotEmpty()
            }
            if (!more) break
        }
        return seen
    }

    /**
     * Las direcciones normalizadas de los libros de una página de la estantería: del `.json`, o
     * de la página web si la instancia no lo da (modo seguro de ActivityPub). Cada página se
     * reintenta; null si ni así se pudo leer.
     */
    private suspend fun shelfPageIds(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String,
        identifier: String,
        page: Int
    ): IdsPage? {
        val base = (if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl")
            .trimEnd('/')
        val user = username.removePrefix("@").substringBefore("@").trim()
        val result = ShelfPaging.fetch(api, "$base/", user, identifier, page) ?: return null
        return IdsPage(
            ids = result.items.mapNotNull { it.id }.map { BookWyrmScraper.canonicalBookUrl(it) },
            hasNext = result.hasNext
        )
    }

    /**
     * Las direcciones de todos los libros de una estantería.
     *
     * Para poder marcar con un corazón los que salen en una lista sin abrir cada uno.
     */
    suspend fun bookIds(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String,
        identifier: String
    ): Set<String> =
        walkShelfPages(fetchPage = { page -> shelfPageIds(api, instanceUrl, username, identifier, page) })

    /**
     * Cuántos libros hay en la estantería, o null si no se pudo saber.
     *
     * Lo dice la propia estantería en su cabecera, así que no hay que recorrer sus páginas.
     */
    suspend fun count(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String,
        identifier: String
    ): Int? {
        val base = (if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl")
            .trimEnd('/')
        val user = username.removePrefix("@").substringBefore("@").trim()
        return runCatching {
            api.getShelfData("$base/user/$user/books/$identifier.json").totalItems
        }.getOrElse {
            BookWyrmScraper.scrapeShelfPage(api, "$base/user/$user/books/$identifier", "$base/")?.size
        }
    }

    /**
     * Pone el libro en la estantería.
     *
     * @param from De dónde viene. Solo con [Mode.MOVE] se manda, y es lo único que separa
     *   copiar de mover: el mismo formulario con un campo más.
     */
    suspend fun put(
        api: BookWyrmApi,
        editionId: String,
        identifier: String,
        mode: Mode = Mode.COPY,
        from: String? = null
    ): Boolean {
        val response = api.shelveBook(
            bookId = editionId,
            shelfType = identifier,
            changeShelfFrom = from.takeIf { mode == Mode.MOVE && !it.isNullOrBlank() }
        )
        BookWyrmScraper.invalidateBookPage()
        return com.ferlagod.rocinante.utils.BookWyrmUtils.isWriteSuccess(response)
    }

    /**
     * Saca el libro de la estantería. Necesita su número, que se lee de la página de la
     * estantería: no se puede deducir del identificador.
     */
    suspend fun remove(
        api: BookWyrmApi,
        instanceUrl: String,
        username: String,
        editionId: String,
        identifier: String,
        csrfToken: String
    ): Boolean {
        val number = BookWyrmScraper.getShelfNumber(api, instanceUrl, username, identifier)
            ?: return false
        val response = api.unshelveBook(editionId, number, csrfToken)
        BookWyrmScraper.invalidateBookPage()
        return com.ferlagod.rocinante.utils.BookWyrmUtils.isWriteSuccess(response)
    }
}
