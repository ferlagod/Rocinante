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
package com.ferlagod.rocinante.ui.screens.shelves


import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.StarHalf
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ferlagod.rocinante.R
import com.ferlagod.rocinante.ui.components.RatingStars
import com.ferlagod.rocinante.ui.components.ShelfLayoutDialog
import com.ferlagod.rocinante.data.api.BookWyrmApi
import com.ferlagod.rocinante.data.api.BookWyrmScraper
import com.ferlagod.rocinante.data.api.NetworkClient
import com.ferlagod.rocinante.data.local.SettingsData
import com.ferlagod.rocinante.data.local.SettingsPreferences
import com.ferlagod.rocinante.data.model.ShelfBookItem
import com.ferlagod.rocinante.utils.BookWyrmUtils
import com.ferlagod.rocinante.utils.ShelfAlignment
import com.ferlagod.rocinante.utils.ShelfLayout
import com.ferlagod.rocinante.utils.ShelfSection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/**
 * Modelo de datos optimizado para la vista de estanterías (Shelves).
 * Contiene identificadores e información de visualización básica.
 *
 * @property id Identificador único de la estantería.
 * @property title Nombre visible de la estantería.
 * @property bookCount Número de libros en la estantería.
 * @property bookCovers Lista de URLs de portadas para mostrar una vista previa.
 * @property fullUrl URL de la colección original en la API.
 */
/**
 * Lo que la barra de arriba de la app enseña mientras se está dentro de una estantería: su
 * nombre (o el de la serie, el autor o el recorte abiertos) y cómo volver un paso atrás.
 */
data class ShelfHeader(val title: String, val onBack: () -> Unit)

data class ShelfUiItem(
    val slug: String,
    val title: String,
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

/**
 * Una serie de libros con los ejemplares de ella que hay en la estantería.
 *
 * @property url URL de la serie en la instancia. Es la clave con la que se agrupan los libros:
 *   dos series pueden llamarse igual, y el nombre cambia si alguien lo corrige.
 * @property name Nombre visible de la serie.
 * @property books Los libros leídos de esa serie, ya ordenados por su número.
 */
private data class SeriesGroup(
    val url: String,
    val name: String,
    val books: List<ShelfBookItem>
)

/**
 * Las portadas de un grupo en abanico: la primera entera y las siguientes asomando por detrás,
 * para que se vea de un vistazo cuántos libros hay sin gastar una fila por cada uno.
 *
 * Caben las que quepan: se mide el ancho de verdad de la tarjeta en vez de dar por hecho un
 * número, que dejaba media tarjeta vacía en un móvil normal y se saldría por el borde en uno
 * estrecho. Se pintan de la última a la primera para que ese sea el orden de apilado.
 */
@Composable
private fun CoverFan(books: List<ShelfBookItem>) {
    val coverWidth = 70.dp
    val step = 34.dp
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(105.dp)) {
        val fit = if (maxWidth <= coverWidth) 1 else ((maxWidth - coverWidth) / step).toInt() + 1
        val shown = books.take(fit.coerceAtLeast(1))
        for (i in shown.indices.reversed()) {
            val coverUrl = shown[i].cover?.url
            if (!coverUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .offset(x = step * i)
                        .width(coverWidth)
                        .height(105.dp)
                        .clip(MaterialTheme.shapes.small),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

/**
 * Hasta tres portadas montadas una sobre otra, para la tarjeta de cada estantería: dan una
 * idea de qué hay dentro sin abrirla. Sin portadas no ocupa nada.
 */
@Composable
private fun MiniCoverStack(books: List<ShelfBookItem>) {
    val covers = books.mapNotNull { it.cover?.url?.takeIf { url -> url.isNotBlank() } }.take(3)
    if (covers.isEmpty()) return
    val coverWidth = 36.dp
    val step = 14.dp
    Box(
        modifier = Modifier
            .padding(start = 12.dp)
            .width(coverWidth + step * (covers.size - 1))
            .height(54.dp)
    ) {
        covers.forEachIndexed { i, url ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset(x = step * i)
                    .width(coverWidth)
                    .height(54.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
    }
}

/**
 * Un autor con los libros suyos que hay en la estantería.
 *
 * @property key Nombre normalizado, que es con lo que se agrupa. La URL del autor sería más
 *   estable sobre el papel, pero la instancia tiene la misma persona dada de alta varias veces
 *   —Lucinda Riley es a la vez el autor 29068 y el 58144— y agrupando por ella salía repetida
 *   en la lista, con sus libros repartidos.
 * @property name Nombre visible, tal y como lo escribe la instancia.
 * @property books Sus libros, sin ordenar todavía: el orden lo pone la pantalla.
 */
private data class AuthorGroup(
    val key: String,
    val name: String,
    val books: List<ShelfBookItem>
)

/**
 * Modos de ordenación disponibles para el listado de una estantería.
 * DEFAULT conserva el orden que devuelve el servidor. Los modos FINISHED_* y RATING_*
 * dependen de los datos enriquecidos (fecha de fin y valoración) obtenidos por libro.
 */
/** Hvor gammel hyldelisten må blive, før den hentes igen. */
private const val ONE_DAY_MS = 24L * 60 * 60 * 1000

/**
 * Cada cuánto se vuelve a mirar por dónde va cada libro que se está leyendo. Cuesta una
 * petición por libro, y solo cambia cuando alguien lo cambia: lo que se anota desde aquí se
 * guarda en el acto, así que esta espera solo importa si se toca el progreso desde la web.
 */
private const val READING_PROGRESS_TTL_MS = 60L * 60 * 1000

/** Cuántas páginas de libro se piden a la vez para saber el progreso de «Leyendo». */
private const val READING_PROGRESS_CONCURRENCY = 3

private enum class ShelfSortMode {
    DEFAULT, TITLE_ASC, TITLE_DESC, FINISHED_DESC, FINISHED_ASC, STARTED_DESC, STARTED_ASC,
    RATING_DESC, RATING_ASC;

    /**
     * ¿Tiene sentido esta ordenación en esta estantería?
     *
     * Por fecha de fin o de inicio solo en «leídos», y por nota en «leídos» y «leyendo»: en las demás el
     * dato no existe y la lista saldría en un orden que no significa nada. Importa porque la
     * ordenación se recuerda entre estanterías: quien ordena «leídos» por fecha y abre «por
     * leer» debe encontrarla en su orden de siempre, no en uno vacío.
     */
    fun appliesTo(slug: String): Boolean = when (this) {
        FINISHED_DESC, FINISHED_ASC, STARTED_DESC, STARTED_ASC -> slug == "read"
        RATING_DESC, RATING_ASC -> slug == "read" || slug == "reading"
        else -> true
    }

    companion object {
        /**
         * Lo guardado es un pequeño mapa —«read=FINISHED_DESC,to-read=TITLE_ASC»— porque cada
         * estantería tiene su propia idea de orden: los leídos por fecha de fin, los pendientes
         * por título. Recordar una sola para todas obligaría a reordenar a mano al cambiar.
         */
        fun decodeAll(raw: String?): Map<String, ShelfSortMode> =
            raw.orEmpty().split(",").mapNotNull { entry ->
                val (slug, name) = entry.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
                val mode = entries.firstOrNull { it.name == name.trim() } ?: return@mapNotNull null
                slug.trim().takeIf { it.isNotEmpty() }?.let { it to mode }
            }.toMap()

        fun encodeAll(modes: Map<String, ShelfSortMode>): String =
            modes.entries.joinToString(",") { "${it.key}=${it.value.name}" }

        /** La de esta estantería, o la de siempre si no vale aquí o no hay ninguna guardada. */
        fun forShelf(raw: String?, slug: String): ShelfSortMode {
            val mode = decodeAll(raw)[slug] ?: return DEFAULT
            return if (mode.appliesTo(slug)) mode else DEFAULT
        }

        /** Lo guardado, con esta estantería puesta al día. */
        fun withShelfName(raw: String?, slug: String, modeName: String): String {
            val mode = entries.firstOrNull { it.name == modeName } ?: return raw.orEmpty()
            return encodeAll(decodeAll(raw) + (slug to mode))
        }
    }
}

/**
 * Modo de presentación de los libros en una estantería: lista detallada o cuadrícula de portadas.
 *
 * En estanterías nutridas (como «Leídos»), un muro de portadas permite ojear la colección de
 * forma ágil y reconocer libros por su cubierta. En cambio, en «Leyendo» suele ser más útil la
 * lista con páginas, fechas y cálculo de días restantes.
 *
 * Cada estantería conserva en disco su propio modo preferido, para no forzar la misma vista
 * en todas las secciones.
 */
private enum class ShelfDisplayMode {
    LIST, GRID;

    companion object {
        fun decodeAll(raw: String?): Map<String, ShelfDisplayMode> =
            raw.orEmpty().split(",").mapNotNull { entry ->
                val (slug, name) = entry.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
                val mode = entries.firstOrNull { it.name == name.trim() } ?: return@mapNotNull null
                slug.trim().takeIf { it.isNotEmpty() }?.let { it to mode }
            }.toMap()

        fun encodeAll(modes: Map<String, ShelfDisplayMode>): String =
            modes.entries.joinToString(",") { "${it.key}=${it.value.name}" }

        fun forShelf(raw: String?, slug: String): ShelfDisplayMode =
            decodeAll(raw)[slug] ?: LIST

        fun withShelfName(raw: String?, slug: String, modeName: String): String {
            val mode = entries.firstOrNull { it.name == modeName } ?: return raw.orEmpty()
            return encodeAll(decodeAll(raw) + (slug to mode))
        }
    }
}

/**
 * Comparador que mantiene los valores nulos SIEMPRE al final (en ambas direcciones),
 * para que los libros sin dato enriquecido queden abajo en vez de mezclarse.
 */
private fun <T : Comparable<T>> nullsLastComparator(
    descending: Boolean,
    selector: (ShelfBookItem) -> T?
): Comparator<ShelfBookItem> = Comparator { a, b ->
    val x = selector(a)
    val y = selector(b)
    when {
        x == null && y == null -> 0
        x == null -> 1
        y == null -> -1
        else -> if (descending) y.compareTo(x) else x.compareTo(y)
    }
}

/**
 * Formatea una fecha ISO (yyyy-MM-dd) al formato medio del idioma del dispositivo
 * (p. ej. "1. jan. 2025" en danés). Null si la entrada es nula/vacía; si no se puede
 * parsear, devuelve la cadena original.
 */
/**
 * La nota, con el separador decimal del idioma del teléfono y sin decimal cuando es entera:
 * «4» y «4,5» en danés, «4.5» en inglés. Escribirla a pelo daría «4.0» en todas partes.
 */
private fun formatStars(stars: Double): String {
    val format = java.text.NumberFormat.getInstance()
    format.maximumFractionDigits = 1
    return format.format(stars)
}

private fun formatDisplayDate(iso: String?): String? {
    if (iso.isNullOrBlank()) return null
    return try {
        val parser = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val parsed = parser.parse(iso) ?: return iso
        java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(parsed)
    } catch (e: Exception) {
        iso
    }
}

/**
 * Nº de días de lectura (inclusivo: mismo día = 1). El cálculo vive en [ReadingStatsCalculator] para
 * que la ficha del libro cuente exactamente igual que la tarjeta de la estantería.
 */
private fun readingDays(startIso: String?, finishIso: String?): Int? =
    com.ferlagod.rocinante.utils.ReadingStatsCalculator.readingDays(startIso, finishIso)

/**
 * Pantalla que muestra y permite interactuar con los estantes personales del usuario 
 * (por leer, leyendo, leídos). Actúa como punto de entrada antes de ver el detalle de cada estante.
 *
 * @param instanceUrl URL base de la instancia de BookWyrm.
 * @param username Nombre del usuario autenticado.
 * @param cookie Token de sesión para autenticar llamadas a la API.
 * @param api Instancia opcional de [BookWyrmApi]. Si se provee, se reutiliza para eficiencia.
 * @param onNavigateToSettings Acción a ejecutar cuando se solicita navegar a los ajustes desde la pantalla de estantes.
 * @param targetShelfSlug Estantería que hay que abrir automáticamente (viene de la búsqueda), o null.
 * @param targetBookId Libro al que desplazarse y que se resalta dentro de esa estantería, o null.
 * @param targetAuthorName Autor cuyos libros hay que enseñar al abrir esa estantería (viene de
 *   «autores más leídos» del perfil), o null.
 * @param targetFilter Recorte de la estantería que hay que enseñar al abrirla —un año, una nota,
 *   un idioma, un formato—, o null. Viene de tocar una gráfica del perfil.
 * @param onTargetConsumed Se invoca cuando ya se ha saltado al libro, para no repetir el salto.
 * @param isActive Si esta es la pestaña que se está viendo. El carrusel mantiene compuestas
 *   también las de al lado, y solo la visible debe quedarse con el botón de atrás del móvil.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyBooksScreen(
    instanceUrl: String,
    username: String,
    cookie: String,
    api: BookWyrmApi? = null,
    onNavigateToSettings: () -> Unit,
    targetShelfSlug: String? = null,
    targetBookId: String? = null,
    targetAuthorName: String? = null,
    targetFilter: com.ferlagod.rocinante.utils.ShelfFilter? = null,
    onTargetConsumed: () -> Unit = {},
    backToShelvesKey: Int = 0,
    isActive: Boolean = true,
    // Se avisa al entrar y salir de una estantería, para que la barra de arriba diga dónde se
    // está y lleve la flecha de volver.
    onHeaderChange: (ShelfHeader?) -> Unit = {}
) {
    // Cada estantería con lo suyo. La cuarta que trae BookWyrm de serie —los libros que se
    // dejaron a medias— estaba sin enseñar, así que para verlos había que ir a la web; los
    // nombres llevaban traducidos desde siempre, sin nada que los usara.
    val shelvesBySection = ShelfSection.entries.associateWith { section ->
        when (section) {
            ShelfSection.STOPPED_READING -> ShelfUiItem(section.slug, stringResource(R.string.shelf_stopped_title), stringResource(R.string.shelf_stopped_desc), Icons.Default.PauseCircleOutline)
            ShelfSection.TO_READ -> ShelfUiItem(section.slug, stringResource(R.string.shelf_to_read_title), stringResource(R.string.shelf_to_read_desc), Icons.Default.BookmarkBorder)
            ShelfSection.READING -> ShelfUiItem(section.slug, stringResource(R.string.shelf_reading_title), stringResource(R.string.shelf_reading_desc), Icons.AutoMirrored.Filled.MenuBook)
            ShelfSection.READ -> ShelfUiItem(section.slug, stringResource(R.string.shelf_read_title), stringResource(R.string.shelf_read_desc), Icons.Default.CheckCircle)
        }
    }

    // Disposición elegida por el usuario, guardada en ajustes como la del perfil.
    val layoutContext = LocalContext.current
    val layoutScope = rememberCoroutineScope()
    val settingsPreferences = remember(layoutContext) { SettingsPreferences(layoutContext) }
    val settingsState by settingsPreferences.settingsFlow.collectAsStateWithLifecycle(
        initialValue = SettingsData()
    )
    val shelfLayout = remember(settingsState.shelfLayout, settingsState.shelfAlignment) {
        ShelfLayout.decode(settingsState.shelfLayout, settingsState.shelfAlignment)
    }
    var showLayoutDialog by remember { mutableStateOf(false) }
    var showCreateShelf by remember { mutableStateOf(false) }

    // Las estanterías que el usuario se ha hecho: las suyas, no las cuatro de BookWyrm. Se
    // preguntan a la instancia porque solo ella sabe cuáles hay; mientras no llegue la
    // respuesta se ve la pantalla de siempre, sin hueco ni espera.
    val ownApi = remember(instanceUrl, cookie) {
        api ?: NetworkClient.createAuthenticatedApi(instanceUrl, cookie)
    }
    var ownShelves by remember {
        mutableStateOf<List<com.ferlagod.rocinante.data.api.BookWyrmScraper.UserShelf>>(emptyList())
    }
    // Sube al crear una estantería, para volver a preguntar sin recargar la pantalla entera.
    var ownShelvesKey by remember { mutableStateOf(0) }
    val ownShelvesCache = remember(layoutContext) {
        com.ferlagod.rocinante.data.local.TimelineCache(layoutContext)
    }
    LaunchedEffect(instanceUrl, username, ownShelvesKey) {
        val cached = ownShelvesCache.loadUserShelves()
        cached?.let { ownShelves = it }
        // Una lista de estanterías cambia dos veces al año, así que no se pide al entrar: solo
        // si no hay nada guardado, si lo guardado ya tiene un día, o si se ha pedido a mano con
        // «actualizar datos». Antes era una página de 40 kB cada vez que se pasaba por aquí.
        val stale = cached == null || ownShelvesCache.userShelvesAge() > ONE_DAY_MS
        if (stale || ownShelvesKey > 0) {
            val fresh = runCatching {
                com.ferlagod.rocinante.data.api.BookWyrmScraper
                    .getUserShelves(ownApi, instanceUrl, username)
                    .filter { !it.isSystem }
            }.getOrNull()
            // Una respuesta que no llega deja la lista como estaba, sin vaciarla.
            if (fresh != null && fresh != ownShelves) {
                ownShelves = fresh
                ownShelvesCache.saveUserShelves(fresh)
            } else if (fresh != null) {
                // Igual que estaba, pero recién comprobada: cuenta como fresca.
                ownShelvesCache.saveUserShelves(fresh)
            }
        }
    }

    // Todas las estanterías que hay, en una sola lista: las cuatro de BookWyrm y las del
    // usuario, cada una con su tarjeta. El orden es común, así que aquí no se separan.
    val everyShelf = ShelfSection.entries.map { shelvesBySection.getValue(it) } +
        ownShelves.map { own ->
            // La de favoritos es una estantería propia como las demás, pero la aplicación sabe
            // cuál es, así que lleva su corazón y una línea que la explica. Las otras las ha
            // nombrado el usuario y no hay nada que añadir a su nombre.
            val isFavourites = own.identifier == settingsState.favouriteShelf &&
                settingsState.favouriteShelf.isNotBlank()
            ShelfUiItem(
                slug = own.identifier,
                title = own.name,
                description = if (isFavourites) stringResource(R.string.shelf_favourites_desc) else "",
                icon = if (isFavourites) Icons.Filled.Favorite else Icons.AutoMirrored.Filled.LibraryBooks
            )
        }

    // Las apagadas siguen existiendo: la búsqueda puede mandar aquí un libro de una de ellas, y
    // esconder la tarjeta no debe cerrar el camino a la estantería.
    val visibleSlugs = shelfLayout.visible(everyShelf.map { it.slug })
    val shelves = visibleSlugs.mapNotNull { slug -> everyShelf.firstOrNull { it.slug == slug } }
    val allShelves = everyShelf

    // Qué estantería está abierta. Guardado y no solo recordado: el carrusel deshace la
    // pestaña en cuanto se pasa a la de al lado, y al volver se entraba otra vez por la lista
    // de estanterías. Se guarda el nombre y no la estantería entera porque lleva un icono
    // dentro, que no es de las cosas que se pueden guardar.
    var selectedShelfSlug by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedShelf = allShelves.firstOrNull { it.slug == selectedShelfSlug }

    // Al pulsar un libro de las estanterías en la búsqueda se abre aquí su estantería.
    LaunchedEffect(targetShelfSlug) {
        val slug = targetShelfSlug ?: return@LaunchedEffect
        if (allShelves.any { it.slug == slug }) selectedShelfSlug = slug
    }

    // Volver a tocar «Mis libros» estando ya aquí devuelve a la lista de estanterías, como
    // hace cualquier aplicación con su barra de abajo. Llega como un número que sube en cada
    // toque, y solo cuenta que suba: al componer la pantalla ya viene con el valor que lleve,
    // y cerrar entonces la estantería se llevaría por delante la que abre la búsqueda.
    var lastBackToShelvesKey by remember { mutableStateOf(backToShelvesKey) }
    LaunchedEffect(backToShelvesKey) {
        if (backToShelvesKey != lastBackToShelvesKey) {
            lastBackToShelvesKey = backToShelvesKey
            selectedShelfSlug = null
        }
    }

    // Lo guardado de cada estantería, para enseñar en su tarjeta cuántos libros tiene y unas
    // portadas. Es la caché que ya se llena al abrirlas: no cuesta ninguna petición, y una
    // estantería que aún no se ha abierto nunca sale sin número en vez de con un cero falso.
    var shelfPreviews by remember { mutableStateOf<Map<String, List<ShelfBookItem>>>(emptyMap()) }
    val everySlug = everyShelf.map { it.slug }
    LaunchedEffect(everySlug, selectedShelfSlug == null) {
        if (selectedShelfSlug != null) return@LaunchedEffect
        shelfPreviews = everySlug.mapNotNull { slug ->
            ownShelvesCache.loadShelfBooks(slug)?.let { slug to it }
        }.toMap()
    }

    if (selectedShelf == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // La explicación con el más al lado: crear una estantería es cosa de esta pantalla,
            // no de la lista, así que va arriba y se queda quieto aunque las tarjetas se muevan.
            // El título «Mis libros» ya lo dice la barra de arriba; aquí estaba repetido.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.shelf_screen_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                // El más se puede quitar desde «editar página»: quien no se hace
                // estanterías no necesita el botón mirándole todos los días.
                if (settingsState.allowCreateShelves) {
                    IconButton(onClick = { showCreateShelf = true }) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.shelf_create_action)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            // Cuatro tarjetas como mucho en una pantalla alta: arriba dejan medio móvil en
            // blanco y hay que estirar el pulgar hasta ellas. El hueco sobrante lo ocupa esta
            // caja, y la elección del usuario decide contra qué borde se apoyan las tarjetas.
            // El título no se mueve: es de la pantalla, no de la lista.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = when (shelfLayout.alignment) {
                    ShelfAlignment.TOP -> Alignment.TopCenter
                    ShelfAlignment.BOTTOM -> Alignment.BottomCenter
                }
            ) {
                // Con letra muy grande las cuatro tarjetas pueden no caber; entonces la
                // columna llena la caja y se desplaza, y la alineación deja de notarse.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    shelves.forEach { shelf ->
                        OutlinedCard(
                            onClick = { selectedShelfSlug = shelf.slug },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val preview = shelfPreviews[shelf.slug]
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = shelf.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = shelf.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    preview?.let { books ->
                                        Text(
                                            text = pluralStringResource(R.plurals.series_books_count, books.size, books.size),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (shelf.description.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = shelf.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                preview?.let { books -> MiniCoverStack(books) }
                            }
                        }
                    }

                    // Ajustes de la propia página, detrás de las estanterías: se usa una vez y
                    // no debe competir con ellas. Igual que en el perfil.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        TextButton(onClick = { showLayoutDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.shelf_layout_edit))
                        }
                    }
                }
            }
        }

        if (showCreateShelf) {
            com.ferlagod.rocinante.ui.components.CreateShelfDialog(
                api = ownApi,
                instanceUrl = instanceUrl,
                username = username,
                context = layoutContext,
                coroutineScope = layoutScope,
                // Recién creada, se vuelve a preguntar por la lista, para que salga sin tener
                // que salir de la pantalla y volver.
                onCreated = { ownShelvesKey++ },
                onDismiss = { showCreateShelf = false }
            )
        }

        if (showLayoutDialog) {
            ShelfLayoutDialog(
                initialLayout = shelfLayout,
                shelves = everyShelf.map {
                    com.ferlagod.rocinante.ui.components.ShelfEntry(it.slug, it.title)
                },
                initialAllowCreate = settingsState.allowCreateShelves,
                onDismiss = { showLayoutDialog = false },
                onSave = { updated, allowCreate ->
                    showLayoutDialog = false
                    layoutScope.launch {
                        settingsPreferences.setShelfLayout(updated.encode(), updated.alignment.id)
                        settingsPreferences.setOwnShelfLayout("", allowCreate)
                    }
                }
            )
        }
    } else {
        selectedShelf?.let { shelf ->
            ShelfNativeDetailScreen(
                instanceUrl = instanceUrl,
                username = username,
                cookie = cookie,
                sharedApi = api,
                shelf = shelf,
                onBack = { selectedShelfSlug = null },
                onNavigateToSettings = onNavigateToSettings,
                highlightBookId = targetBookId.takeIf { targetShelfSlug == shelf.slug },
                onHighlightConsumed = onTargetConsumed,
                onResync = { ownShelvesKey++ },
                openAuthorName = targetAuthorName.takeIf { targetShelfSlug == shelf.slug },
                openFilter = targetFilter.takeIf { targetShelfSlug == shelf.slug },
                onTargetTaken = onTargetConsumed,
                storedSortModes = settingsState.shelfSortMode,
                onSortModeChanged = { slug, modeName ->
                    layoutScope.launch {
                        settingsPreferences.setShelfSortMode(
                            ShelfSortMode.withShelfName(settingsState.shelfSortMode, slug, modeName)
                        )
                    }
                },
                storedDisplayModes = settingsState.shelfDisplayMode,
                onDisplayModeChanged = { slug, modeName ->
                    layoutScope.launch {
                        settingsPreferences.setShelfDisplayMode(
                            ShelfDisplayMode.withShelfName(settingsState.shelfDisplayMode, slug, modeName)
                        )
                    }
                },
                backEnabled = isActive,
                onHeaderChange = onHeaderChange
            )
        }
    }
}

/**
 * Pantalla de detalle de una estantería nativa. Muestra una cuadrícula de libros
 * utilizando el cliente de red nativo (NetworkClient) y permite visualizar detalles de un libro.
 *
 * @param instanceUrl URL de la instancia actual.
 * @param username Nombre del usuario activo.
 * @param cookie Cookie de sesión autenticada.
 * @param sharedApi Cliente API de BookWyrm (opcional).
 * @param shelf Estantería a visualizar.
 * @param onBack Callback para volver atrás.
 * @param onNavigateToSettings Callback para navegar a la configuración.
 * @param highlightBookId Libro al que desplazarse y resaltar al abrir la pantalla, o null.
 * @param onHighlightConsumed Se invoca cuando ya se ha localizado el libro (o se sabe que no está).
 * @param openAuthorName Autor cuyos libros hay que enseñar nada más abrir, o null. Llega el
 *   nombre visible y se busca por él entre los grupos, con la misma normalización que usan.
 * @param openFilter Recorte que hay que enseñar nada más abrir —un año, una nota, un idioma, un
 *   formato—, o null.
 * @param backEnabled Si el botón de atrás del móvil lo atiende esta pantalla. Falso mientras la
 *   pestaña no sea la que se ve, para no quitárselo a la que sí lo está.
 */
@Composable
fun ShelfNativeDetailScreen(
    instanceUrl: String,
    username: String,
    cookie: String,
    sharedApi: BookWyrmApi? = null,
    shelf: ShelfUiItem,
    onBack: () -> Unit,
    onNavigateToSettings: () -> Unit,
    highlightBookId: String? = null,
    onHighlightConsumed: () -> Unit = {},
    openAuthorName: String? = null,
    openFilter: com.ferlagod.rocinante.utils.ShelfFilter? = null,
    // La ordenación guardada de cada estantería, tal cual está en los ajustes. Se lee una vez
    // al abrir: cambiarla luego en otra estantería no debe reordenar esta bajo el dedo.
    storedSortModes: String = "",
    // Se manda el nombre y no el tipo: la enumeración es privada de este fichero, y sacarla
    // de aquí solo para pasar un valor la volvería parte de la interfaz sin motivo.
    onSortModeChanged: (String, String) -> Unit = { _, _ -> },
    // El modo de vista guardado (lista o cuadrícula de portadas) para cada estantería.
    storedDisplayModes: String = "",
    onDisplayModeChanged: (String, String) -> Unit = { _, _ -> },
    // Se invoca en cuanto esta pantalla se ha quedado con el autor o el recorte que le
    // mandaban, para que quien lo mandó lo olvide.
    onTargetTaken: () -> Unit = {},
    // Se invoca al pedir «actualizar datos», para que también se vuelva a mirar qué
    // estanterías tiene el usuario: es el momento en que uno espera que todo se repase.
    onResync: () -> Unit = {},
    backEnabled: Boolean = true,
    onHeaderChange: (ShelfHeader?) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    

    val api = remember(instanceUrl, cookie) {
        sharedApi ?: NetworkClient.createAuthenticatedApi(instanceUrl, cookie)
    }

    var books by remember { mutableStateOf<List<ShelfBookItem>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isPaginating by remember { mutableStateOf(false) }
    var hasMorePages by remember { mutableStateOf(true) }
    var currentPage by remember { mutableStateOf(1) }
    var refreshTrigger by remember { mutableStateOf(0) }
    var isNetworkRefreshed by remember { mutableStateOf(false) }

    // La ordenación con la que se abrió la anterior, si vale aquí. Se lee una vez: cambiarla
    // más tarde en otra estantería no debe reordenar esta bajo el dedo.
    var sortMode by remember(shelf.slug) { mutableStateOf(ShelfSortMode.DEFAULT) }
    // Los ajustes llegan de disco un instante después de componer, así que leerlos al crear el
    // estado cogía siempre el valor vacío: la estantería salía en el orden del servidor por muy
    // guardado que estuviera. Se aplican en cuanto llegan, y **una sola vez**: cambiar la
    // ordenación de otra estantería no debe reordenar esta bajo el dedo.
    var sortRestored by remember(shelf.slug) { mutableStateOf(false) }
    LaunchedEffect(shelf.slug, storedSortModes) {
        if (!sortRestored && storedSortModes.isNotEmpty()) {
            sortMode = ShelfSortMode.forShelf(storedSortModes, shelf.slug)
            sortRestored = true
        }
    }
    var displayMode by remember(shelf.slug) { mutableStateOf(ShelfDisplayMode.LIST) }
    var displayRestored by remember(shelf.slug) { mutableStateOf(false) }
    LaunchedEffect(shelf.slug, storedDisplayModes) {
        if (!displayRestored && storedDisplayModes.isNotEmpty()) {
            displayMode = ShelfDisplayMode.forShelf(storedDisplayModes, shelf.slug)
            displayRestored = true
        }
    }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var yearMenuExpanded by remember { mutableStateOf(false) }
    // Collator con nivel PRIMARY: ignora mayúsculas/acentos pero respeta el orden
    // alfabético del idioma (p. ej. æ/ø/å en danés se colocan correctamente).
    val collator = remember {
        java.text.Collator.getInstance().apply { strength = java.text.Collator.PRIMARY }
    }

    // Datos enriquecidos por libro (autor, valoración, fechas) obtenidos de la página HTML,
    // cacheados localmente. Clave = ShelfBookItem.id.
    var enrichment by remember { mutableStateOf<Map<String, com.ferlagod.rocinante.data.model.BookEnrichment>>(emptyMap()) }


    var isEnriching by remember { mutableStateOf(false) }

    // Solo un recorrido de enriquecimiento a la vez: el de toda la estantería y el de un
    // libro suelto escriben en la misma caché.
    val enrichLock = remember { kotlinx.coroutines.sync.Mutex() }
    var enrichDone by remember { mutableStateOf(0) }
    var enrichTotal by remember { mutableStateOf(0) }
    // Se incrementa al pedir un resincronizado manual para forzar volver a obtener todo.
    var resyncTrigger by remember { mutableStateOf(0) }

    var selectedBookDetails by remember { mutableStateOf<com.ferlagod.rocinante.data.model.BookWyrmBookDetails?>(null) }
    var selectedBookReviews by remember { mutableStateOf<List<com.ferlagod.rocinante.data.model.ActivityPubActivity>>(emptyList()) }
    var fallbackCoverUrl by remember { mutableStateOf("") }
    var activeBookUrl by remember { mutableStateOf("") }
    var isLoadingDetails by remember { mutableStateOf(false) }
    // Número de la apertura de ficha en curso. Sube al abrir un libro y al cerrar la ficha,
    // así que una respuesta que llega tarde sabe que ya no le toca pintar nada.
    var detailsRequestId by remember { mutableStateOf(0) }

    var showTimePicker by remember { mutableStateOf(false) }

    // Estado de la lista y la cuadrícula, necesario para poder desplazarse hasta un libro concreto.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val gridState = rememberLazyGridState()

    // Por dónde iba la lista, guardado como **el libro** que estaba arriba y no como el número
    // de fila. El número no aguanta: los libros llegan primero de la caché y luego de la red,
    // y encima de la lista hay elementos que aparecen y desaparecen mientras carga, así que la
    // misma fila deja de ser el mismo sitio. El libro sí es el mismo, llegue cuando llegue.
    var savedTopBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var savedScrollOffset by rememberSaveable { mutableStateOf(0) }
    // Se repone una sola vez por cada vez que se entra; después manda quien esté leyendo.
    var scrollRestored by remember { mutableStateOf(false) }
    var highlightedBookId by remember { mutableStateOf<String?>(null) }
    // Libro al que ya se ha viajado, para animar solo la primera vez.
    var scrolledToTarget by remember { mutableStateOf<String?>(null) }

    val settingsPreferences = remember { com.ferlagod.rocinante.data.local.SettingsPreferences(context) }
    val settingsState by settingsPreferences.settingsFlow.collectAsState(initial = com.ferlagod.rocinante.data.local.SettingsData())

    val dataCache = remember(context) { com.ferlagod.rocinante.data.local.TimelineCache(context) }

    // Cuánto falta para terminar cada libro que se está leyendo. Solo en «Leyendo»: la cuenta
    // necesita el progreso, que no viene en la estantería y cuesta una petición por libro. Ahí
    // son dos o tres libros; en «Leídos» serían cientos, y además no significaría nada.
    var daysLeftByBook by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    // Y qué parte se lleva leída, para la barra del borde de la tarjeta. Va aparte de los días
    // porque se sabe antes: sin fecha de inicio no hay previsión, pero el avance sí se conoce.
    var fractionByBook by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    // Se espera a que termine el relleno de datos por libro: mientras corre, `enrichment`
    // cambia con cada libro, y con él en las claves este efecto se reiniciaba sin parar y no
    // llegaba nunca al final de su recorrido.
    LaunchedEffect(shelf.slug, books.size, isEnriching, resyncTrigger) {
        if (shelf.slug != "reading" || books.isEmpty() || isEnriching) {
            if (shelf.slug != "reading") {
                daysLeftByBook = emptyMap()
                fractionByBook = emptyMap()
            }
            return@LaunchedEffect
        }
        val fractions = mutableMapOf<String, Double>()

        // Lo guardado, que se pinta al instante y de paso evita las peticiones. Pasar por
        // aquí en el carrusel deshace la pantalla y la vuelve a montar, y sin esto cada
        // pasada volvía a pedir el progreso de todos los libros para el mismo resultado.
        val stored = dataCache.loadReadingFractions().orEmpty()
        val fresh = dataCache.readingFractionsAge() < READING_PROGRESS_TTL_MS &&
            resyncTrigger == 0
        stored.forEach { (id, value) -> fractions[id] = value }
        fractionByBook = fractions.toMap()

        // Lo que ya se sabe y sigue siendo reciente no se vuelve a pedir.
        val pending = books.filter { book -> book.id != null && !(fresh && stored.containsKey(book.id)) }
        if (pending.isEmpty()) return@LaunchedEffect

        // Antes, uno detrás de otro con una pausa entre medias: con diez libros eran varios
        // segundos. Ahora unos pocos a la vez, sin pasar de tres para no cargar al servidor
        // (cada uno es la página entera del libro) ni despertar a protecciones como Anubis.
        // Todo corre en el hilo principal (la red va por dentro a IO), así que el mapa no
        // se toca desde dos sitios a la vez.
        val limiter = kotlinx.coroutines.sync.Semaphore(READING_PROGRESS_CONCURRENCY)
        try {
            kotlinx.coroutines.coroutineScope {
                pending.forEach { book ->
                    val id = book.id ?: return@forEach
                    launch {
                        val progress = limiter.withPermit {
                            runCatching {
                                com.ferlagod.rocinante.data.api.BookWyrmScraper.getReadingProgress(api, id)
                            }.getOrNull()
                        }
                        val fraction = com.ferlagod.rocinante.utils.ReadingPace.fractionRead(
                            progress = progress?.progress,
                            isPercent = progress?.mode == "PCT",
                            totalPages = book.pages
                        )
                        fraction?.let {
                            fractions[id] = it
                            fractionByBook = fractions.toMap()
                        }
                    }
                }
            }
        } finally {
            // Una sola escritura al final (antes, una por libro), también si se sale de la
            // pantalla a medias, para no volver a pedir lo ya recogido. Los libros que ya no
            // están en la estantería se caen solos: se guarda lo recogido en esta pasada, no lo
            // de antes más esto.
            val snapshot = fractions.toMap()
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                dataCache.saveReadingFractions(snapshot)
            }
        }
    }

    // Los días que faltan, en su propio efecto. La fecha de inicio no viene con la
    // estantería: la trae el relleno por libro, que llega de disco un instante después. Antes
    // se calculaban de una vez dentro del efecto de arriba, con lo que hubiera en ese momento
    // —casi siempre nada—, y no se volvían a mirar: la línea no salía. Aquí no se pide nada a
    // nadie, así que rehacer la cuenta cada vez que llega un dato no cuesta.
    LaunchedEffect(shelf.slug, books, fractionByBook, enrichment) {
        if (shelf.slug != "reading") {
            daysLeftByBook = emptyMap()
            return@LaunchedEffect
        }
        val today = java.time.LocalDate.now()
        daysLeftByBook = books.mapNotNull { book ->
            val id = book.id ?: return@mapNotNull null
            com.ferlagod.rocinante.utils.ReadingPace.daysLeft(
                startedIso = enrichment[id]?.started,
                fraction = fractionByBook[id],
                today = today
            )?.let { id to it }
        }.toMap()
    }

    // Qué libros llevan corazón. Se guarda solo la lista de direcciones, y se enseña desde
    // disco al instante; la instancia se pregunta detrás y solo si hace falta, con la misma
    // regla que la lista de estanterías: nada guardado, un día viejo, o «actualizar datos».
    var favouriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Vuelve a mirar también al volver de la ficha de un libro: allí puede haberse marcado
    // o desmarcado un favorito, y entonces lo guardado ya está al día. Eso no pide nada a
    // la instancia: la condición de más abajo solo deja pasar lo que de verdad hace falta.
    LaunchedEffect(settingsState.favouriteShelf, resyncTrigger, refreshTrigger) {
        val identifier = settingsState.favouriteShelf.takeIf { it.isNotBlank() }
        if (identifier == null) {
            favouriteIds = emptySet()
            return@LaunchedEffect
        }
        dataCache.loadFavouriteBookIds()?.let { favouriteIds = it }
        val session = runCatching {
            com.ferlagod.rocinante.data.local.SessionStorage(context).sessionFlow.first()
        }.getOrNull() ?: return@LaunchedEffect
        val stale = dataCache.favouriteBookIdsAge() > ONE_DAY_MS
        if (favouriteIds.isEmpty() || stale || resyncTrigger > 0) {
            val fresh = runCatching {
                com.ferlagod.rocinante.data.repository.FavouriteShelf.bookIds(
                    api, session.instanceUrl, session.username, identifier
                )
            }.getOrNull()
            if (fresh != null) {
                favouriteIds = fresh
                dataCache.saveFavouriteBookIds(fresh)
            }
        }
    }


    // Estantería que se está trayendo de la red, aparte de la que se ve. Sustituir lo que
    // hay en pantalla por la primera página encogía la lista a diez libros y la hacía crecer
    // otra vez página a página: la vista daba tumbos, y un libro al que se acabara de saltar
    // desaparecía a mitad de camino hasta que llegaba su página.
    var incoming by remember { mutableStateOf<List<ShelfBookItem>>(emptyList()) }
    // ¿Hay una lista cacheada en pantalla que merece la pena conservar mientras se refresca?
    var keepingCache by remember { mutableStateOf(false) }
    // Un refresco a medias no debe pisar ni la pantalla ni la caché con una lista truncada.
    var refreshFailed by remember { mutableStateOf(false) }

    LaunchedEffect(shelf.slug, refreshTrigger, currentPage) {
        var hadCompleteCache = false
        if (currentPage == 1) {
            isNetworkRefreshed = false
            refreshFailed = false
            val cachedBooks = dataCache.loadShelfBooks(shelf.slug)
            hadCompleteCache = !cachedBooks.isNullOrEmpty()
            if (cachedBooks != null && books.isEmpty()) {
                books = cachedBooks
                isLoading = false
            } else if (books.isEmpty()) {
                isLoading = true
            }
        } else {
            isPaginating = true
        }
        try {
            val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
            val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
            val cleanUser = username.removePrefix("@").substringBefore("@").trim()
            // Por /books/ y no por /shelf/: las cuatro de serie responden por las dos vías,
            // pero las propias del usuario solo por esta.
            val shelfJsonUrl = "${baseUrl}user/$cleanUser/books/${shelf.slug}.json?page=$currentPage"

            val fetchedItems = try {
                val response = api.getShelfData(shelfJsonUrl)
                response.orderedItems ?: emptyList()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val shelfHtmlUrl = "${baseUrl}user/$cleanUser/books/${shelf.slug}?page=$currentPage"
                val scraped = com.ferlagod.rocinante.data.api.BookWyrmScraper.scrapeShelfPage(api, shelfHtmlUrl, baseUrl)
                if (scraped == null && currentPage == 1 && books.isEmpty()) {
                    throw e
                }
                scraped ?: emptyList()
            }

            if (currentPage == 1) {
                incoming = fetchedItems
                // Con una sola página no se sabe todavía si hay más: lo dirá la siguiente.
                hasMorePages = fetchedItems.isNotEmpty()
                // Con una lista cacheada delante no se toca la pantalla: se sigue viendo
                // entera mientras por detrás se recompone la nueva, y se cambia de golpe al
                // terminar. Guardar aquí la primera página truncaría además esa caché (y con
                // ella las estadísticas del perfil) hasta que acabase la paginación.
                keepingCache = hadCompleteCache && books.isNotEmpty()
                if (!keepingCache) {
                    books = incoming
                }
                isNetworkRefreshed = true
            } else {
                // Deduplicar: solo añadir libros cuyo id no esté ya en la lista,
                // para evitar repeticiones al re-ejecutarse el efecto.
                val existingIds = incoming.mapNotNull { it.id }.toSet()
                val newItems = fetchedItems.filter { it.id == null || it.id !in existingIds }
                // Que se acabó la estantería no lo dice el tamaño de la página sino que ya no
                // llegue nada nuevo. Pedida una página que no existe, la instancia devuelve la
                // última otra vez; y como la última de esta estantería traía justo diez libros,
                // «menos de diez es la última» no se cumplía nunca y se pedía la misma página
                // una y otra vez. La estantería no llegaba a darse por completa, así que la
                // lista nueva no llegaba a la pantalla y el relleno de datos por libro, que
                // espera a que termine la paginación, no empezaba nunca.
                hasMorePages = newItems.isNotEmpty()
                incoming = incoming + newItems
                if (!keepingCache) books = incoming
            }
            errorMessage = null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (books.isEmpty()) {
                errorMessage = com.ferlagod.rocinante.utils.NetworkErrors.message(context, e)
            }
            refreshFailed = true
            hasMorePages = false
        } finally {
            isLoading = false
            isPaginating = false
        }
    }

    // Lista mostrada: aplica la ordenación elegida. FINISHED_* y RATING_* usan los datos
    // enriquecidos; los libros sin dato quedan al final. Se recalcula al llegar más datos.
    // La misma ordenación vale para la estantería entera y para los libros de un autor, así
    // que se aplica desde un solo sitio.
    val sortBooks: (List<ShelfBookItem>, ShelfSortMode) -> List<ShelfBookItem> =
        remember(enrichment, collator) {
            { list, mode ->
                val byTitle = Comparator<ShelfBookItem> { a, b ->
                    collator.compare(a.sortTitle ?: a.title ?: "", b.sortTitle ?: b.title ?: "")
                }
                fun finishedOf(b: ShelfBookItem) = b.id?.let { enrichment[it]?.finished }
                fun startedOf(b: ShelfBookItem) = com.ferlagod.rocinante.utils.ShelfFiltering
                    .latestStarted(b.id?.let { enrichment[it] })
                fun ratingOf(b: ShelfBookItem) = b.id?.let { enrichment[it]?.rating }
                when (mode) {
                    ShelfSortMode.DEFAULT -> list
                    ShelfSortMode.TITLE_ASC -> list.sortedWith(byTitle)
                    ShelfSortMode.TITLE_DESC -> list.sortedWith(byTitle).reversed()
                    ShelfSortMode.FINISHED_DESC -> list.sortedWith(nullsLastComparator(true) { finishedOf(it) })
                    ShelfSortMode.FINISHED_ASC -> list.sortedWith(nullsLastComparator(false) { finishedOf(it) })
                    ShelfSortMode.STARTED_DESC -> list.sortedWith(nullsLastComparator(true) { startedOf(it) })
                    ShelfSortMode.STARTED_ASC -> list.sortedWith(nullsLastComparator(false) { startedOf(it) })
                    ShelfSortMode.RATING_DESC -> list.sortedWith(nullsLastComparator(true) { ratingOf(it) })
                    ShelfSortMode.RATING_ASC -> list.sortedWith(nullsLastComparator(false) { ratingOf(it) })
                }
            }
        }

    val displayedBooks = remember(books, sortMode, enrichment) { sortBooks(books, sortMode) }

    // ── Vista por series ──
    // «Leídos» puede verse agrupado en series: primero la lista de series y, al elegir una,
    // sus libros en el orden en que se leen. Son las mismas tarjetas de siempre; lo único que
    // cambia es qué libros entran y en qué orden.
    var showSeriesList by rememberSaveable { mutableStateOf(false) }
    var openSeriesUrl by rememberSaveable { mutableStateOf<String?>(null) }

    // Series de las que hay algún libro en la estantería. Solo salen los libros que alguien
    // haya atado a una serie en la instancia; del resto no se sabe y no aparecen.
    val seriesGroups = remember(books, enrichment) {
        books
            .mapNotNull { book ->
                val data = book.id?.let { enrichment[it] } ?: return@mapNotNull null
                val url = data.seriesUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                url to book
            }
            .groupBy({ it.first }, { it.second })
            .map { (url, grouped) ->
                SeriesGroup(
                    url = url,
                    name = grouped.firstNotNullOfOrNull { b ->
                        b.id?.let { enrichment[it]?.seriesName }?.takeIf { it.isNotBlank() }
                    } ?: url,
                    // Sin número el libro va al final: se sabe que es de la serie, pero no dónde.
                    books = grouped.sortedWith(
                        nullsLastComparator(false) { b -> b.id?.let { enrichment[it]?.seriesPosition } }
                    )
                )
            }
            .sortedWith(compareBy(collator) { it.name })
    }

    // ── Vista por autores ──
    // Igual que las series, pero por quien escribe: primero los autores en orden alfabético y,
    // al elegir uno, sus libros. Un libro escrito a cuatro manos sale bajo cada uno de ellos,
    // que es lo que se espera al buscar «qué he leído de esta persona».
    var showAuthorList by rememberSaveable { mutableStateOf(false) }
    var openAuthorKey by rememberSaveable { mutableStateOf<String?>(null) }

    // Mismo nombre, misma persona: se ignoran mayúsculas y espacios de más para que una ficha
    // escrita con dos espacios no abra un autor aparte.
    fun authorKey(name: String) = name.trim().replace(Regex("\\s+"), " ").lowercase()

    val authorGroups = remember(books, enrichment) {
        books
            .flatMap { book ->
                // El .json trae las URLs de los autores y el enriquecimiento sus nombres, en el
                // mismo orden. Cuando las cuentas no cuadran (un libro sin enriquecer todavía,
                // o un nombre con coma), se agrupa por el texto entero antes que repartirlo mal.
                val urls = book.authors?.filter { it.isNotBlank() }.orEmpty()
                val names = book.id?.let { enrichment[it]?.authorName }
                    ?.split(", ")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                when {
                    urls.isNotEmpty() && urls.size == names.size ->
                        names.map { name -> Triple(authorKey(name), name, book) }
                    names.isNotEmpty() -> {
                        val whole = names.joinToString(", ")
                        listOf(Triple(authorKey(whole), whole, book))
                    }
                    // Sin nombre todavía (el libro aún no se ha leído de la web) queda la URL,
                    // y en cuanto llegue el nombre se junta con los demás libros de esa persona.
                    urls.isNotEmpty() ->
                        urls.map { url -> Triple(url, url.trimEnd('/').substringAfterLast('/'), book) }
                    else -> emptyList()
                }
            }
            .groupBy { it.first }
            .map { (key, entries) ->
                AuthorGroup(
                    key = key,
                    // Si la instancia escribe el nombre de varias maneras, manda la más repetida.
                    name = entries.map { it.second }.filter { it.isNotBlank() }
                        .groupingBy { it }.eachCount()
                        .maxByOrNull { it.value }?.key ?: key,
                    books = entries.map { it.third }.distinctBy { it.id ?: it.title }
                )
            }
            .sortedWith(compareBy(collator) { it.name })
    }

    // La dirección de la ficha de cada autor, para poder enseñarla al final de sus libros.
    // Solo se puede emparejar cuando el libro trae tantas direcciones como nombres; con un
    // «Fulano, Mengano» en un solo campo no se sabe cuál es de quién y se deja sin.
    val authorUrlByKey = remember(books, enrichment) {
        val map = mutableMapOf<String, String>()
        books.forEach { book ->
            val urls = book.authors?.filter { it.isNotBlank() }.orEmpty()
            val names = book.id?.let { enrichment[it]?.authorName }
                ?.split(", ")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            if (urls.isNotEmpty() && urls.size == names.size) {
                names.forEachIndexed { i, name -> map.putIfAbsent(authorKey(name), urls[i]) }
            } else if (urls.isNotEmpty() && names.isEmpty()) {
                // Sin nombre todavía, la clave del grupo es la propia dirección.
                urls.forEach { map.putIfAbsent(it, it) }
            }
        }
        map.toMap()
    }

    // La ficha de quien firma los libros que se están mirando. Se pide **después** de pintar la
    // lista y aparece cuando llega: la estantería no debe esperar por esto. Guardada una vez,
    // volver a entrar no cuesta nada, y «Actualizar datos» la borra con las demás.
    var openAuthorInfo by remember {
        mutableStateOf<com.ferlagod.rocinante.data.model.BookWyrmAuthor?>(null)
    }
    LaunchedEffect(openAuthorKey, authorUrlByKey) {
        openAuthorInfo = null
        val url = openAuthorKey?.let { authorUrlByKey[it] } ?: return@LaunchedEffect
        val cached = dataCache.loadAuthor(url)
        openAuthorInfo = cached ?: runCatching {
            api.getAuthor(com.ferlagod.rocinante.utils.BookWyrmUtils.ensureJsonUrl(url))
        }.getOrNull()?.also { dataCache.saveAuthor(url, it) }
    }

    // Autor que llega del perfil: se entra directamente a sus libros. Los grupos se arman con
    // los datos por libro, que tardan un momento en llegar de la caché, así que no basta con
    // mirarlo al entrar; se espera a que haya autores y entonces se decide de una vez.
    // Mientras tanto se enseña la lista de autores, que es a dónde lleva ese camino.
    var authorTargetDone by remember(openAuthorName) { mutableStateOf(false) }
    LaunchedEffect(openAuthorName, authorGroups.isNotEmpty()) {
        if (openAuthorName == null || authorTargetDone) return@LaunchedEffect
        showAuthorList = true
        if (authorGroups.isEmpty()) return@LaunchedEffect
        // Si el nombre no cuadra con ningún grupo —la instancia lo escribe de otra manera, o
        // ese libro aún no se ha leído de la web— se queda en la lista, que al menos deja
        // elegir, en vez de en una pantalla vacía.
        openAuthorKey = authorGroups.firstOrNull { it.key == authorKey(openAuthorName) }?.key
        authorTargetDone = true
        // Servido, igual que el recorte: si no, volver a «Mis libros» desde la barra de abajo
        // volvería a meter en los libros de ese autor.
        onTargetTaken()
    }

    // Recorte que llega del perfil (un año, una nota, un idioma, un formato). Se copia a un
    // estado propio para que «Volver» pueda deshacerlo: si se leyera del parámetro, quitarlo
    // no serviría de nada porque volvería a entrar en la siguiente recomposición.
    var activeFilter by remember {
        mutableStateOf<com.ferlagod.rocinante.utils.ShelfFilter?>(null)
    }
    LaunchedEffect(openFilter) {
        if (openFilter == null) return@LaunchedEffect
        activeFilter = openFilter
        // Ya está servido: se avisa para que deje de mandarse. Si siguiera puesto, volver a
        // «Mis libros» desde la barra de abajo y abrir cualquier estantería lo aplicaría otra
        // vez, y un recorte que se acababa de deshacer reaparecería solo. Se avisa después de
        // guardarlo, no antes, para que quitarlo no llegue a borrar lo que se acaba de coger.
        onTargetTaken()
    }

    // Con un recorte manda el recorte; con una serie abierta manda su orden —el de lectura—;
    // con un autor abierto manda la ordenación elegida, y sin elegir nada sus libros salen
    // alfabéticos, que es como se busca en la obra de alguien. Sin nada abierto, la estantería.
    val visibleBooks = when {
        activeFilter != null -> sortBooks(
            com.ferlagod.rocinante.utils.ShelfFiltering.apply(
                books, enrichment, activeFilter!!
            ),
            sortMode
        )
        openSeriesUrl != null ->
            seriesGroups.firstOrNull { it.url == openSeriesUrl }?.books ?: displayedBooks
        openAuthorKey != null -> {
            val ofAuthor = authorGroups.firstOrNull { it.key == openAuthorKey }?.books.orEmpty()
            sortBooks(
                ofAuthor,
                if (sortMode == ShelfSortMode.DEFAULT) ShelfSortMode.TITLE_ASC else sortMode
            )
        }
        else -> displayedBooks
    }

    // Cargamos todas las páginas de la estantería (son pocas y personales). Es necesario
    // para ordenar y enriquecer la estantería completa, ya que el .json ignora ?sort=.
    LaunchedEffect(hasMorePages, isPaginating, isLoading, isNetworkRefreshed, currentPage) {
        // El tope es una red de seguridad, no un límite pensado: con diez o quince libros por
        // página son miles, muy por encima de cualquier estantería, y evita que una respuesta
        // rara de la instancia vuelva a dejar la app pidiendo páginas sin parar.
        if (hasMorePages && !isPaginating && !isLoading && isNetworkRefreshed && currentPage < 200) {
            currentPage++
        }
    }

    // Al guardar solo la primera página, la caché dejaba la estantería truncada: sin conexión
    // se veían diez libros y las estadísticas del perfil contaban de menos. Una vez recorridas
    // todas las páginas se persiste la lista completa y, si se venía mostrando la cacheada,
    // se cambia por la nueva de una sola vez, sin encogimientos intermedios.
    // Un refresco interrumpido a medias no toca nada: mejor la lista de antes, entera, que
    // una nueva a trozos, tanto en pantalla como en disco.
    LaunchedEffect(incoming, hasMorePages, isNetworkRefreshed, refreshFailed) {
        if (!hasMorePages && isNetworkRefreshed && !refreshFailed) {
            // La pantalla se cambia siempre, también si la estantería ha quedado vacía;
            // si no, vaciarla desde la web dejaría los libros de antes ahí para siempre.
            books = incoming
            keepingCache = false
            // La caché, en cambio, no se pisa con una lista vacía: una respuesta rara
            // borraría la estantería entera y con ella las estadísticas del perfil.
            if (incoming.isNotEmpty()) dataCache.saveShelfBooks(shelf.slug, incoming)
        }
    }

    // Carga inicial de la caché de enriquecimiento (autor, valoración, fechas por libro).
    LaunchedEffect(Unit) {
        enrichment = dataCache.loadEnrichment()
    }

    // Salto al libro que se ha pulsado en la búsqueda: se desplaza hasta él y se resalta
    // un momento para que se vea dónde ha caído dentro de la estantería.
    LaunchedEffect(highlightBookId, displayedBooks, isLoading, hasMorePages, displayMode) {
        val targetId = highlightBookId ?: return@LaunchedEffect
        val index = displayedBooks.indexOfFirst { it.id == targetId }
        if (index < 0) {
            // Puede que la estantería aún esté cargando; solo nos rendimos al terminar.
            if (!isLoading && !hasMorePages) onHighlightConsumed()
            return@LaunchedEffect
        }
        // Delante de los libros hay elementos propios de la lista que desplazan los índices.
        val leadingItems = (if (isLoadingDetails) 1 else 0) + (if (shelf.slug == "reading") 1 else 0)
        val position = (index + leadingItems).coerceAtLeast(0)

        // La estantería sigue trayendo páginas detrás y cada una recompone la lista, así que
        // el libro cambia de posición varias veces. Solo el primer viaje se anima, para que se
        // vea adónde lleva el salto; los reajustes posteriores son instantáneos y el libro se
        // queda quieto mientras la lista crece bajo él. Animarlos también hacía que la pantalla
        // subiese y bajase buscando el libro hasta que terminaba la paginación.
        if (scrolledToTarget != targetId) {
            if (displayMode == ShelfDisplayMode.GRID) {
                gridState.animateScrollToItem(position)
            } else {
                listState.animateScrollToItem(position)
            }
            scrolledToTarget = targetId
            highlightedBookId = targetId
        } else {
            if (displayMode == ShelfDisplayMode.GRID) {
                gridState.scrollToItem(position)
            } else {
                listState.scrollToItem(position)
            }
        }

        if (!isLoading && !hasMorePages) onHighlightConsumed()
    }

    // Cuántas filas van por delante de los libros; hay que contarlas para traducir entre
    // «el libro tal» y «la fila tal».
    val leadingRows = (if (isLoadingDetails) 1 else 0) + (if (shelf.slug == "reading") 1 else 0)

    // De vuelta al sitio. Se espera a que el libro que estaba arriba esté de verdad en la
    // lista: mientras no haya llegado su página no se toca nada, en vez de saltar a lo que
    // haya y darlo por bueno.
    LaunchedEffect(visibleBooks, leadingRows, highlightBookId, displayMode) {
        if (scrollRestored) return@LaunchedEffect
        // Viniendo de un libro concreto —de la búsqueda o del perfil— ese salto es lo que se
        // ha pedido, y reponer la posición de antes se lo llevaría por delante.
        if (highlightBookId != null) {
            scrollRestored = true
            return@LaunchedEffect
        }
        val wanted = savedTopBookId
        if (wanted == null) {
            scrollRestored = true
            return@LaunchedEffect
        }
        val index = visibleBooks.indexOfFirst { it.id == wanted }
        if (index < 0) return@LaunchedEffect
        val targetPos = index + leadingRows
        if (displayMode == ShelfDisplayMode.GRID) {
            gridState.scrollToItem(targetPos, savedScrollOffset)
        } else {
            listState.scrollToItem(targetPos, savedScrollOffset)
        }
        scrollRestored = true
    }

    // Y mientras se lee, apuntar dónde se va. El efecto se rehace cuando cambian los libros o
    // las filas de encima, que es justo cuando la cuenta de filas dejaría de valer.
    LaunchedEffect(visibleBooks, leadingRows, scrollRestored, displayMode) {
        if (!scrollRestored) return@LaunchedEffect
        if (displayMode == ShelfDisplayMode.GRID) {
            androidx.compose.runtime.snapshotFlow {
                gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
            }.collect { (row, offset) ->
                visibleBooks.getOrNull(row - leadingRows)?.id?.let {
                    savedTopBookId = it
                    savedScrollOffset = offset
                }
            }
        } else {
            androidx.compose.runtime.snapshotFlow {
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            }.collect { (row, offset) ->
                visibleBooks.getOrNull(row - leadingRows)?.id?.let {
                    savedTopBookId = it
                    savedScrollOffset = offset
                }
            }
        }
    }

    // El resaltado se apaga en su propio efecto: descartar el objetivo cambia la clave del
    // efecto anterior y lo cancela, así que una espera puesta allí no llegaría a terminar.
    // Se mantiene mientras siguen llegando páginas y la cuenta atrás empieza al asentarse,
    // para que no se apague justo cuando la lista todavía se está recolocando.
    LaunchedEffect(highlightedBookId, isLoading, hasMorePages) {
        if (highlightedBookId != null && !isLoading && !hasMorePages) {
            kotlinx.coroutines.delay(2500)
            highlightedBookId = null
        }
    }

    // Primera vez (o resincronizado): una vez cargada TODA la estantería, se obtienen los
    // datos que faltan libro a libro, de forma secuencial y suave, mostrando una barra de
    // progreso. Al terminar queda todo cacheado y las siguientes aperturas son inmediatas.
    LaunchedEffect(books, hasMorePages, resyncTrigger) {
        if (books.isEmpty() || hasMorePages) return@LaunchedEffect
        // El candado, y no la bandera de la barra de progreso, es lo que impide que dos
        // recorridos se pisen. Mirar la bandera dejaba la estantería a medio rellenar: abrir un
        // libro nada más entrar la levanta para su propio refresco, y el recorrido que iba a
        // empezar se daba media vuelta y no volvía; lo mismo al pedir «actualizar datos»
        // mientras uno estaba en marcha, que además cancelaba el que había. Ahora el segundo
        // espera al primero, y como se recuenta lo que falta al entrar, no rehace su trabajo.
        enrichLock.withLock {
            val ids = books.mapNotNull { it.id }
            val snapshot = enrichment
            // Faltan las que nunca se leyeron y las que se guardaron con un formato anterior
            // (les faltarían campos nuevos, p. ej. los identificadores de la estantería).
            val missing = ids.filter {
                val cached = snapshot[it]
                cached == null || cached.schemaVersion != BookWyrmScraper.ENRICHMENT_SCHEMA_VERSION
            }
            if (missing.isEmpty()) return@withLock

            isEnriching = true
            enrichDone = 0
            enrichTotal = missing.size
            val working = snapshot.toMutableMap()
            try {
                for (id in missing) {
                    val enriched = BookWyrmScraper.scrapeBookEnrichment(api, id)
                    if (enriched != null) {
                        working[id] = enriched
                        enrichment = working.toMap()
                        // Se guarda libro a libro y no el mapa entero: la ficha también escribe en
                        // esta caché mientras el resincronizado avanza, y volcar aquí una copia
                        // hecha antes borraría lo que acabase de apuntar. De paso, lo ya leído
                        // queda guardado aunque se salga a mitad.
                        dataCache.mergeEnrichment(enriched)
                    }
                    enrichDone++
                    kotlinx.coroutines.delay(250)
                }
            } finally {
                isEnriching = false
            }
        }
    }

    // «Volver» deshace un paso cada vez: de una serie a la lista de series, de ahí a la
    // estantería, y solo entonces se sale a la lista de estanterías.
    val goBack: () -> Unit = {
        when {
            activeFilter != null -> activeFilter = null
            openSeriesUrl != null -> openSeriesUrl = null
            openAuthorKey != null -> openAuthorKey = null
            showSeriesList -> showSeriesList = false
            showAuthorList -> showAuthorList = false
            else -> onBack()
        }
    }

    // El botón de atrás del móvil deshace exactamente los mismos pasos que el de la pantalla.
    // Ya en la lista de estanterías esta pantalla no existe, así que el toque le llega a quien
    // lo atiende desde fuera y es entonces cuando se pregunta si se quiere salir de la app.
    androidx.activity.compose.BackHandler(enabled = backEnabled) { goBack() }

    Column(modifier = Modifier.fillMaxSize()) {
        // El título va en su propia línea, encima de los botones: en la misma fila competía por
        // el ancho con «Volver» y los iconos y, en pantallas estrechas o con letra grande,
        // acababa partido letra a letra en vertical.
        run {
            // El recorte dice cuál es, para que se sepa qué se está viendo: el año, la nota,
            // el idioma o el formato que se tocó en el perfil.
            val filterTitle = activeFilter?.let { f ->
                when (f) {
                    is com.ferlagod.rocinante.utils.ShelfFilter.Year -> f.year.toString()
                    is com.ferlagod.rocinante.utils.ShelfFilter.Month -> {
                        val monthName = java.time.Month.of(f.month).getDisplayName(
                            java.time.format.TextStyle.SHORT,
                            java.util.Locale.getDefault()
                        ).replaceFirstChar { it.uppercase() }
                        "$monthName ${f.year}"
                    }
                    is com.ferlagod.rocinante.utils.ShelfFilter.Rating ->
                        stringResource(R.string.shelf_filter_rating, formatStars(f.stars))
                    is com.ferlagod.rocinante.utils.ShelfFilter.Language -> f.label
                    is com.ferlagod.rocinante.utils.ShelfFilter.Format ->
                        com.ferlagod.rocinante.ui.components.formatLabel(f.name)
                }
            }
            val headerTitle = when {
                filterTitle != null -> filterTitle
                openSeriesUrl != null ->
                    seriesGroups.firstOrNull { it.url == openSeriesUrl }?.name ?: shelf.title
                openAuthorKey != null ->
                    authorGroups.firstOrNull { it.key == openAuthorKey }?.name ?: shelf.title
                showSeriesList -> stringResource(R.string.series_title)
                showAuthorList -> stringResource(R.string.authors_title)
                else -> shelf.title
            }
            // El nombre va en la barra de arriba de la app, con la flecha de volver, como en
            // cualquier pantalla de detalle; antes la barra seguía diciendo «Mis libros» y
            // aquí había un título más y un botón «Volver».
            val currentGoBack by rememberUpdatedState(goBack)
            LaunchedEffect(headerTitle) {
                onHeaderChange(ShelfHeader(headerTitle) { currentGoBack() })
            }
            DisposableEffect(Unit) {
                onDispose { onHeaderChange(null) }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Cuántos hay en lo que se está viendo: la estantería, la serie, el autor o el
            // recorte. En las listas de series y autores, cuántos de ellos.
            val shownCount = when {
                showSeriesList && openSeriesUrl == null -> seriesGroups.size
                showAuthorList && openAuthorKey == null -> authorGroups.size
                else -> visibleBooks.size
            }
            if (books.isNotEmpty()) {
                Text(
                    text = if (showSeriesList && openSeriesUrl == null || showAuthorList && openAuthorKey == null) {
                        shownCount.toString()
                    } else {
                        pluralStringResource(R.plurals.series_books_count, shownCount, shownCount)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            // Agrupar por series: solo en «Leídos», y solo mientras se esté viendo la
            // estantería entera. Dentro de una serie el orden lo da su numeración.
            if (shelf.slug == "read" && !showSeriesList && !showAuthorList) {
                IconButton(onClick = { showSeriesList = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                        contentDescription = stringResource(R.string.series_title)
                    )
                }
                // Agrupar por autor, al lado de las series y con las mismas reglas.
                IconButton(onClick = { showAuthorList = true }) {
                    Icon(
                        imageVector = Icons.Filled.People,
                        contentDescription = stringResource(R.string.authors_title)
                    )
                }
            }
            // Alternar entre vista de lista y cuadrícula de portadas: disponible siempre que
            // se muestren libros (en la estantería, dentro de una serie o dentro de un autor).
            if (!showSeriesList && (!showAuthorList || openAuthorKey != null)) {
                IconButton(onClick = {
                    val newMode = if (displayMode == ShelfDisplayMode.LIST) ShelfDisplayMode.GRID else ShelfDisplayMode.LIST
                    displayMode = newMode
                    onDisplayModeChanged(shelf.slug, newMode.name)
                }) {
                    Icon(
                        imageVector = if (displayMode == ShelfDisplayMode.LIST) {
                            Icons.Filled.GridView
                        } else {
                            Icons.AutoMirrored.Filled.ViewList
                        },
                        contentDescription = stringResource(
                            if (displayMode == ShelfDisplayMode.LIST) R.string.shelf_view_grid else R.string.shelf_view_list
                        )
                    )
                }
            }
            // Recorte por año de lectura, en «Leídos» y con la estantería entera a la vista. El
            // año sale de la fecha de fin que guarda BookWyrm, no de cuándo se archivó el libro.
            // Es el mismo recorte que abre la gráfica por años del perfil.
            if (shelf.slug == "read" && !showSeriesList && !showAuthorList &&
                (activeFilter == null || activeFilter is com.ferlagod.rocinante.utils.ShelfFilter.Year)
            ) {
                val finishedYears = remember(books, enrichment) {
                    com.ferlagod.rocinante.utils.ShelfFiltering.availableFinishedYears(books, enrichment)
                }
                if (finishedYears.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { yearMenuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Filled.FilterList,
                                contentDescription = stringResource(R.string.shelf_filter_year),
                                tint = if (activeFilter != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    LocalContentColor.current
                                }
                            )
                        }
                        DropdownMenu(
                            expanded = yearMenuExpanded,
                            onDismissRequest = { yearMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.shelf_filter_all_years)) },
                                trailingIcon = { if (activeFilter == null) Icon(Icons.Default.Check, contentDescription = null) },
                                onClick = {
                                    activeFilter = null
                                    yearMenuExpanded = false
                                }
                            )
                            finishedYears.forEach { year ->
                                val selected = (activeFilter as? com.ferlagod.rocinante.utils.ShelfFilter.Year)?.year == year
                                DropdownMenuItem(
                                    text = { Text(year.toString()) },
                                    trailingIcon = { if (selected) Icon(Icons.Default.Check, contentDescription = null) },
                                    onClick = {
                                        activeFilter = com.ferlagod.rocinante.utils.ShelfFilter.Year(year)
                                        yearMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
            Box {
                // En la lista de autores no hay nada que ordenar; dentro de un autor sí, y es la
                // misma ordenación de la estantería. Dentro de una serie no, porque allí el
                // orden es el de lectura.
                if (!showSeriesList && (!showAuthorList || openAuthorKey != null)) {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = stringResource(R.string.shelf_sort)
                        )
                    }
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.shelf_sort_default)) },
                        trailingIcon = { if (sortMode == ShelfSortMode.DEFAULT) Icon(Icons.Default.Check, contentDescription = null) },
                        onClick = { sortMode = ShelfSortMode.DEFAULT
                            sortMenuExpanded = false
                            onSortModeChanged(shelf.slug, ShelfSortMode.DEFAULT.name) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.shelf_sort_title_asc)) },
                        trailingIcon = { if (sortMode == ShelfSortMode.TITLE_ASC) Icon(Icons.Default.Check, contentDescription = null) },
                        onClick = { sortMode = ShelfSortMode.TITLE_ASC
                            sortMenuExpanded = false
                            onSortModeChanged(shelf.slug, ShelfSortMode.TITLE_ASC.name) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.shelf_sort_title_desc)) },
                        trailingIcon = { if (sortMode == ShelfSortMode.TITLE_DESC) Icon(Icons.Default.Check, contentDescription = null) },
                        onClick = { sortMode = ShelfSortMode.TITLE_DESC
                            sortMenuExpanded = false
                            onSortModeChanged(shelf.slug, ShelfSortMode.TITLE_DESC.name) }
                    )
                    if (shelf.slug == "read") {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.shelf_sort_finished_desc)) },
                            trailingIcon = { if (sortMode == ShelfSortMode.FINISHED_DESC) Icon(Icons.Default.Check, contentDescription = null) },
                            onClick = { sortMode = ShelfSortMode.FINISHED_DESC
                            sortMenuExpanded = false
                            onSortModeChanged(shelf.slug, ShelfSortMode.FINISHED_DESC.name) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.shelf_sort_finished_asc)) },
                            trailingIcon = { if (sortMode == ShelfSortMode.FINISHED_ASC) Icon(Icons.Default.Check, contentDescription = null) },
                            onClick = { sortMode = ShelfSortMode.FINISHED_ASC
                            sortMenuExpanded = false
                            onSortModeChanged(shelf.slug, ShelfSortMode.FINISHED_ASC.name) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.shelf_sort_started_desc)) },
                            trailingIcon = { if (sortMode == ShelfSortMode.STARTED_DESC) Icon(Icons.Default.Check, contentDescription = null) },
                            onClick = { sortMode = ShelfSortMode.STARTED_DESC
                            sortMenuExpanded = false
                            onSortModeChanged(shelf.slug, ShelfSortMode.STARTED_DESC.name) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.shelf_sort_started_asc)) },
                            trailingIcon = { if (sortMode == ShelfSortMode.STARTED_ASC) Icon(Icons.Default.Check, contentDescription = null) },
                            onClick = { sortMode = ShelfSortMode.STARTED_ASC
                            sortMenuExpanded = false
                            onSortModeChanged(shelf.slug, ShelfSortMode.STARTED_ASC.name) }
                        )
                    }
                    if (shelf.slug == "read" || shelf.slug == "reading") {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.shelf_sort_rating_desc)) },
                            trailingIcon = { if (sortMode == ShelfSortMode.RATING_DESC) Icon(Icons.Default.Check, contentDescription = null) },
                            onClick = { sortMode = ShelfSortMode.RATING_DESC
                            sortMenuExpanded = false
                            onSortModeChanged(shelf.slug, ShelfSortMode.RATING_DESC.name) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.shelf_sort_rating_asc)) },
                            trailingIcon = { if (sortMode == ShelfSortMode.RATING_ASC) Icon(Icons.Default.Check, contentDescription = null) },
                            onClick = { sortMode = ShelfSortMode.RATING_ASC
                            sortMenuExpanded = false
                            onSortModeChanged(shelf.slug, ShelfSortMode.RATING_ASC.name) }
                        )
                    }
                }
            }
            // «Actualizar datos» con su propio botón: no es una forma de ordenar, y escondido
            // en ese menú no se encontraba.
            IconButton(
                onClick = {
                    enrichment = emptyMap()
                    resyncTrigger++
                    onResync()
                    // «Actualizar datos» repasa todo, así que también las fichas de
                    // autor: se rehacen solas al abrir un libro.
                    coroutineScope.launch { dataCache.clearAuthors() }
                },
                enabled = !isEnriching
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.shelf_resync)
                )
            }
        }

        if (isEnriching && enrichTotal > 0) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(
                    text = stringResource(R.string.shelf_loading_data, enrichDone, enrichTotal),
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { if (enrichTotal > 0) enrichDone.toFloat() / enrichTotal else 0f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        val onBookClick: (ShelfBookItem) -> Unit = { book ->
            if (!isLoadingDetails) {
                val bookUrl = book.id
                if (!bookUrl.isNullOrEmpty()) {
                    if (settingsState.openLinksExternally) {
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(bookUrl))
                        context.startActivity(intent)
                    } else {
                        activeBookUrl = bookUrl
                        fallbackCoverUrl = book.cover?.url ?: ""
                        isLoadingDetails = true
                        errorMessage = null
                        detailsRequestId++
                        val requestId = detailsRequestId
                        coroutineScope.launch {
                            try {
                                com.ferlagod.rocinante.data.repository.BookPageLoader.load(
                                    api = api,
                                    cache = dataCache,
                                    cacheKey = bookUrl,
                                    resolveDetailsUrl = { BookWyrmUtils.ensureJsonUrl(bookUrl) },
                                    onDetails = { details, fromCache ->
                                        if (detailsRequestId != requestId) return@load
                                        selectedBookDetails = details
                                        isLoadingDetails = false
                                        if (fromCache) selectedBookReviews = emptyList()
                                    },
                                    onReviews = { reviews ->
                                        if (detailsRequestId == requestId) selectedBookReviews = reviews
                                    },
                                    onFailure = { e, hadCache ->
                                        if (!hadCache && detailsRequestId == requestId) {
                                            errorMessage = com.ferlagod.rocinante.utils.NetworkErrors.message(context, e)
                                        }
                                    }
                                )
                            } finally {
                                isLoadingDetails = false
                            }

                            val ownProgress = !isEnriching
                            if (ownProgress) {
                                isEnriching = true
                                enrichDone = 0
                                enrichTotal = 1
                            }
                            try {
                                BookWyrmScraper.scrapeBookEnrichment(api, bookUrl)?.let { enriched ->
                                    enrichment = enrichment.toMutableMap()
                                        .apply { put(bookUrl, enriched) }
                                    // Solo este libro: la caché ya se coordina sola con las
                                    // demás escrituras, y esperar a enrichLock dejaba este
                                    // guardado detrás de todo un resincronizado.
                                    dataCache.mergeEnrichment(enriched, bookUrl)
                                }
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                            } finally {
                                if (ownProgress) {
                                    enrichDone = 1
                                    isEnriching = false
                                }
                            }
                        }
                    }
                }
            }
        }

        // Un tropiezo puntual (la instancia va lenta, un libro que no abre) no debe llevarse
        // por delante la estantería que ya está en pantalla: el aviso se pone encima y los
        // libros siguen ahí. Solo cuando no hay nada que enseñar ocupa la pantalla entera.
        if (errorMessage != null && books.isNotEmpty()) {
            Text(
                text = errorMessage ?: "",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (errorMessage != null && books.isEmpty()) {
            Text(
                text = errorMessage ?: "",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp)
            )
        } else if (isLoading && currentPage == 1) {
            ShelfSkeletonLoader()
        } else if (books.isEmpty()) {
            // Una estantería vacía es justo donde se queda quien acaba de llegar: se le dice
            // por dónde se meten los libros, que el botón vive en la ficha y no aquí.
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Text(
                        text = stringResource(R.string.shelf_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.shelf_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            val isShowingBookList = !(showAuthorList && openAuthorKey == null) && !(showSeriesList && openSeriesUrl == null)

            if (isShowingBookList && displayMode == ShelfDisplayMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 100.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isLoadingDetails) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                        }
                    }

                    if (shelf.slug == "reading") {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            ReadingReminderCard(
                                reminderEnabled = settingsState.reminderEnabled,
                                reminderHour = settingsState.reminderHour,
                                reminderMinute = settingsState.reminderMinute,
                                onModifyTime = { showTimePicker = true },
                                onNavigateToSettings = onNavigateToSettings
                            )
                        }
                    }

                    items(
                        count = visibleBooks.size,
                        key = { index -> visibleBooks[index].id ?: index }
                    ) { index ->
                        val book = visibleBooks[index]
                        val isHighlighted = book.id != null && book.id == highlightedBookId
                        val isFavourite = book.id != null &&
                            BookWyrmScraper.canonicalBookUrl(book.id) in favouriteIds
                        val enrich = book.id?.let { enrichment[it] }
                        val readingFraction = book.id?.let { fractionByBook[it] }

                        ShelfBookGridCard(
                            book = book,
                            enrich = enrich,
                            isFavourite = isFavourite,
                            isHighlighted = isHighlighted,
                            readingFraction = readingFraction,
                            onClick = { onBookClick(book) }
                        )
                    }

                    if (openAuthorKey != null) {
                        openAuthorInfo?.let { author ->
                            item(key = "author-info", span = { GridItemSpan(maxLineSpan) }) {
                                com.ferlagod.rocinante.ui.components.AuthorInfoBlock(author) { url ->
                                    context.startActivity(
                                        android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(url)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isLoadingDetails) {
                        item {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                        }
                    }

                    if (shelf.slug == "reading") {
                        item {
                            ReadingReminderCard(
                                reminderEnabled = settingsState.reminderEnabled,
                                reminderHour = settingsState.reminderHour,
                                reminderMinute = settingsState.reminderMinute,
                                onModifyTime = { showTimePicker = true },
                                onNavigateToSettings = onNavigateToSettings
                            )
                        }
                    }

                if (showAuthorList && openAuthorKey == null) {
                    if (authorGroups.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.authors_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    items(
                        count = authorGroups.size,
                        key = { index -> authorGroups[index].key }
                    ) { index ->
                        val group = authorGroups[index]
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openAuthorKey = group.key }
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = group.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                CoverFan(group.books)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.series_books_count,
                                        group.books.size,
                                        group.books.size
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (showSeriesList && openSeriesUrl == null) {
                    if (seriesGroups.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.series_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    items(
                        count = seriesGroups.size,
                        key = { index -> seriesGroups[index].url }
                    ) { index ->
                        val group = seriesGroups[index]
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openSeriesUrl = group.url }
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = group.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                CoverFan(group.books)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.series_books_count,
                                        group.books.size,
                                        group.books.size
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                items(
                    count = visibleBooks.size,
                    key = { index -> visibleBooks[index].id ?: index }
                ) { index ->
                    val book = visibleBooks[index]
                    val isHighlighted = book.id != null && book.id == highlightedBookId

                    Card(
                        border = if (isHighlighted) {
                            androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        } else null,
                        colors = if (isHighlighted) {
                            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        } else CardDefaults.cardColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onBookClick(book) }
                    ) {
                        // Los días que faltan, si se han podido calcular. Se mira aquí arriba
                        // porque de ello depende cuánto aire lleva la fila por abajo: con la
                        // raya y la línea debajo, el margen de siempre las dejaba descolgadas.
                        val paceDays = book.id?.let { daysLeftByBook[it] }
                        Row(
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 16.dp,
                                bottom = if (paceDays != null) 8.dp else 16.dp
                            ),
                            verticalAlignment = Alignment.Top
                        ) {
                            val enrich = book.id?.let { enrichment[it] }
                            val lang = book.languages?.firstOrNull()
                            val flag = com.ferlagod.rocinante.utils.LanguageFlags.flagFor(lang)
                            val rating = enrich?.rating
                            val flagText = flag ?: lang?.takeIf { it.isNotBlank() }

                            val coverUrl = book.cover?.url
                            if (!coverUrl.isNullOrEmpty()) {
                                val isFavourite = book.id != null &&
                                    com.ferlagod.rocinante.data.api.BookWyrmScraper
                                        .canonicalBookUrl(book.id) in favouriteIds
                                Box {
                                    AsyncImage(
                                        model = coverUrl,
                                        contentDescription = stringResource(R.string.book_cover_desc),
                                        modifier = Modifier
                                            .width(70.dp)
                                            .height(105.dp)
                                            .clip(MaterialTheme.shapes.small),
                                        contentScale = ContentScale.Crop
                                    )
                                    if (isFavourite) {
                                        // Sobre la portada y no al lado: así se ve de un vistazo
                                        // cuáles son sin leer los títulos. Con su sombra debajo,
                                        // porque una portada puede ser de cualquier color y un
                                        // corazón claro sobre un fondo claro no se ve.
                                        Icon(
                                            imageVector = Icons.Filled.Favorite,
                                            contentDescription = stringResource(
                                                R.string.shelf_favourites_desc
                                            ),
                                            tint = Color.Black.copy(alpha = 0.35f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 5.dp, end = 4.dp)
                                                .size(18.dp)
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.Favorite,
                                            contentDescription = null,
                                            tint = com.ferlagod.rocinante.ui.theme.RocinanteColors.favourite,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 4.dp, end = 4.dp)
                                                .size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                // Título centrado en la parte superior.
                                Text(
                                    text = book.title ?: stringResource(R.string.book_no_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Subtítulo centrado justo bajo el título, algo más pequeño.
                                book.subtitle?.trim()?.takeIf { it.isNotEmpty() }?.let { subtitle ->
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                // Estrellas centradas, justo bajo el título.
                                if (rating != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        RatingStars(rating = rating)
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Autor (izquierda), con un pequeño icono de persona.
                                enrich?.authorName?.takeIf { it.isNotBlank() }?.let { author ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = author,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Nº de páginas seguido de la bandera del idioma.
                                val pagesFlag = buildList {
                                    book.pages?.let { add("📖 $it") }
                                    flagText?.let { add(it) }
                                }.joinToString("  ")
                                if (pagesFlag.isNotEmpty()) {
                                    Text(
                                        text = pagesFlag,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Fecha (fin de lectura en "read", inicio en "reading").
                                val rawDate = when (shelf.slug) {
                                    "read" -> enrich?.finished
                                    "reading" -> enrich?.started
                                    else -> null
                                }
                                formatDisplayDate(rawDate)?.let { dateStr ->
                                    // En "read", si hay fecha de inicio y de fin, añadimos "(N días)".
                                    val days = if (shelf.slug == "read") {
                                        readingDays(enrich?.started, enrich?.finished)
                                    } else null
                                    val dateText = if (days != null) {
                                        "📅 $dateStr (${pluralStringResource(R.plurals.reading_days, days, days)})"
                                    } else {
                                        "📅 $dateStr"
                                    }
                                    Text(
                                        text = dateText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Serie del libro y qué número hace en ella. Solo consta si
                                // alguien la ha atado en la instancia; mientras no, no hay línea.
                                enrich?.seriesName?.takeIf { it.isNotBlank() }?.let { seriesName ->
                                    val position = enrich.seriesPosition
                                    Text(
                                        text = if (position != null) {
                                            "📚 " + stringResource(
                                                R.string.series_book_of, seriesName, position
                                            )
                                        } else {
                                            "📚 $seriesName"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Al ritmo que se lleva, centrado sobre la barra y pegado a ella: las
                        // dos cuentan lo mismo —lo que se lleva y lo que queda—, así que se
                        // leen de un vistazo. El aire de encima lo pone el margen de la fila.
                        paceDays?.let { days ->
                            // Una raya tenue para separarla de los datos del libro: lo de
                            // arriba es lo que el libro es, y esto de aquí es cómo va la
                            // lectura. Sale con la línea, no antes: sin ella no separa nada.
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                            Text(
                                text = "⏳ " + pluralStringResource(
                                    R.plurals.book_days_left, days, days
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(top = 8.dp, bottom = 6.dp)
                            )
                        }

                        // Lo leído, en el borde mismo de la tarjeta: va fuera del margen del
                        // contenido a propósito, para que llegue de lado a lado y la esquina
                        // redonda de la tarjeta la recorte. Hecha con dos cajas y no con la
                        // barra de Material porque esa deja un hueco y las puntas redondeadas,
                        // y aquí lo que se quiere es una línea entera pegada al borde.
                        book.id?.let { fractionByBook[it] }?.let { fraction ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction.toFloat().coerceIn(0f, 1f))
                                        .fillMaxHeight()
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }
                // La ficha del autor va al final de sus libros, y va aquí y no en la lista de
                // arriba para que la ordenación no la mueva: se ordenan los libros, y esto
                // queda detrás de todos ellos.
                if (openAuthorKey != null) {
                    openAuthorInfo?.let { author ->
                        item(key = "author-info") {
                            com.ferlagod.rocinante.ui.components.AuthorInfoBlock(author) { url ->
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(url)
                                    )
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

    selectedBookDetails?.let { details ->
        com.ferlagod.rocinante.ui.components.BookDetailsDialog(
            bookDetails = details,
            reviews = selectedBookReviews,
            activeBookKey = activeBookUrl,
            fallbackCoverUrl = fallbackCoverUrl,
            currentShelf = shelf.slug,
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            onDismiss = {
                // Cerrar cuenta como apertura nueva: si la petición sigue viva, lo que traiga
                // ya no vuelve a abrir la ficha en la cara de quien la acaba de cerrar.
                detailsRequestId++
                selectedBookDetails = null
                selectedBookReviews = emptyList()
            },
            onShelved = { refreshTrigger++ },
            // Quitado de la estantería: se saca de la lista en el acto, tanto de la que se ve
            // como de la que se está recomponiendo por detrás, sin releer la estantería entera.
            onRemovedFromShelf = { removedId ->
                books = books.filterNot { it.id == removedId }
                incoming = incoming.filterNot { it.id == removedId }
            },
            // Anotado un progreso nuevo, la barra y los días de la tarjeta de detrás se
            // rehacen aquí mismo con el valor que acaba de mandarse. Las páginas del libro y
            // la fecha de inicio ya están en pantalla, así que no hace falta volver a
            // preguntarle nada a la instancia: es la misma cuenta con un número nuevo.
            onProgressUpdated = { progress ->
                val id = activeBookUrl
                val pages = books.firstOrNull { it.id == id }?.pages
                val fraction = com.ferlagod.rocinante.utils.ReadingPace.fractionRead(
                    progress = progress.progress,
                    isPercent = progress.mode == "PCT",
                    totalPages = pages
                )
                val updatedFractions = fractionByBook.toMutableMap().apply {
                    if (fraction != null) put(id, fraction) else remove(id)
                }
                fractionByBook = updatedFractions
                // También a disco: si no, al volver a entrar se pintaría el progreso viejo.
                coroutineScope.launch { dataCache.saveReadingFractions(updatedFractions) }
                // Los días se rehacen solos: cambiar la fracción despierta a quien los cuenta.
            },
            // Estrellas al instante: pasamos lo que ya tenemos cacheado de la estantería.
            initialEnrichment = enrichment[activeBookUrl],
            // La caché de enriquecimiento no se vuelve a leer una vez guardada, así que lo
            // que la ficha lea de la web (p. ej. unas fechas de lectura recién cambiadas)
            // se guarda aquí para que la estantería lo enseñe sin esperar a un resincronizado.
            onEnrichmentUpdated = { fresh ->
                val updated = enrichment.toMutableMap().apply { put(activeBookUrl, fresh) }
                enrichment = updated
                // Se guarda solo este libro y no el mapa entero de la pantalla, que puede ser
                // de antes de lo que otra parte de la app haya escrito mientras tanto.
                coroutineScope.launch { dataCache.mergeEnrichment(fresh, activeBookUrl) }
            }
        )
    }

    if (showTimePicker) {
        ReminderTimeDialog(
            initialHour = settingsState.reminderHour,
            initialMinute = settingsState.reminderMinute,
            onConfirm = { hour, minute ->
                coroutineScope.launch {
                    settingsPreferences.setReminderTime(hour, minute)
                    com.ferlagod.rocinante.workers.ReminderManager.schedule(context, hour, minute)
                }
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false }
        )
    }
}

/**
 * Diálogo para seleccionar a qué hora y minuto se debe lanzar el recordatorio diario de lectura.
 *
 * @param initialHour Hora inicial a mostrar (formato 24h).
 * @param initialMinute Minuto inicial a mostrar.
 * @param onDismiss Callback ejecutado al cancelar el diálogo.
 * @param onConfirm Callback ejecutado al confirmar la selección, devuelve la hora y minuto elegidos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderTimeDialog(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute, is24Hour = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                Text(stringResource(R.string.settings_logout_confirm_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_logout_cancel))
            }
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.reminder_dialog_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 16.dp))
                TimePicker(state = state)
            }
        }
    )
}

/**
 * Tarjeta de recordatorio diario de lectura para la estantería «Leyendo».
 *
 * Muestra el estado del aviso configurado (hora y minuto) y permite modificarlo o ir a
 * ajustes. Se muestra a ancho completo tanto en la lista habitual como en la cuadrícula.
 *
 * @param reminderEnabled Si el recordatorio diario está activo.
 * @param reminderHour Hora del día programada (0-23).
 * @param reminderMinute Minuto del recordatorio (0-59).
 * @param onModifyTime Acción para abrir el selector horario.
 * @param onNavigateToSettings Acción para ir a la pantalla de ajustes de la app.
 */
@Composable
private fun ReadingReminderCard(
    reminderEnabled: Boolean,
    reminderHour: Int,
    reminderMinute: Int,
    onModifyTime: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.reminder_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (reminderEnabled) {
                Text(
                    text = stringResource(
                        R.string.reminder_active_at,
                        String.format("%02d:%02d", reminderHour, reminderMinute)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onModifyTime) {
                    Text(stringResource(R.string.reminder_modify_time))
                }
            } else {
                Text(
                    text = stringResource(R.string.reminder_inactive_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onNavigateToSettings) {
                    Text(stringResource(R.string.reminder_go_to_settings))
                }
            }
        }
    }
}

/**
 * Portada de libro para la cuadrícula de la estantería.
 *
 * Mantiene la proporción clásica de libro físico (2:3) y da prioridad visual a la cubierta:
 * - Si no hay imagen en el servidor, dibuja una cubierta simulada con degradado, icono y texto.
 * - Los favoritos llevan el corazón rojo en la esquina superior derecha, con sombra oscura para
 *   no perder contraste sobre portadas claras.
 * - Si el libro tiene valoración en estrellas, se enseña una pequeña pastilla translúcida con la nota
 *   abajo a la izquierda.
 * - En libros que se están leyendo, una fina barra en la base indica la fracción completada.
 *
 * @param book Metadatos básicos del libro devueltos por la instancia.
 * @param enrich Datos enriquecidos de la obra (autor, puntuación personal, etc.).
 * @param isFavourite Si el libro pertenece a la estantería marcada como favoritos.
 * @param isHighlighted Si el libro debe mostrarse con borde resaltado (p. ej. tras una búsqueda).
 * @param readingFraction Fracción leída (0.0 a 1.0) para libros en «Leyendo», o null.
 * @param onClick Acción al pulsar sobre el libro (abrir su ficha o navegador).
 */
@Composable
private fun ShelfBookGridCard(
    book: ShelfBookItem,
    enrich: com.ferlagod.rocinante.data.model.BookEnrichment?,
    isFavourite: Boolean,
    isHighlighted: Boolean,
    readingFraction: Double?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rating = enrich?.rating
    val coverUrl = book.cover?.url

    Card(
        shape = RoundedCornerShape(8.dp),
        border = if (isHighlighted) {
            androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        },
        elevation = CardDefaults.cardElevation(
            defaultElevation = 2.dp,
            pressedElevation = 4.dp
        ),
        colors = if (isHighlighted) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        },
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!coverUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = book.title ?: stringResource(R.string.book_cover_desc),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                // Portada sustituta tipo encuadernación cuando no hay imagen disponible
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                        .padding(8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .size(24.dp)
                    )
                    Text(
                        text = book.title ?: stringResource(R.string.book_no_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val author = enrich?.authorName?.takeIf { it.isNotBlank() }
                    if (author != null) {
                        Text(
                            text = author,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(modifier = Modifier.height(1.dp))
                    }
                }
            }

            // Indicador de favorito en la esquina superior derecha
            if (isFavourite) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = stringResource(R.string.shelf_favourites_desc),
                    tint = Color.Black.copy(alpha = 0.4f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 5.dp)
                        .size(18.dp)
                )
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = com.ferlagod.rocinante.ui.theme.RocinanteColors.favourite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 5.dp, end = 5.dp)
                        .size(18.dp)
                )
            }

            // Insignia de valoración (rating) en la esquina inferior izquierda
            if (rating != null && rating > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 5.dp, bottom = if (readingFraction != null && readingFraction > 0.0) 8.dp else 5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = com.ferlagod.rocinante.ui.theme.DarkExtendedColors.star,
                            modifier = Modifier.size(12.dp)
                        )
                        // Con el separador decimal del idioma («4,5»), como en la lista.
                        Text(
                            text = formatStars(rating),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            // Barra de progreso de lectura (para libros en curso)
            if (readingFraction != null && readingFraction > 0.0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(readingFraction.toFloat().coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

/**
 * Animación de esqueleto (Skeleton Loader) para la lista de estanterías, mostrada mientras se cargan los datos.
 */
@Composable
fun ShelfSkeletonLoader() {
    val infiniteTransition = rememberInfiniteTransition()
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(6) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(70.dp)
                            .height(100.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(LocalContentColor.current.copy(alpha = alpha))
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .height(20.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(LocalContentColor.current.copy(alpha = alpha))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.6f)
                                .height(16.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(LocalContentColor.current.copy(alpha = alpha))
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row {
                            Box(
                                modifier = Modifier
                                    .width(60.dp)
                                    .height(24.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(LocalContentColor.current.copy(alpha = alpha))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .width(80.dp)
                                    .height(24.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(LocalContentColor.current.copy(alpha = alpha))
                            )
                        }
                    }
                }
            }
        }
    }
}