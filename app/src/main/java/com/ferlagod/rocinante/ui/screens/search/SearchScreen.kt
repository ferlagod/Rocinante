@file:android.annotation.SuppressLint("LocalContextGetResourceValueCall")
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
package com.ferlagod.rocinante.ui.screens.search
import com.ferlagod.rocinante.data.model.*


import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ferlagod.rocinante.R
import com.ferlagod.rocinante.data.model.ActivityPubActivity
import com.ferlagod.rocinante.data.model.BookSearchResult
import com.ferlagod.rocinante.data.api.BookWyrmApi
import com.ferlagod.rocinante.data.model.BookWyrmBookDetails
import com.ferlagod.rocinante.data.api.NetworkClient
import com.ferlagod.rocinante.data.api.BookWyrmScraper
import com.ferlagod.rocinante.utils.BookWyrmUtils
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch

/**
 * Pantalla interactiva que permite a los usuarios buscar obras en su instancia de BookWyrm,
 * facilitando tanto la búsqueda por texto convencional como mediante escáner de códigos de barras (ISBN).
 *
 * @param instanceUrl Dirección del servidor (instancia) a consultar de forma prioritaria.
 * @param cookie Credencial de sesión para autenticar búsquedas.
 * @param api Cliente de red pre-configurado opcional.
 * @param modifier Modificador de diseño para ajustar la disposición.
 */
enum class SearchMode { BOOKS, USERS }

/** Tope de libros propios que se listan, para no sepultar los resultados de la instancia. */
private const val MAX_LOCAL_RESULTS = 25

/**
 * Pantalla principal de búsqueda, permite buscar libros y usuarios en la instancia local
 * o en el ecosistema federado mediante el cliente de BookWyrm.
 *
 * @param instanceUrl URL base de la instancia.
 * @param cookie Cookie de sesión autenticada.
 * @param api Cliente API para peticiones a BookWyrm.
 * @param modifier Modificador visual para el layout.
 * @param onOpenInShelf Se invoca con (estantería, id del libro) al pulsar un resultado propio,
 *        para saltar a ese libro dentro de «Mis libros».
 */
@Composable
fun SearchScreen(
    instanceUrl: String,
    cookie: String,
    api: BookWyrmApi? = null,
    modifier: Modifier = Modifier,
    onOpenInShelf: (String, String) -> Unit = { _, _ -> },
    // Si esta es la pestaña que se está viendo. El carrusel mantiene compuestas también las de
    // al lado, y solo la visible debe quedarse con el botón de atrás del móvil.
    isActive: Boolean = true,
    // Sube cuando el feed vacío manda a buscar gente: la búsqueda se pone en «usuarios».
    openUserSearchKey: Int = 0
) {
    val resolvedApi = remember(instanceUrl, cookie) {
        api ?: NetworkClient.createAuthenticatedApi(instanceUrl, cookie)
    }
    val context = LocalContext.current
    // rememberSaveable: la consulta y los resultados sobreviven a cambios de
    // configuración (rotar la pantalla), que recrean la Activity y borrarían el
    // estado de un simple remember. Antes, rotar tras escanear vaciaba el campo de
    // búsqueda y la lista de libros.
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResults by rememberSaveable { mutableStateOf<List<BookSearchResult>>(emptyList()) }
    var userSearchResults by rememberSaveable { mutableStateOf<List<com.ferlagod.rocinante.data.model.SuggestedUser>>(emptyList()) }
    var searchMode by rememberSaveable { mutableStateOf(SearchMode.BOOKS) }
    LaunchedEffect(openUserSearchKey) {
        if (openUserSearchKey > 0) searchMode = SearchMode.USERS
    }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var isLoadingDetails by remember { mutableStateOf(false) }

    var selectedSuggestedUser by remember { mutableStateOf<com.ferlagod.rocinante.data.model.SuggestedUser?>(null) }
    var selectedUserProfile by remember { mutableStateOf<com.ferlagod.rocinante.data.model.BookWyrmProfile?>(null) }

    val keyboardController = LocalSoftwareKeyboardController.current

    var selectedBookDetails by remember { mutableStateOf<BookWyrmBookDetails?>(null) }
    var selectedBookReviews by remember { mutableStateOf<List<ActivityPubActivity>>(emptyList()) }
    var activeBookKey by remember { mutableStateOf("") }
    var selectedBookEnrichment by remember {
        mutableStateOf<com.ferlagod.rocinante.data.model.BookEnrichment?>(null)
    }

    val coroutineScope = rememberCoroutineScope()

    // Catálogos externos (Open Library, Inventaire, otras instancias...). Van aparte porque la
    // instancia los consulta en ese momento y puede tardar varios segundos: lo local se enseña
    // ya y esto se añade debajo cuando llega.
    var isLoadingRemote by remember { mutableStateOf(false) }

    // Paginación de los resultados de la instancia: BookWyrm los da de 15 en 15. Se guarda la
    // búsqueda que los dio, por si se cambia el texto antes de pedir más.
    var lastBookQuery by rememberSaveable { mutableStateOf("") }
    var bookPage by rememberSaveable { mutableStateOf(1) }
    var hasMoreBooks by rememberSaveable { mutableStateOf(false) }
    var isLoadingMoreBooks by remember { mutableStateOf(false) }

    val loadMoreBooks: () -> Unit = {
        if (hasMoreBooks && !isLoadingMoreBooks && lastBookQuery.isNotBlank()) {
            isLoadingMoreBooks = true
            val query = lastBookQuery
            coroutineScope.launch {
                try {
                    val repo = com.ferlagod.rocinante.data.repository.SearchRepository(resolvedApi)
                    val next = repo.searchBooksPage(query, instanceUrl, page = bookPage + 1)
                    val local = next.results.filter { !it.isRemote }
                    if (query == lastBookQuery) {
                        val before = searchResults.size
                        searchResults = (searchResults + local).distinctBy { it.key }
                        bookPage += 1
                        // Una página que no trae nada nuevo es la última, venga o no el enlace.
                        hasMoreBooks = next.hasNextPage && searchResults.size > before
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    errorMessage = com.ferlagod.rocinante.utils.NetworkErrors.message(context, e)
                } finally {
                    isLoadingMoreBooks = false
                }
            }
        }
    }
    var remoteJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var remoteSearchSeq by remember { mutableStateOf(0) }

    val cancelRemoteSearch: () -> Unit = {
        remoteJob?.cancel()
        remoteJob = null
        remoteSearchSeq++
        isLoadingRemote = false
    }

    // Idioma de la aplicación, para que Inventaire compare con las etiquetas en ese idioma.
    val appLanguage = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language

    // Si la instancia no tenía nada propio ya habrá consultado los catálogos por su cuenta y
    // los resultados remotos vienen en la primera respuesta: entonces no hace falta repetir.
    //
    // Inventaire se consulta además directamente, siempre: la instancia puede no tenerlo activo,
    // cortar la consulta por tiempo o buscar con las etiquetas en inglés, y entonces un libro que
    // sí está en Inventaire (en italiano, por ejemplo) no aparecía por ningún lado.
    val searchRemoteIfNeeded: (String, List<BookSearchResult>) -> Unit = { query, firstResults ->
        cancelRemoteSearch()
        val seq = remoteSearchSeq
        isLoadingRemote = true
        remoteJob = coroutineScope.launch {
            val addResults: (List<BookSearchResult>) -> Unit = { found ->
                if (seq == remoteSearchSeq && found.isNotEmpty()) {
                    searchResults = (searchResults + found).distinctBy { it.key }
                    if (errorMessage == context.getString(R.string.search_books_empty)) errorMessage = null
                }
            }
            try {
                kotlinx.coroutines.coroutineScope {
                    if (firstResults.isNotEmpty() && firstResults.none { it.isRemote }) {
                        launch {
                            val repo = com.ferlagod.rocinante.data.repository.SearchRepository(resolvedApi)
                            addResults(repo.searchBooksScraped(query, instanceUrl, remote = true).filter { it.isRemote })
                        }
                    }
                    launch {
                        val inventaire = com.ferlagod.rocinante.data.api.InventaireClient
                        addResults(
                            if (com.ferlagod.rocinante.utils.IsbnUtils.isIsbn(query)) {
                                inventaire.searchByIsbn(com.ferlagod.rocinante.utils.IsbnUtils.normalize(query))
                            } else {
                                inventaire.searchWorks(query, appLanguage)
                            }
                        )
                    }
                }
            } finally {
                if (seq == remoteSearchSeq) isLoadingRemote = false
            }
        }
    }

    val performSearch: () -> Unit = {
        if (searchQuery.isNotBlank()) {
            cancelRemoteSearch()
            isSearching = true
            keyboardController?.hide()
            coroutineScope.launch {
                try {
                    val repo = com.ferlagod.rocinante.data.repository.SearchRepository(resolvedApi)
                    if (searchMode == SearchMode.BOOKS) {
                        val query = searchQuery
                        val firstPage = repo.searchBooksPage(query, instanceUrl)
                        searchResults = firstPage.results
                        lastBookQuery = query
                        bookPage = 1
                        hasMoreBooks = firstPage.hasNextPage
                        userSearchResults = emptyList()
                        errorMessage = null
                        if (searchResults.isEmpty()) {
                            errorMessage = context.getString(R.string.search_books_empty)
                        }
                        searchRemoteIfNeeded(query, searchResults)
                    } else {
                        userSearchResults = repo.searchUsersScraped(searchQuery, instanceUrl)
                        searchResults = emptyList()
                        errorMessage = null
                        if (userSearchResults.isEmpty()) {
                            errorMessage = context.getString(R.string.search_users_empty)
                        }
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    errorMessage = context.getString(R.string.search_error, e.message)
                } finally {
                    isSearching = false
                }
            }
        }
    }

    // Búsqueda a partir de un código escaneado. Si el contenido es un ISBN válido,
    // consulta primero el endpoint JSON estable /isbn/<isbn>.json (coincidencia local
    // exacta) y solo recurre a la búsqueda por texto —que sí encuentra ediciones
    // remotas vía conectores— cuando no hay resultado local. Así se conserva el flujo
    // "escanear un libro que aún no tengo" sin depender de la coincidencia difusa.
    val performScanSearch: (String) -> Unit = { scanned ->
        searchQuery = scanned
        searchMode = SearchMode.BOOKS
        if (!com.ferlagod.rocinante.utils.IsbnUtils.isIsbn(scanned)) {
            performSearch()
        } else {
            cancelRemoteSearch()
            isSearching = true
            keyboardController?.hide()
            coroutineScope.launch {
                try {
                    val repo = com.ferlagod.rocinante.data.repository.SearchRepository(resolvedApi)
                    val exact = repo.searchByIsbn(com.ferlagod.rocinante.utils.IsbnUtils.normalize(scanned))
                    val textPage = if (exact.isNotEmpty()) null else repo.searchBooksPage(scanned, instanceUrl)
                    val results = if (exact.isNotEmpty()) exact else textPage!!.results
                    searchResults = results
                    lastBookQuery = scanned
                    bookPage = 1
                    hasMoreBooks = textPage?.hasNextPage == true
                    userSearchResults = emptyList()
                    errorMessage = if (results.isEmpty()) context.getString(R.string.search_books_empty) else null
                    if (exact.isEmpty()) searchRemoteIfNeeded(scanned, results)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    errorMessage = context.getString(R.string.search_error, e.message)
                } finally {
                    isSearching = false
                }
            }
        }
    }

    val barcodeLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ScanContract()
    ) { result ->
        if (result.contents != null) {
            performScanSearch(result.contents)
        }
    }

    val settingsPreferences = remember { com.ferlagod.rocinante.data.local.SettingsPreferences(context) }
    val settingsState by settingsPreferences.settingsFlow.collectAsState(initial = com.ferlagod.rocinante.data.local.SettingsData())

    // Índice de las estanterías propias, hecho una vez a partir de la caché en disco. Como no
    // hay red de por medio, estos resultados se filtran mientras se escribe, sin esperar al botón.
    val dataCache = remember(context) { com.ferlagod.rocinante.data.local.TimelineCache(context) }
    var shelfIndex by remember {
        mutableStateOf<List<com.ferlagod.rocinante.data.repository.IndexedShelfBook>>(emptyList())
    }
    // Se rehace también al empezar una búsqueda: si entretanto se ha quitado un libro de una
    // estantería desde otra pantalla, la caché ha cambiado y el índice estaría desfasado.
    LaunchedEffect(searchQuery.isNotBlank()) {
        val shelves = com.ferlagod.rocinante.data.repository.LocalShelfSearch.SHELF_ORDER
            .mapNotNull { slug -> dataCache.loadShelfBooks(slug)?.let { slug to it } }
            .toMap()
        shelfIndex = com.ferlagod.rocinante.data.repository.LocalShelfSearch.buildIndex(
            shelves,
            dataCache.loadEnrichment()
        )
    }

    var showExplore by rememberSaveable { mutableStateOf(false) }
    var toolsExpanded by remember { mutableStateOf(false) }
    var showCreateBookDialog by rememberSaveable { mutableStateOf(false) }
    var createBookInitialTitle by rememberSaveable { mutableStateOf("") }
    var createBookInitialIsbn by rememberSaveable { mutableStateOf("") }

    /**
     * Abre la ficha de un libro que ya está en la instancia, sea porque estaba o porque
     * «Explorar» acaba de traerlo. Es el mismo camino que al pulsar un resultado de búsqueda.
     */
    fun openBookByUrl(bookUrl: String) {
        isLoadingDetails = true
        coroutineScope.launch {
            try {
                val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl.trimEnd('/') else "https://${instanceUrl.trimEnd('/')}"
                val fullBookUrl = if (bookUrl.startsWith("http")) {
                    bookUrl
                } else {
                    "$cleanBase/book/${bookUrl.removePrefix("/book/").trimStart('/')}"
                }
                activeBookKey = fullBookUrl
                selectedBookEnrichment = dataCache.loadEnrichment()[
                    BookWyrmScraper.canonicalBookUrl(fullBookUrl)
                ]
                val detailsUrl = BookWyrmUtils.ensureJsonUrl(fullBookUrl)
                selectedBookDetails = try {
                    resolvedApi.getBookDetails(detailsUrl)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    val baseBookUrl = detailsUrl.removeSuffix(".json").trimEnd('/')
                    BookWyrmScraper.scrapeBookDetails(resolvedApi, baseBookUrl) ?: throw e
                }
                val baseBookUrl = detailsUrl.removeSuffix(".json").trimEnd('/')
                selectedBookReviews = try {
                    BookWyrmScraper.scrapeBookReviews(resolvedApi, baseBookUrl)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    emptyList()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                errorMessage = com.ferlagod.rocinante.utils.NetworkErrors.message(context, e)
            } finally {
                isLoadingDetails = false
            }
        }
    }

    val allLocalHits = remember(searchQuery, shelfIndex, searchMode) {
        if (searchMode != SearchMode.BOOKS) emptyList()
        else com.ferlagod.rocinante.data.repository.LocalShelfSearch.search(searchQuery, shelfIndex)
    }
    val localHits = allLocalHits.take(MAX_LOCAL_RESULTS)

    // «Explorar» ocupa la pantalla entera mientras está abierto, como hace una estantería
    // dentro de «Mis libros»: es otra manera de buscar, no un trozo más de esta.
    if (showExplore) {
        ExploreScreen(
            api = resolvedApi,
            modifier = modifier,
            onOpenLocalBook = { url -> openBookByUrl(url) },
            onBack = { showExplore = false },
            backEnabled = isActive
        )
    } else {
    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Lo que se escribe filtra las estanterías propias al momento y sin red; preguntar a la
        // instancia es otra cosa, y se pide desde el propio campo: con la lupa o con la tecla de
        // buscar del teclado. Antes había un botón de ancho completo para ello, y otros tres
        // debajo, así que el primer resultado no aparecía hasta dos tercios de la pantalla.
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text(if (searchMode == SearchMode.BOOKS) stringResource(R.string.search_hint) else stringResource(R.string.search_hint_users)) },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = { performSearch() }
            ),
            singleLine = true,
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            cancelRemoteSearch()
                            searchQuery = ""
                            searchResults = emptyList()
                            userSearchResults = emptyList()
                            errorMessage = null
                        }) {
                            androidx.compose.material3.Icon(
                                imageVector = androidx.compose.material.icons.Icons.Default.Close,
                                contentDescription = stringResource(R.string.search_clear)
                            )
                        }
                    }
                    IconButton(
                        onClick = { performSearch() },
                        enabled = searchQuery.isNotBlank() && !isSearching
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Search,
                            contentDescription = stringResource(R.string.search_tools_instance)
                        )
                    }
                }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Libros o gente: dos fichas pequeñas en vez de una fila de pestañas de ancho completo,
        // que pesaba tanto como el campo del que depende.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = searchMode == SearchMode.BOOKS,
                onClick = {
                    searchMode = SearchMode.BOOKS
                    if (searchQuery.isNotBlank() && searchResults.isEmpty()) performSearch()
                },
                label = { Text(stringResource(R.string.search_tab_books)) }
            )
            FilterChip(
                selected = searchMode == SearchMode.USERS,
                onClick = {
                    searchMode = SearchMode.USERS
                    if (searchQuery.isNotBlank() && userSearchResults.isEmpty()) performSearch()
                },
                label = { Text(stringResource(R.string.search_tab_users)) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // El aviso va aquí, junto a los resultados que no ha habido, y no encima del campo:
        // ahí empujaba hacia abajo lo único que se usa siempre.
        // «No hay libros» sobra cuando el libro sí está en las estanterías del usuario;
        // los errores de red, en cambio, se siguen mostrando.
        val isEmptyBooksError = errorMessage == context.getString(R.string.search_books_empty)
        if (errorMessage != null && !(isEmptyBooksError && localHits.isNotEmpty())) {
            // No encontrar nada no es un error: se dice en el color normal, con un icono, y
            // lo que se ofrece es añadir el libro. El rojo queda para los fallos de verdad.
            if (isEmptyBooksError) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.SearchOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(text = errorMessage ?: "", color = MaterialTheme.colorScheme.error)
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (isEmptyBooksError) {
                Button(
                    onClick = {
                        val cleanQuery = searchQuery.trim()
                        // Mismo criterio que el resto de la app: también los ISBN-10 acabados en X.
                        if (com.ferlagod.rocinante.utils.IsbnUtils.isIsbn(cleanQuery) &&
                            cleanQuery.all { it.isDigit() || it in "-xX " }
                        ) {
                            createBookInitialIsbn = com.ferlagod.rocinante.utils.IsbnUtils.normalize(cleanQuery)
                            createBookInitialTitle = ""
                        } else {
                            createBookInitialTitle = cleanQuery
                            createBookInitialIsbn = ""
                        }
                        showCreateBookDialog = true
                    },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.Add,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.add_book_manually_btn))
                }
            }
        }

        // El formato usuario@instancia solo hace falta mientras no hay a quién mirar.
        if (searchMode == SearchMode.USERS && userSearchResults.isEmpty() && !isSearching) {
            Text(
                text = stringResource(R.string.search_users_info),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (isLoadingDetails) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (isSearching) {
            SearchSkeletonLoader()
        } else if (searchMode == SearchMode.BOOKS && (localHits.isNotEmpty() || searchResults.isNotEmpty())) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                // Sitio para que el último libro no acabe debajo del botón de herramientas.
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                if (localHits.isNotEmpty()) {
                    item(key = "local-header") {
                        SearchSectionHeader(stringResource(R.string.search_local_section))
                    }
                    items(
                        items = localHits,
                        key = { "local-${it.book.id ?: it.book.title.orEmpty()}" }
                    ) { hit ->
                        LocalShelfResultCard(
                            hit = hit,
                            onClick = { hit.book.id?.let { onOpenInShelf(hit.shelfSlug, it) } }
                        )
                    }
                    if (allLocalHits.size > localHits.size) {
                        item(key = "local-more") {
                            val rest = allLocalHits.size - localHits.size
                            Text(
                                text = pluralStringResource(R.plurals.search_local_more, rest, rest),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                    }
                    // Donde se acaba lo propio es donde uno se pregunta si no habrá más, así
                    // que ahí mismo se ofrece preguntárselo a la instancia, con el término
                    // escrito para que se vea qué se va a buscar. Es lo mismo que hace la lupa
                    // del campo; aquí sale sola, sin tener que subir la vista.
                    if (searchResults.isEmpty() && !isSearching) {
                        item(key = "search-instance") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { performSearch() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.search_instance_prompt,
                                            searchQuery
                                        ),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }
                // Primero lo que ya está en la instancia; debajo, un bloque por cada catálogo
                // externo, con su nombre, como en la web.
                val instanceResults = searchResults.filter { !it.isRemote }
                val remoteGroups = searchResults.filter { it.isRemote }.groupBy { it.source.orEmpty() }
                if (instanceResults.isNotEmpty() && (localHits.isNotEmpty() || remoteGroups.isNotEmpty())) {
                    item(key = "instance-header") {
                        SearchSectionHeader(stringResource(R.string.search_instance_section))
                    }
                }
                val sections = listOf("" to instanceResults) + remoteGroups.entries.map { it.key to it.value }
                sections.forEachIndexed { index, (source, books) ->
                    if (index > 0 && source.isNotBlank()) {
                        item(key = "remote-header-$index") {
                            SearchSectionHeader(stringResource(R.string.search_remote_section, source))
                        }
                    }
                    items(items = books, key = { "book-" + (it.key ?: it.title ?: it.hashCode().toString()) }) { book ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isLoadingDetails) return@clickable
                                    val bookKey = book.key
                                    if (!bookKey.isNullOrEmpty()) {
                                        val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl.trimEnd('/') else "https://${instanceUrl.trimEnd('/')}"
                                        if (settingsState.openLinksExternally) {
                                            val url = if (bookKey.startsWith("http")) bookKey else "$cleanBase/book/$bookKey"
                                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                            context.startActivity(intent)
                                        } else {
                                            isLoadingDetails = true
                                            coroutineScope.launch {
                                                try {
                                                    var finalBookKey = bookKey
                                                    if (book.isRemote && !book.remoteId.isNullOrEmpty()) {
                                                        val localUrl = BookWyrmScraper.resolveLocalBookUrl(resolvedApi, book.remoteId)
                                                        if (!localUrl.isNullOrEmpty()) {
                                                            if (localUrl.contains("/book/")) {
                                                                val potentialKey = localUrl.substringAfter("/book/").substringBefore("/")
                                                                if (potentialKey.isNotBlank()) finalBookKey = potentialKey
                                                            } else if (localUrl.startsWith("http")) {
                                                                finalBookKey = localUrl
                                                            }
                                                        }
                                                    }
                                                
                                                    activeBookKey = finalBookKey
                                                    // Lo que ya se sabía del libro (autor, estrellas,
                                                    // serie...) de la última vez que se abrió su
                                                    // página: se enseña mientras se relee.
                                                    selectedBookEnrichment = dataCache.loadEnrichment()[
                                                        BookWyrmScraper.canonicalBookUrl(finalBookKey)
                                                    ]
                                                    val detailsUrl = if (finalBookKey.startsWith("http")) {
                                                        BookWyrmUtils.ensureJsonUrl(finalBookKey)
                                                    } else {
                                                        BookWyrmUtils.ensureJsonUrl("$cleanBase/book/$finalBookKey")
                                                    }
                                                    selectedBookDetails = try {
                                                        resolvedApi.getBookDetails(detailsUrl)
                                                    } catch (e: Exception) {
                                                        if (e is kotlinx.coroutines.CancellationException) throw e
                                                        val baseBookUrl = detailsUrl.removeSuffix(".json").trimEnd('/')
                                                        BookWyrmScraper.scrapeBookDetails(resolvedApi, baseBookUrl) ?: throw e
                                                    }

                                                    val baseBookUrl = detailsUrl.removeSuffix(".json").trimEnd('/')
                                                    try {
                                                        selectedBookReviews = BookWyrmScraper.scrapeBookReviews(resolvedApi, baseBookUrl)
                                                    } catch (_: Exception) {
                                                        selectedBookReviews = emptyList()
                                                    }
                                                } catch (e: Exception) {
                                                    if (e is kotlinx.coroutines.CancellationException) throw e
                                                    errorMessage = com.ferlagod.rocinante.utils.NetworkErrors.message(context, e)
                                                } finally {
                                                    isLoadingDetails = false
                                                }
                                            }
                                        }
                                    }
                                },
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!book.cover.isNullOrEmpty()) {
                                    AsyncImage(
                                        model = book.cover,
                                        contentDescription = stringResource(R.string.book_cover_desc),
                                        modifier = Modifier
                                            .width(70.dp)
                                            .height(100.dp),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(modifier = Modifier.width(16.dp))
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = book.title ?: stringResource(R.string.book_no_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.search_author, book.author ?: stringResource(R.string.search_author_unknown)),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (book.year != null) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = stringResource(R.string.search_year, book.year),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // Al final de los de la instancia (la primera sección), la página siguiente.
                    if (index == 0 && hasMoreBooks) {
                        item(key = "load-more-books") { LoadMoreBooksButton(isLoadingMoreBooks, loadMoreBooks) }
                    }
                }
                if (isLoadingRemote) {
                    item(key = "remote-loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.search_remote_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else if (searchMode == SearchMode.USERS && userSearchResults.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                // Sitio para que el último libro no acabe debajo del botón de herramientas.
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                items(items = userSearchResults, key = { it.handle }) { user ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isLoadingDetails) return@clickable
                                isLoadingDetails = true
                                coroutineScope.launch {
                                    try {
                                        val profileUrlJson = com.ferlagod.rocinante.utils.BookWyrmUtils.ensureJsonUrl(user.profileUrl)
                                        val profile = resolvedApi.getFullUserProfile(profileUrlJson)
                                        selectedSuggestedUser = user
                                        selectedUserProfile = profile
                                    } catch (e: Exception) {
                                        if (e is kotlinx.coroutines.CancellationException) throw e
                                        errorMessage = com.ferlagod.rocinante.utils.NetworkErrors.message(context, e)
                                    } finally {
                                        isLoadingDetails = false
                                    }
                                }
                            },
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (user.avatarUrl.isNotEmpty()) {
                                AsyncImage(
                                    model = user.avatarUrl,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = user.name.takeIf { it.isNotBlank() }?.firstOrNull()?.toString()?.uppercase() ?: "?",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.name.ifBlank { stringResource(R.string.user_profile_no_name) },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = user.handle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        } else if (searchMode == SearchMode.BOOKS && searchQuery.isBlank() && errorMessage == null &&
            localHits.isEmpty() && searchResults.isEmpty()
        ) {
            // Antes de escribir nada la pantalla quedaba vacía: se dice qué se puede buscar.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.7f)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.search_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.search_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }

        if (toolsExpanded) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { toolsExpanded = false }
            )
        }

        // Explorar y el escáner son sidecarros de la búsqueda, no la búsqueda: se recogen en un
        // botón flotante que se abre en dos, en vez de ocupar dos botones de ancho completo por
        // encima de los resultados. El escáner solo tiene sentido buscando libros.
        SearchToolsFab(
            modifier = Modifier.align(Alignment.BottomEnd),
            expanded = toolsExpanded,
            onExpandedChange = { toolsExpanded = it },
            showScan = searchMode == SearchMode.BOOKS,
            onExplore = {
                toolsExpanded = false
                showExplore = true
            },
            onAddBook = {
                toolsExpanded = false
                createBookInitialTitle = ""
                createBookInitialIsbn = ""
                showCreateBookDialog = true
            },
            onScan = {
                toolsExpanded = false
                val options = ScanOptions()
                options.setPrompt(context.getString(R.string.search_barcode_prompt))
                options.setBeepEnabled(false)
                options.setOrientationLocked(false)
                barcodeLauncher.launch(options)
            }
        )
    }
    }

    if (showCreateBookDialog) {
        com.ferlagod.rocinante.ui.components.CreateBookDialog(
            instanceUrl = instanceUrl,
            api = resolvedApi,
            initialTitle = createBookInitialTitle,
            initialIsbn = createBookInitialIsbn,
            onBookCreated = { newBookUrl ->
                showCreateBookDialog = false
                openBookByUrl(newBookUrl)
            },
            onDismiss = {
                showCreateBookDialog = false
            }
        )
    }

    selectedBookDetails?.let { details ->
        com.ferlagod.rocinante.ui.components.BookDetailsDialog(
            bookDetails = details,
            reviews = selectedBookReviews,
            activeBookKey = activeBookKey,
            api = resolvedApi,
            context = context,
            coroutineScope = coroutineScope,
            onDismiss = {
                selectedBookDetails = null
                selectedBookReviews = emptyList()
            },
            // Quitado de una estantería: desaparece del índice en memoria al momento, para
            // que no siga saliendo entre los resultados propios de esta misma búsqueda.
            onRemovedFromShelf = { removedId ->
                shelfIndex = shelfIndex.filterNot { it.hit.book.id == removedId }
            },
            initialEnrichment = selectedBookEnrichment
        )
    }

    if (selectedUserProfile != null && selectedSuggestedUser != null) {
        UserProfileDialog(
            profile = selectedUserProfile!!,
            handle = selectedSuggestedUser!!.handle,
            api = resolvedApi,
            context = context,
            coroutineScope = coroutineScope,
            onDismiss = {
                selectedUserProfile = null
                selectedSuggestedUser = null
            }
        )
    }
}

/**
 * Diálogo emergente que muestra un resumen del perfil de un usuario cuando se selecciona en los resultados de búsqueda.
 * Proporciona información básica y acciones rápidas como Seguir/Dejar de seguir.
 *
 * @param user Perfil de usuario simplificado.
 * @param instanceUrl URL de la instancia activa.
 * @param api Cliente de la API para enviar acciones (follow/unfollow).
 * @param onDismiss Callback ejecutado para cerrar el diálogo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileDialog(
    profile: com.ferlagod.rocinante.data.model.BookWyrmProfile,
    handle: String,
    api: BookWyrmApi,
    context: android.content.Context,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    onDismiss: () -> Unit
) {
    var isFollowing by remember { mutableStateOf(false) }
    var isFollowPending by remember { mutableStateOf(false) }

    val cleanHandle = handle.removePrefix("@")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.user_profile_title),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header: Avatar + User + Handle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val avatarUrl = profile.icon?.url
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = stringResource(R.string.profile_avatar_desc),
                            modifier = Modifier
                                .size(64.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Surface(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                androidx.compose.material3.Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Default.Person,
                                    contentDescription = stringResource(R.string.profile_default_avatar_desc),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.name ?: stringResource(R.string.user_profile_no_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = handle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                // Botón para seguir / dejar de seguir al usuario
                val buttonModifier = Modifier.fillMaxWidth()
                if (isFollowPending) {
                    Box(modifier = buttonModifier, contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                } else if (isFollowing) {
                    OutlinedButton(
                        onClick = {
                            isFollowPending = true
                            coroutineScope.launch {
                                try {
                                    val response = api.unfollowUser(cleanHandle)
                                    if (com.ferlagod.rocinante.utils.BookWyrmUtils.isWriteSuccess(response)) {
                                        isFollowing = false
                                        android.widget.Toast.makeText(context, context.getString(R.string.unfollow_success), android.widget.Toast.LENGTH_SHORT).show()
                                    } else {
                                        android.widget.Toast.makeText(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, response.code()), android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    if (e is kotlinx.coroutines.CancellationException) throw e
                                    android.widget.Toast.makeText(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, e), android.widget.Toast.LENGTH_SHORT).show()
                                } finally {
                                    isFollowPending = false
                                }
                            }
                        },
                        modifier = buttonModifier
                    ) {
                        Text(stringResource(R.string.follow_btn_unfollow))
                    }
                } else {
                    Button(
                        onClick = {
                            isFollowPending = true
                            coroutineScope.launch {
                                try {
                                    val response = api.followUser(cleanHandle)
                                    if (com.ferlagod.rocinante.utils.BookWyrmUtils.isWriteSuccess(response)) {
                                        isFollowing = true
                                        android.widget.Toast.makeText(context, context.getString(R.string.follow_success), android.widget.Toast.LENGTH_SHORT).show()
                                    } else {
                                        android.widget.Toast.makeText(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, response.code()), android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    if (e is kotlinx.coroutines.CancellationException) throw e
                                    android.widget.Toast.makeText(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, e), android.widget.Toast.LENGTH_SHORT).show()
                                } finally {
                                    isFollowPending = false
                                }
                            }
                        },
                        modifier = buttonModifier
                    ) {
                        Text(stringResource(R.string.follow_btn_follow))
                    }
                }

                HorizontalDivider()

                val cleanSummary = com.ferlagod.rocinante.utils.HtmlUtils.stripHtml(profile.summary ?: "").trim()
                if (cleanSummary.isNotBlank()) {
                    Text(
                        text = cleanSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Text(
                        text = stringResource(R.string.user_profile_no_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.book_close))
            }
        }
    )
}

/**
 * Encabezado que separa los libros de las estanterías propias de los de la instancia.
 *
 * @param title Texto del encabezado.
 */
@Composable
private fun LoadMoreBooksButton(isLoading: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            OutlinedButton(onClick = onClick) {
                Text(stringResource(R.string.search_load_more))
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

/**
 * Nombre visible de una estantería a partir de su slug.
 */
@Composable
private fun shelfDisplayName(slug: String): String = when (slug) {
    "reading" -> stringResource(R.string.shelf_reading_title)
    "to-read" -> stringResource(R.string.shelf_to_read_title)
    "read" -> stringResource(R.string.shelf_read_title)
    "stopped-reading" -> stringResource(R.string.shelf_stopped_title)
    else -> slug
}

/**
 * Icono de una estantería, el mismo que se usa en «Mis libros».
 */
private fun shelfIcon(slug: String): androidx.compose.ui.graphics.vector.ImageVector = when (slug) {
    "reading" -> Icons.AutoMirrored.Filled.MenuBook
    "read" -> Icons.Default.CheckCircle
    "stopped-reading" -> Icons.Default.PauseCircleOutline
    else -> Icons.Default.BookmarkBorder
}

/**
 * Tarjeta de un libro que ya está en las estanterías del usuario. Se distingue de los
 * resultados de la instancia por el distintivo con el nombre de su estantería.
 *
 * @param hit Libro encontrado en la caché local, con la estantería en la que está.
 * @param onClick Acción al pulsar, que lleva al libro dentro de esa estantería.
 */
@Composable
private fun LocalShelfResultCard(
    hit: com.ferlagod.rocinante.data.repository.LocalShelfHit,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val coverUrl = hit.book.cover?.url
            if (!coverUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = stringResource(R.string.book_cover_desc),
                    modifier = Modifier
                        .width(70.dp)
                        .height(100.dp)
                        .clip(MaterialTheme.shapes.small),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hit.book.title ?: stringResource(R.string.book_no_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                hit.authorName?.takeIf { it.isNotBlank() }?.let { author ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.search_author, author),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(
                        imageVector = shelfIcon(hit.shelfSlug),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = shelfDisplayName(hit.shelfSlug),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

/**
 * Animación de esqueleto (Skeleton Loader) empleada mientras se cargan los resultados
 * de la búsqueda, proporcionando un feedback visual inmediato al usuario.
 */
@Composable
fun SearchSkeletonLoader() {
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
                                .fillMaxWidth(0.8f)
                                .height(20.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(LocalContentColor.current.copy(alpha = alpha))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.5f)
                                .height(16.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(LocalContentColor.current.copy(alpha = alpha))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(12.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(LocalContentColor.current.copy(alpha = alpha))
                        )
                    }
                }
            }
        }
    }
}
/**
 * Botón flotante que se abre en las herramientas de la búsqueda: explorar por materias y el
 * escáner de códigos. Ninguna de las dos es «buscar» —eso se pide desde el campo, escribiendo—,
 * pero las dos empiezan aquí, así que se recogen en el mismo sitio en vez de repartirse en
 * botones de ancho completo que competían con los resultados.
 *
 * @param expanded si el botón está abierto enseñando las herramientas.
 * @param showScan el escáner solo se ofrece buscando libros; con gente no significa nada.
 */
@Composable
private fun SearchToolsFab(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    showScan: Boolean,
    onExplore: () -> Unit,
    onAddBook: () -> Unit,
    onScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(16.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AnimatedVisibility(visible = expanded) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SearchToolAction(
                    label = stringResource(R.string.explore_title),
                    icon = Icons.Default.Explore,
                    onClick = onExplore
                )
                SearchToolAction(
                    label = stringResource(R.string.search_tools_add_book),
                    icon = Icons.Default.Add,
                    onClick = onAddBook
                )
                if (showScan) {
                    SearchToolAction(
                        label = stringResource(R.string.search_tools_scan),
                        icon = Icons.Default.QrCodeScanner,
                        onClick = onScan
                    )
                }
            }
        }
        // Un más y no una llave inglesa: lo que hay detrás es sobre todo añadir libros (a mano,
        // escaneando o explorando catálogos), y la llave no decía nada de eso.
        FloatingActionButton(onClick = { onExpandedChange(!expanded) }) {
            Icon(
                imageVector = if (expanded) Icons.Default.Close else Icons.Default.Add,
                contentDescription = stringResource(
                    if (expanded) R.string.search_tools_close else R.string.search_tools_desc
                )
            )
        }
    }
}

/**
 * Una herramienta del botón flotante: su nombre escrito al lado, porque un icono suelto no dice
 * cuál de las dos es, y menos el del escáner.
 */
@Composable
private fun SearchToolAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 3.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        SmallFloatingActionButton(onClick = onClick) {
            Icon(imageVector = icon, contentDescription = null)
        }
    }
}
