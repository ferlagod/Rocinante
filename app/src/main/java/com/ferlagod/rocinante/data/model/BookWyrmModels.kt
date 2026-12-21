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
package com.ferlagod.rocinante.data.model

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import java.lang.reflect.Type

/**
 * Representa el perfil público y la información básica de un actor/usuario
 * en BookWyrm, incluyendo contadores de seguidores extraídos.
 */
data class BookWyrmProfile(
    val id: String?,
    val type: String?,
    val name: String?,
    val summary: String?,
    val outbox: String?,
    val inbox: String?,
    val icon: ProfileIcon?,
    // preferredUsername es el handle local (sin @instance) según la spec ActivityPub
    val preferredUsername: String?,
    // Se cambia de Int a String para capturar las URLs federadas de las colecciones
    val followers: String?,
    val following: String?,
    val manuallyApprovesFollowers: Boolean? = null,
    // Campos locales para la interfaz gráfica (no vienen del JSON de perfil)
    var followersCountLocal: Int? = null,
    var followingCountLocal: Int? = null,
    var readingGoal: ReadingGoal? = null
)

/**
 * Modelo para representar el icono de perfil de un usuario.
 */
data class ProfileIcon(
    val url: String?
)

/**
 * Deserializador flexible para campos de icono en ActivityPub.
 * Soporta representaciones de objeto `{"url": "..."}`, string plano `"https://..."` o arrays.
 */
class ProfileIconDeserializer : JsonDeserializer<ProfileIcon> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): ProfileIcon? {
        if (json == null || json.isJsonNull) return null
        return when {
            json.isJsonObject -> {
                val obj = json.asJsonObject
                val url = obj.get("url")?.asString 
                    ?: obj.get("href")?.asString
                ProfileIcon(url = url)
            }
            json.isJsonPrimitive -> {
                ProfileIcon(url = json.asString)
            }
            json.isJsonArray -> {
                val first = json.asJsonArray.firstOrNull()
                when {
                    first == null -> null
                    first.isJsonObject -> {
                        val url = first.asJsonObject.get("url")?.asString
                            ?: first.asJsonObject.get("href")?.asString
                        ProfileIcon(url = url)
                    }
                    first.isJsonPrimitive -> ProfileIcon(url = first.asString)
                    else -> null
                }
            }
            else -> null
        }
    }
}

/**
 * Representa el progreso del reto de lectura anual extraído del HTML de BookWyrm.
 */
data class ReadingGoal(
    val max: Int,
    val value: Int
)

data class ActivityPubCollection(
    @SerializedName("totalItems") val totalItems: Int?
)

/**
 * Representa una página del 'Outbox' (Bandeja de salida) de ActivityPub, contiene actividades.
 */
data class OutboxPage(
    @SerializedName("orderedItems") val orderedItems: List<ActivityPubActivity>?
)

/**
 * Representa una actividad individual en el estándar ActivityPub (Nota, Reseña, Artículo, etc.).
 */
data class ActivityPubActivity(
    val id: String?,
    val type: String?,
    val published: String?,
    val actor: String?,
    val content: String? = null,
    val name: String? = null,
    @SerializedName("inReplyToBook") val inReplyToBook: String? = null,
    @SerializedName("object") val rawObjectData: com.google.gson.JsonElement? = null,
    val actorAvatarUrl: String? = null
) {
    val objectData: ActivityPubObject?
        get() = if (rawObjectData != null && rawObjectData.isJsonObject) {
            com.google.gson.GsonBuilder().setLenient().create().fromJson(rawObjectData, ActivityPubObject::class.java)
        } else null
}

/**
 * Objeto genérico de ActivityPub (puede ser una nota, reseña, etc.).
 */
data class ActivityPubObject(
    val id: String?,
    val type: String?,
    val content: String?,
    val name: String?,
    // Calificación por estrellas (Review), de 0,5 en 0,5: BookWyrm admite medias estrellas,
    // así que es decimal. Con un Int, Gson no podía leer un «4.5» y fallaba la actividad entera.
    val rating: Double?,
    // URL del libro al que hace referencia la actividad (Review, Comment, Quotation)
    @SerializedName("inReplyToBook") val inReplyToBook: String? = null,
    // Adjuntos: BookWyrm puede incluir aquí la portada del libro
    val attachment: List<ActivityPubAttachment>? = null,
    // Portada directa si el objeto es un Libro (Edition, Work, etc)
    val cover: ActivityPubAttachment? = null,
    // Aviso de contenido (spoiler): ActivityPub lo lleva en «summary» con «sensitive» a true.
    val summary: String? = null,
    val sensitive: Boolean? = null
)

/**
 * Adjunto multimedia dentro de una actividad de ActivityPub.
 */
data class ActivityPubAttachment(
    val url: String? = null,
    val mediaType: String? = null,
    val name: String? = null
)

// Colección de usuarios seguidos (ActivityPub OrderedCollection)
/**
 * Representa una página de usuarios seguidos o seguidores.
 */
data class FollowingPage(
    @SerializedName("orderedItems") val orderedItems: List<String>?
)

// Serializable para poder conservar los resultados de búsqueda con rememberSaveable
// y que sobrevivan a cambios de configuración (p. ej. rotar la pantalla).
data class BookSearchResult(
    val key: String?,
    val title: String?,
    val author: String?,
    val year: Int?,
    val cover: String?,
    val isRemote: Boolean = false,
    val remoteId: String? = null,
    // De qué catálogo viene un resultado remoto («Open Library», «Inventaire»...).
    val source: String? = null
) : java.io.Serializable

/**
 * Representa los detalles ampliados y estructurados de un libro
 * devueltos por la API de BookWyrm.
 */
data class BookWyrmBookDetails(
    val title: String?,
    // Subtítulo del ejemplar; viene en el Edition del .json, no siempre está relleno.
    val subtitle: String? = null,
    val description: String?,
    val publishedDate: String?,
    val pages: Int?,
    // Nuevo campo para capturar la URL de la portada en la ficha
    val cover: ShelfBookCover?,
    // Resto del Edition que ya venía en el .json y se descartaba. Nada de esto cuesta
    // una petición extra: son campos de la misma respuesta que ya se pide para la ficha.
    val firstPublishedDate: String? = null,
    val series: String? = null,
    val seriesNumber: String? = null,
    val subjects: List<String>? = null,
    val publishers: List<String>? = null,
    val physicalFormat: String? = null,
    val physicalFormatDetail: String? = null,
    val isbn13: String? = null,
    val isbn10: String? = null,
    val oclcNumber: String? = null,
    val openlibraryKey: String? = null,
    // Las direcciones de sus autores, que es lo único que trae el .json: los nombres y todo
    // lo demás están en la ficha de cada uno.
    val authors: List<String>? = null,
    // Otro identificador del ejemplar, de la base de datos de Inventaire. Lo trae uno de cada
    // cinco libros y va con los demás números.
    val inventaireId: String? = null,
    // Copias del libro que alguien ha enlazado desde la instancia: Standard Ebooks, Project
    // Gutenberg y sitios así. Son pocos los libros que las tienen, pero cuando las tienen es
    // lo que se quiere pulsar.
    val fileLinks: List<BookFileLink>? = null
)

/**
 * Un enlace a una copia del libro, tal y como lo guarda BookWyrm.
 *
 * @property href Dirección de la copia.
 * @property mediaType Formato declarado por quien lo añadió ("ePub", "PDF"...).
 * @property availability "free", "purchase" o "loan"; se enseña tal cual si es otra cosa,
 *   que es preferible a esconder una condición que no se ha previsto.
 * @property attributedTo Usuario que lo añadió. No se enseña: lo que importa es adónde lleva.
 */
data class BookFileLink(
    val href: String? = null,
    val mediaType: String? = null,
    val availability: String? = null,
    val attributedTo: String? = null
)

// NUEVOS MODELOS PARA LA ESTANTERÍA
/**
 * Representa una estantería (colección de libros) de un usuario.
 */
/**
 * La ficha de un autor, tal y como la sirve la instancia en `<autor>.json`.
 *
 * Solo lo que es para leer. La instancia trae además media docena de identificadores de
 * catálogos —isni, viaf, bnfId…—; esos son para bibliotecarios y no para esta pantalla.
 *
 * @property bio Viene con HTML dentro, así que hay que limpiarlo antes de enseñarlo.
 * @property born Fecha ISO, o vacía. La instancia no siempre la tiene.
 */
data class BookWyrmAuthor(
    val id: String? = null,
    val name: String? = null,
    val bio: String? = null,
    val born: String? = null,
    val died: String? = null,
    val website: String? = null,
    val wikipediaLink: String? = null,
    // Claves, no direcciones: la de Wikidata y la de Open Library se arman con ellas.
    val wikidata: String? = null,
    val openlibraryKey: String? = null,
    val aliases: List<String>? = null
)

data class ShelfPage(
    @SerializedName("orderedItems") val orderedItems: List<ShelfBookItem>?,
    // Cuántos libros hay en toda la estantería, no en esta página. Lo dice la cabecera, así
    // que saberlo no obliga a recorrerla entera.
    @SerializedName("totalItems") val totalItems: Int? = null,
    // Dirección de la página siguiente. BookWyrm la omite en la última, y es lo único fiable
    // para saber que se ha llegado al final: pedida una página que no existe, devuelve la
    // última otra vez, y una página puede repetir libros de otra sin ser la última.
    @SerializedName("next") val next: com.google.gson.JsonElement? = null
)

data class ShelfBookItem(
    val id: String?,
    val title: String?,
    // Subtítulo del ejemplar; viene en el Edition del .json, no siempre está relleno.
    val subtitle: String? = null,
    // Título normalizado por el servidor (artículos eliminados) para ordenar alfabéticamente.
    val sortTitle: String? = null,
    val cover: ShelfBookCover?,
    // Campos que ya vienen en el Edition del .json de la estantería (antes se descartaban):
    // número de páginas, idiomas y URLs de autores. No requieren peticiones adicionales.
    val pages: Int? = null,
    val languages: List<String>? = null,
    val authors: List<String>? = null,
    // Formato del ejemplar, también incluido en el Edition: BookWyrm usa los valores
    // "Hardcover", "Paperback", "EBook", "AudiobookFormat" y "GraphicNovel".
    val physicalFormat: String? = null
)

/**
 * Datos por libro que NO están en el .json de la estantería y se obtienen raspando
 * la página HTML del libro (una sola vez por libro, cacheados localmente): nombre del
 * autor, valoración del usuario (admite medias estrellas), y fechas de lectura en ISO.
 *
 * @property bookId URL/identificador del libro (misma clave que [ShelfBookItem.id]).
 * @property authorName Nombre legible del autor (el .json solo trae la URL).
 * @property rating Valoración del usuario (0.5–5.0) o null si no la ha valorado.
 * @property finished Fecha de fin de lectura en formato ISO (yyyy-MM-dd) o null.
 * @property started Fecha de inicio de lectura en formato ISO (yyyy-MM-dd) o null.
 * @property fetchedAt Marca de tiempo (epoch ms) de cuándo se obtuvo, para el resincronizado.
 */
data class BookEnrichment(
    val bookId: String,
    val authorName: String? = null,
    val rating: Double? = null,
    val finished: String? = null,
    val started: String? = null,
    // Idioma legible del libro (p. ej. "Danish"), leído de la página HTML del libro.
    val language: String? = null,
    // Número de páginas extraído de la ficha HTML si faltaba en el .json de la estantería.
    val pages: Int? = null,
    // Datos del formulario oculto «unshelve» de la página del libro, necesarios para quitarlo
    // de su estantería. BookWyrm solo lo renderiza si el libro está en alguna estantería del
    // usuario, así que valen además para saber si se puede ofrecer esa acción.
    // Ojo: [shelfId] es el ID numérico de la estantería, no su identificador de texto.
    val shelfBookId: String? = null,
    val shelfId: String? = null,
    // Serie a la que pertenece el libro, tal y como la enseña su página («Book 5 in ...»).
    // La URL de la serie es su identificador estable: dos series pueden llamarse igual, y el
    // nombre cambia si alguien lo corrige. Todo esto falta mientras nadie haya atado el libro
    // a una serie en la instancia.
    val seriesName: String? = null,
    val seriesUrl: String? = null,
    val seriesPosition: Int? = null,
    // Estantería en la que está el libro, con el identificador que usa BookWyrm: "to-read",
    // "reading", "read" o "stopped-reading". Falta cuando el libro no está en ninguna y también
    // cuando está en una estantería propia del usuario: entonces [shelfId] sí viene, así que
    // «hay estantería pero no es de lectura» se distingue mirando los dos.
    val shelfSlug: String? = null,
    // Otra edición de este mismo libro que el usuario ya tiene en una estantería. La instancia
    // lo avisa en la página («A different edition of this book is on your ... shelf») porque
    // las estanterías guardan ediciones concretas: sin esto se acaba con el mismo libro dos
    // veces, en dos idiomas.
    val otherEditionUrl: String? = null,
    // El nombre lo escribe la instancia en su idioma; el identificador ("read", "to-read"...)
    // no, así que es con el que la app lo dice en el suyo.
    val otherEditionShelfName: String? = null,
    val otherEditionShelfSlug: String? = null,
    // Cada lectura por separado, de la más antigua a la más reciente. [started] y [finished]
    // siguen siendo el resumen (primera fecha de inicio y última de fin), que es lo que
    // enseñan las listas; esto es el detalle, y con una relectura son cosas distintas.
    val readthroughs: List<ReadthroughDates>? = null,
    // Versión del formato con que se raspó esta entrada. Sirve para volver a leer una vez
    // las cachés antiguas cuando se empiezan a extraer campos nuevos; así distinguimos
    // «nunca se buscó» de «se buscó y el libro no está en ninguna estantería».
    // Ver BookWyrmScraper.ENRICHMENT_SCHEMA_VERSION.
    val schemaVersion: Int? = null,
    val fetchedAt: Long? = null
)

/**
 * Una lectura del libro con sus fechas, tal y como la guarda BookWyrm (readthrough).
 *
 * Las fechas van en ISO (yyyy-MM-dd) y cualquiera de las dos puede faltar: una lectura
 * empezada y sin terminar no tiene fin, y una fecha de fin apuntada a posteriori puede no
 * tener inicio.
 *
 * @property id Identificador de la lectura en la instancia, con el que se edita o se borra.
 */
data class ReadthroughDates(
    val id: String,
    val started: String? = null,
    val finished: String? = null
)

/**
 * Representación de la portada de un libro.
 */
data class ShelfBookCover(
    val url: String?
)

// Serializable para conservar los resultados de búsqueda de usuarios al rotar.
data class SuggestedUser(
    val name: String,
    val handle: String,
    val avatarUrl: String,
    val profileUrl: String,
    val isFollowRequest: Boolean = false,
    val formUserId: String? = null,
    val summary: String? = null
) : java.io.Serializable
