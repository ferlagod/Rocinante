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

package com.ferlagod.rocinante.ui.screens.home
import com.ferlagod.rocinante.data.model.*

import android.widget.Toast
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.EmojiEvents

import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Notifications
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalUriHandler
import com.ferlagod.rocinante.ui.screens.notifications.NotificationsTab
import com.ferlagod.rocinante.ui.screens.notifications.NotificationDetailDialog
import androidx.compose.material3.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.ferlagod.rocinante.R
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.ferlagod.rocinante.ui.components.AppTopBar
import com.ferlagod.rocinante.ui.components.FollowListSheet
import com.ferlagod.rocinante.data.model.listKey
import com.ferlagod.rocinante.utils.HtmlUtils
import com.ferlagod.rocinante.ui.screens.shelves.MyBooksScreen
import com.ferlagod.rocinante.ui.screens.search.SearchScreen
import com.ferlagod.rocinante.data.model.BookWyrmProfile
import com.ferlagod.rocinante.data.api.NetworkClient
import com.ferlagod.rocinante.data.api.BookWyrmScraper
import com.ferlagod.rocinante.data.api.editProfile
import com.ferlagod.rocinante.data.model.TimelineUiItem
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/**
 * Pantalla principal (Home) de la aplicación.
 *
 * Implementa la estructura principal de navegación y muestra el contenido 
 * correspondiente a la pestaña activa (Actividad, Mis Libros, Búsqueda o Perfil).
 *
 * @param cookie Token de sesión para autenticación en la API.
 * @param instanceUrl URL base de la instancia del servidor a la que está conectado el usuario.
 * @param username Nombre de usuario autenticado localmente.
 * @param onSettingsClick Callback invocado al seleccionar el icono de configuración.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    cookie: String,
    instanceUrl: String,
    username: String,
    onSettingsClick: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    
    var showPostDialog by remember { mutableStateOf(false) }
    var unreadNotifications by remember { mutableStateOf(0) }
    var selectedActivity by remember { mutableStateOf<TimelineUiItem?>(null) }
    var dialogBookDetails by remember { mutableStateOf<com.ferlagod.rocinante.data.model.BookWyrmBookDetails?>(null) }
    var dialogBookReviews by remember { mutableStateOf<List<com.ferlagod.rocinante.data.model.ActivityPubActivity>>(emptyList()) }
    var dialogBookKey by remember { mutableStateOf("") }
    var dialogCoverUrl by remember { mutableStateOf("") }
    // Lo que ya se sabía del libro (autor, estrellas, serie...) de la última vez que se abrió
    // su página: la ficha lo enseña mientras relee, en vez de salir a medias.
    var dialogBookEnrichment by remember { mutableStateOf<com.ferlagod.rocinante.data.model.BookEnrichment?>(null) }
    var selectedNotificationUser by remember { mutableStateOf<com.ferlagod.rocinante.data.model.SuggestedUser?>(null) }
    var selectedNotificationGroupUsers by remember { mutableStateOf<List<com.ferlagod.rocinante.data.model.SuggestedUser>?>(null) }
    var selectedNotificationDetail by remember { mutableStateOf<com.ferlagod.rocinante.data.model.NotificationUiItem?>(null) }

    val api = remember(instanceUrl, cookie) {
        NetworkClient.createAuthenticatedApi(instanceUrl, cookie)
    }

    // Donde se guarda la ficha de cada libro que se abre, para volver a enseñarla al instante.
    val bookPageCache = remember(context) { com.ferlagod.rocinante.data.local.TimelineCache(context) }

    // Sube cada vez que se toca «Mis libros» estando ya en esa pestaña, que es como se le
    // pide volver a la lista de estanterías.
    var backToShelvesKey by remember { mutableStateOf(0) }

    // Sube al pedir desde el feed vacío «buscar gente»: la búsqueda se abre ya en personas.
    var openUserSearchKey by remember { mutableStateOf(0) }

    // Estantería abierta en «Mis libros», para que la barra de arriba diga cuál y deje volver.
    var shelfHeader by remember { mutableStateOf<com.ferlagod.rocinante.ui.screens.shelves.ShelfHeader?>(null) }

    // La barra de arriba se esconde al bajar por una lista y vuelve al subir, para dejar más
    // pantalla al contenido. Al cambiar de pestaña se enseña entera otra vez.
    val topBarScroll = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val viewModel: HomeViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val followingViewModel: com.ferlagod.rocinante.ui.screens.home.FollowListViewModel = androidx.hilt.navigation.compose.hiltViewModel(key = "follow_list_FOLLOWING")
    val followersViewModel: com.ferlagod.rocinante.ui.screens.home.FollowListViewModel = androidx.hilt.navigation.compose.hiltViewModel(key = "follow_list_FOLLOWERS")
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(instanceUrl, username, cookie) {
        viewModel.load(instanceUrl, username, cookie)
    }

    // Solo con la app a la vista: en segundo plano el bucle seguía pidiendo a la instancia cada
    // tres minutos (y, tras Anubis, abriendo un WebView) aunque nadie mirase la pantalla.
    val pollLifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(api, instanceUrl, pollLifecycle) {
        pollLifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                try {
                    unreadNotifications = BookWyrmScraper.getUnreadNotificationCount(api, instanceUrl)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                }
                delay(3 * 60 * 1000L) // 3 mins
            }
        }
    }

    val pagerState = rememberPagerState(
        initialPage = uiState.selectedTab,
        pageCount = { 5 }
    )

    LaunchedEffect(uiState.selectedTab) {
        topBarScroll.state.heightOffset = 0f
        topBarScroll.state.contentOffset = 0f
        if (pagerState.currentPage != uiState.selectedTab) {
            pagerState.animateScrollToPage(
                page = uiState.selectedTab,
                animationSpec = tween(durationMillis = 350, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            )
        }
    }

    LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && pagerState.currentPage != uiState.selectedTab) {
            viewModel.selectTab(pagerState.currentPage)
        }
    }

    dialogBookDetails?.let { details ->
        com.ferlagod.rocinante.ui.components.BookDetailsDialog(
            bookDetails = details,
            reviews = dialogBookReviews,
            activeBookKey = dialogBookKey,
            fallbackCoverUrl = dialogCoverUrl,
            // Sin estantería fija: aquí llegan libros de cualquier sitio (la actividad de
            // otros, las filas del perfil), y darlos todos por «leyendo» hacía que un libro
            // ya terminado ofreciera anotar progreso. La página del libro dice dónde está.
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            onDismiss = {
                dialogBookDetails = null
                dialogBookReviews = emptyList()
            },
            onShelved = { viewModel.load(instanceUrl, username, cookie, forceRefresh = true) },
            onReadingFinished = { viewModel.incrementReadingGoal() },
            initialEnrichment = dialogBookEnrichment
        )
    }

    androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold(
        navigationSuiteItems = {
            item(
                selected = uiState.selectedTab == 0,
                onClick = { viewModel.selectTab(0) },
                icon = { Icon(Icons.Default.Home, contentDescription = stringResource(R.string.nav_activity)) },
                label = { Text(stringResource(R.string.nav_activity), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            )
            item(
                selected = uiState.selectedTab == 1,
                onClick = {
                    if (uiState.selectedTab == 1) backToShelvesKey++
                    viewModel.selectTab(1)
                },
                icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = stringResource(R.string.nav_my_books)) },
                label = { Text(stringResource(R.string.nav_my_books), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            )
            item(
                selected = uiState.selectedTab == 2,
                onClick = { viewModel.selectTab(2) },
                icon = { Icon(Icons.Default.Search, contentDescription = stringResource(R.string.nav_search)) },
                label = { Text(stringResource(R.string.nav_search), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            )
            item(
                selected = uiState.selectedTab == 3,
                onClick = { 
                    viewModel.selectTab(3)
                    unreadNotifications = 0
                },
                icon = { 
                    if (unreadNotifications > 0) {
                        BadgedBox(badge = { Badge { Text(if (unreadNotifications > 99) "99+" else unreadNotifications.toString()) } }) {
                            Icon(Icons.Default.Notifications, contentDescription = stringResource(R.string.nav_notifications))
                        }
                    } else {
                        Icon(Icons.Default.Notifications, contentDescription = stringResource(R.string.nav_notifications))
                    }
                },
                label = { Text(stringResource(R.string.nav_notifications), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            )
            item(
                selected = uiState.selectedTab == 4,
                onClick = { viewModel.selectTab(4) },
                icon = { Icon(Icons.Default.Person, contentDescription = stringResource(R.string.nav_profile)) },
                label = { Text(stringResource(R.string.nav_profile), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            )
        }
    ) {
        val snackbarHost = remember { SnackbarHostState() }
        com.ferlagod.rocinante.ui.components.RegisterSnackbarHost(snackbarHost)
        Scaffold(
            modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
            snackbarHost = { SnackbarHost(snackbarHost) },
            topBar = {
                val openShelf = shelfHeader.takeIf { uiState.selectedTab == 1 }
                AppTopBar(
                    scrollBehavior = topBarScroll,
                    onBack = openShelf?.onBack,
                    title = when (uiState.selectedTab) {
                        0 -> stringResource(R.string.nav_activity)
                        1 -> openShelf?.title ?: stringResource(R.string.nav_my_books)
                        2 -> stringResource(R.string.nav_search)
                        3 -> stringResource(R.string.nav_notifications)
                        else -> stringResource(R.string.nav_profile)
                    },
                    onSettingsClick = onSettingsClick
                )
            },
            floatingActionButton = {
                if (uiState.selectedTab == 0) {
                    FloatingActionButton(onClick = { showPostDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.post_fab_desc))
                    }
                }
            }
        ) { paddingValues ->
            // Sin deslizar entre pestañas: se cambian con la barra de abajo. Deslizando, el gesto
            // chocaba con los carruseles de portadas, con las gráficas y con el de «atrás».
            HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = false
        ) { page ->
            when (page) {
                0 -> ActivityTab(
                    modifier = Modifier.padding(paddingValues),
                    timeline = uiState.visibleTimeline,
                    profile = uiState.profile,
                    likedStatusIds = uiState.likedStatusIds,
                    boostedStatusIds = uiState.boostedStatusIds,
                    isLoading = uiState.isLoading,
                    isRefreshing = uiState.isRefreshing,
                    isLoadingMore = uiState.isLoadingMore,
                    onRefresh = { viewModel.load(instanceUrl, username, cookie, forceRefresh = true) },
                    onLikeClick = { item -> 
                        if (item.objectId.startsWith("scraped-")) {
                            com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.cannot_interact_post))
                        } else {
                            viewModel.toggleLike(item.objectId, instanceUrl)
                        }
                    },
                    onBoostClick = { item -> 
                        if (item.objectId.startsWith("scraped-")) {
                            com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.cannot_interact_post))
                        } else {
                            viewModel.toggleBoost(item.objectId, instanceUrl)
                        }
                    },
                    onShareClick = { item -> shareActivity(context, item) },
                    onLoadMore = { viewModel.loadMoreActivities() },
                    onItemClick = { selectedActivity = it },
                    api = api,
                    onReadingFinished = { viewModel.incrementReadingGoal() },
                    onFindPeople = {
                        openUserSearchKey++
                        viewModel.selectTab(2)
                    }
                )

                1 -> Box(modifier = Modifier.padding(paddingValues)) {
                    MyBooksScreen(
                        instanceUrl = instanceUrl,
                        username = username,
                        cookie = cookie,
                        api = api,
                        onNavigateToSettings = onSettingsClick,
                        targetShelfSlug = uiState.shelfTarget?.shelfSlug,
                        targetBookId = uiState.shelfTarget?.bookId,
                        targetAuthorName = uiState.shelfTarget?.authorName,
                        targetFilter = uiState.shelfTarget?.filter,
                        onTargetConsumed = { viewModel.consumeShelfTarget() },
                        backToShelvesKey = backToShelvesKey,
                        // El carrusel tiene compuestas también las pestañas de al lado; solo la
                        // que se está viendo puede quedarse con el botón de atrás del móvil.
                        isActive = uiState.selectedTab == 1,
                        onHeaderChange = { shelfHeader = it }
                    )
                }

                2 -> SearchScreen(
                    instanceUrl = instanceUrl,
                    cookie = cookie,
                    api = api,
                    modifier = Modifier.padding(paddingValues),
                    onOpenInShelf = { slug, bookId -> viewModel.openBookInShelf(slug, bookId) },
                    isActive = uiState.selectedTab == 2,
                    openUserSearchKey = openUserSearchKey
                )

                3 -> Box(modifier = Modifier.padding(paddingValues)) {
                    NotificationsTab(
                        api = api,
                        instanceUrl = instanceUrl,
                        onItemClicked = { item -> 
                            if (item.type == NotificationType.FOLLOW || item.type == NotificationType.FOLLOW_REQUEST) {
                                if (item.relatedUsers.size > 1) {
                                    selectedNotificationGroupUsers = item.relatedUsers
                                } else if (item.relatedUsers.size == 1) {
                                    selectedNotificationUser = item.relatedUsers.first()
                                } else {
                                    selectedNotificationUser = notificationUser(item, instanceUrl)
                                }
                            } else {
                                selectedNotificationDetail = item
                            }
                        },
                        onRespondFollowRequest = { item, accept, done ->
                            val user = item.relatedUsers.singleOrNull() ?: notificationUser(item, instanceUrl)
                            coroutineScope.launch {
                                val result = runCatching {
                                    val handle = user.handle.removePrefix("@")
                                    val formId = user.formUserId ?: item.formUserId
                                    if (accept) {
                                        com.ferlagod.rocinante.data.repository.FollowActions.acceptRequest(api, formId, handle, user.profileUrl)
                                    } else {
                                        com.ferlagod.rocinante.data.repository.FollowActions.rejectRequest(api, formId, handle, user.profileUrl)
                                    }
                                }
                                val ok = result.getOrNull()?.success == true
                                val message = when {
                                    ok && accept -> context.getString(R.string.follow_request_accepted)
                                    ok -> context.getString(R.string.follow_request_rejected)
                                    result.exceptionOrNull() != null ->
                                        com.ferlagod.rocinante.utils.NetworkErrors.message(context, result.exceptionOrNull()!!)
                                    else -> context.getString(
                                        R.string.profile_server_error,
                                        result.getOrNull()?.code?.toString() ?: "error"
                                    )
                                }
                                com.ferlagod.rocinante.ui.components.AppMessages.show(context, message)
                                if (ok) {
                                    if (accept) viewModel.incrementFollowersCount()
                                    val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
                                    followersViewModel.load(
                                        if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/",
                                        username.removePrefix("@").trim(),
                                        FollowListDirection.FOLLOWERS,
                                        forceRefresh = true
                                    )
                                }
                                done(ok)
                            }
                        }
                    )
                }

                4 -> ProfileTab(
                    modifier = Modifier.padding(paddingValues),
                    profile = uiState.profile,
                    username = username,
                    instanceUrl = instanceUrl,
                    cookie = cookie,
                    api = api,
                    onProfileUpdated = { newName, newSummary -> 
                        viewModel.updateProfileOptimistically(newName, newSummary)
                        viewModel.load(instanceUrl, username, cookie, forceRefresh = true) 
                    },
                    onFollowingIncremented = {
                        viewModel.incrementFollowingCount()
                    },
                    onFollowingDecremented = {
                        viewModel.decrementFollowingCount()
                    },
                    onReadingFinished = { viewModel.incrementReadingGoal() },
                    onOpenAuthor = { viewModel.openAuthorInShelf(it) },
                    onOpenFilter = { viewModel.openFilterInShelf(it) }
                )
            }
        }

        // Lógica del cuadro de diálogo para publicaciones
        if (showPostDialog) {
            var statusText by remember { mutableStateOf("") }
            var isSubmitting by remember { mutableStateOf(false) }

            val postSuccessMsg = stringResource(R.string.post_success)
            val postErrorFormat = stringResource(R.string.post_error, "%s")
            val serverErrorFormat = stringResource(R.string.profile_server_error, "%s")
            val sessionErrorFormat = stringResource(R.string.error_session_verification, "%s")

            AlertDialog(
                onDismissRequest = { if (!isSubmitting) showPostDialog = false },
                title = { Text(stringResource(R.string.post_dialog_title), fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = statusText,
                        onValueChange = { statusText = it },
                        label = { Text(stringResource(R.string.post_dialog_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp),
                        enabled = !isSubmitting,
                        maxLines = 10
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (statusText.isNotBlank()) {
                                isSubmitting = true
                                coroutineScope.launch {
                                    try {
                                        // Obtener el ID de usuario desde el HTML de la home
                                        val profileUrl = uiState.profile?.id
                                        val shelfUrl = if (profileUrl != null) "$profileUrl/books/to-read" else "${instanceUrl.trimEnd('/')}/"
                                        val htmlResponse = api.getRawHtmlResponse(shelfUrl)
                                        if (htmlResponse.isSuccessful) {
                                            val html = htmlResponse.body()?.string() ?: ""
                                            val userMatch = "name=[\"']user[\"'][^>]*?value=[\"'](\\d+)[\"']|value=[\"'](\\d+)[\"'][^>]*?name=[\"']user[\"']".toRegex(RegexOption.IGNORE_CASE).find(html)
                                            val fallbackMatch = "data-user-id=[\"'](\\d+)[\"']".toRegex(RegexOption.IGNORE_CASE).find(html)
                                            val userId = userMatch?.let { it.groups[1]?.value ?: it.groups[2]?.value } ?: fallbackMatch?.groups?.get(1)?.value
                                            if (userId != null) {
                                                val cookieJar = NetworkClient.lastOkHttpClient?.cookieJar as? com.ferlagod.rocinante.data.api.SessionCookieJar
                                                val csrfToken = cookieJar?.currentCsrfToken() ?: ""
                                                val response = api.createStatus(
                                                    userId = userId,
                                                    content = statusText,
                                                    privacy = com.ferlagod.rocinante.data.repository.PostPrivacy.forPost(api),
                                                    csrfToken = csrfToken
                                                )
                                                if (com.ferlagod.rocinante.utils.BookWyrmUtils.isWriteSuccess(response)) {
                                                    showPostDialog = false
                                                    com.ferlagod.rocinante.ui.components.AppMessages.show(context, postSuccessMsg)
                                                    viewModel.load(instanceUrl, username, cookie, forceRefresh = true)
                                                } else {
                                                    Toast.makeText(context, serverErrorFormat.format(response.code().toString()), Toast.LENGTH_LONG).show()
                                                }
                                            } else {
                                                Toast.makeText(context, postErrorFormat.format(context.getString(R.string.post_error_user_id)), Toast.LENGTH_LONG).show()
                                            }
                                        } else {
                                            Toast.makeText(context, sessionErrorFormat.format(htmlResponse.code().toString()), Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Exception) {
                                        if (e is kotlinx.coroutines.CancellationException) throw e
                                        Toast.makeText(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, e), Toast.LENGTH_LONG).show()
                                    } finally {
                                        isSubmitting = false
                                    }
                                }
                            }
                        },
                        enabled = !isSubmitting
                    ) {
                        Text(if (isSubmitting) stringResource(R.string.post_btn_sending) else stringResource(R.string.post_btn_publish))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showPostDialog = false },
                        enabled = !isSubmitting
                    ) {
                        Text(stringResource(R.string.post_btn_cancel))
                    }
                }
            )
        }
        
        selectedActivity?.let { activity ->
            val isLiked = uiState.likedStatusIds.contains(activity.objectId)
            ActivityDetailsDialog(
                item = activity,
                currentUserProfile = uiState.profile,
                username = username,
                instanceUrl = instanceUrl,
                api = api,
                isLiked = isLiked,
                isBoosted = uiState.boostedStatusIds.contains(activity.objectId),
                onLikeClick = { 
                    if (activity.objectId.startsWith("scraped-")) {
                        com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.cannot_interact_post))
                    } else {
                        viewModel.toggleLike(activity.objectId, instanceUrl)
                    }
                },
                onBoostClick = { 
                    if (activity.objectId.startsWith("scraped-")) {
                        com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.cannot_interact_post))
                    } else {
                        viewModel.toggleBoost(activity.objectId, instanceUrl)
                    }
                },
                onShareClick = { shareActivity(context, activity) },
                onReplySubmit = { replyText, onResult ->
                    viewModel.replyToStatus(
                        statusUrl = activity.objectId,
                        instanceUrl = instanceUrl,
                        content = replyText,
                        onResult = { success ->
                            onResult(success)
                            if (success) {
                                selectedActivity = null
                                viewModel.load(instanceUrl, username, cookie, forceRefresh = true)
                            }
                        }
                    )
                },
                onDismiss = { selectedActivity = null },
                onBookClick = { bookUrl, coverUrl ->
                    if (bookUrl.isNotEmpty()) {
                        dialogBookKey = bookUrl
                        dialogCoverUrl = coverUrl ?: ""
                        coroutineScope.launch {
                            dialogBookEnrichment = bookPageCache.loadEnrichment()[
                                com.ferlagod.rocinante.data.api.BookWyrmScraper.canonicalBookUrl(bookUrl)
                            ]
                            com.ferlagod.rocinante.data.repository.BookPageLoader.load(
                                api = api,
                                cache = bookPageCache,
                                cacheKey = bookUrl,
                                resolveDetailsUrl = {
                                    val localUrl = com.ferlagod.rocinante.data.api.BookWyrmScraper.resolveLocalBookUrl(api, bookUrl) ?: bookUrl
                                    if (localUrl.contains("/book/")) {
                                        val bookId = com.ferlagod.rocinante.utils.BookWyrmUtils.extractBookId(localUrl)
                                        "${localUrl.substringBefore("/book/")}/book/$bookId.json"
                                    } else {
                                        com.ferlagod.rocinante.utils.BookWyrmUtils.ensureJsonUrl(localUrl)
                                    }
                                },
                                onDetails = { details, fromCache ->
                                    dialogBookDetails = details
                                    if (fromCache) dialogBookReviews = emptyList()
                                },
                                onReviews = { dialogBookReviews = it },
                                onFailure = { e, hadCache ->
                                    if (!hadCache) {
                                        com.ferlagod.rocinante.ui.components.AppMessages.show(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, e))
                                    }
                                }
                            )
                        }
                    }
                }
            )
        }

        selectedNotificationUser?.let { suggestedUser ->
            val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
            val followBaseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
            val followUser = username.removePrefix("@").trim()
            SuggestedUserDialog(
                suggestedUser = suggestedUser,
                api = api,
                instanceUrl = instanceUrl,
                initiallyFollowed = followingViewModel.isKnownFollowing(suggestedUser.profileUrl, suggestedUser.handle),
                onDismiss = { selectedNotificationUser = null },
                onFollowChanged = { actorUrl, handle, followed ->
                    // Que la ficha del perfil, sus listas y el contador cuenten ya con el cambio.
                    followingViewModel.onFollowChangedElsewhere(actorUrl, handle, followed)
                    followersViewModel.onFollowChangedElsewhere(actorUrl, handle, followed)
                    if (followed) viewModel.incrementFollowingCount() else viewModel.decrementFollowingCount()
                    followingViewModel.load(followBaseUrl, followUser, FollowListDirection.FOLLOWING, forceRefresh = true)
                },
                onFollowRequestHandled = { accepted ->
                    if (accepted) viewModel.incrementFollowersCount()
                    followersViewModel.load(followBaseUrl, followUser, FollowListDirection.FOLLOWERS, forceRefresh = true)
                },
                onFollowSuccess = { selectedNotificationUser = null }
            )
        }

        selectedNotificationGroupUsers?.let { users ->
            GroupedUsersDialog(
                users = users,
                onDismiss = { selectedNotificationGroupUsers = null },
                onSelectUser = { user ->
                    selectedNotificationGroupUsers = null
                    selectedNotificationUser = user
                }
            )
        }

        selectedNotificationDetail?.let { item ->
            NotificationDetailDialog(
                item = item,
                onDismiss = { selectedNotificationDetail = null },
                onUrlClicked = { url ->
                    try {
                        uriHandler.openUri(url)
                    } catch (e: Exception) {
                        // Ignore
                    }
                }
            )
        }
    }
    }
}

/**
 * La persona de una notificación de seguimiento, sacada de su enlace cuando la notificación no
 * la trae ya: el nombre de usuario sale de la dirección del perfil y, si es de otro servidor,
 * se le añade, que sin él la instancia buscaría una cuenta local con ese mismo nombre.
 */
internal fun notificationUser(
    item: com.ferlagod.rocinante.data.model.NotificationUiItem,
    instanceUrl: String
): com.ferlagod.rocinante.data.model.SuggestedUser {
    val permalink = item.permalink.orEmpty().trim()
    var handleExtracted = ""
    if (permalink.isNotEmpty()) {
        val cleanUrl = permalink.removeSuffix(".json").removeSuffix("/")
        val userSlug = when {
            cleanUrl.contains("/users/") -> cleanUrl.substringAfterLast("/users/")
            cleanUrl.contains("/user/") -> cleanUrl.substringAfterLast("/user/")
            cleanUrl.contains("/@") -> cleanUrl.substringAfterLast("/@")
            else -> ""
        }
        if (userSlug.isNotEmpty() && !userSlug.startsWith("http") && userSlug != "followers" && userSlug != "following") {
            val permalinkUri = try { java.net.URI(permalink) } catch (_: Exception) { null }
            val myUri = try { java.net.URI(if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl") } catch (_: Exception) { null }
            val isRemote = permalinkUri?.host != null && myUri?.host != null && !permalinkUri.host.equals(myUri.host, ignoreCase = true)

            handleExtracted = if (userSlug.contains("@")) {
                if (userSlug.startsWith("@")) userSlug else "@$userSlug"
            } else if (isRemote && permalinkUri?.host != null) {
                "@$userSlug@${permalinkUri.host}"
            } else {
                "@$userSlug"
            }
        }
    }
    if (handleExtracted.isEmpty() && item.actorName.isNotBlank() && !item.actorName.contains(" ")) {
        handleExtracted = if (item.actorName.startsWith("@")) item.actorName else "@${item.actorName}"
    }
    return com.ferlagod.rocinante.data.model.SuggestedUser(
        profileUrl = permalink,
        name = item.actorName,
        handle = handleExtracted,
        avatarUrl = item.actorAvatarUrl ?: "",
        isFollowRequest = item.type == NotificationType.FOLLOW_REQUEST,
        formUserId = item.formUserId
    )
}

/**
 * Comparte una actividad fuera de la app: quién, el libro si se sabe, y un trozo del texto.
 * El spoiler no se copia: quien recibe el mensaje no tiene botón para taparlo.
 */
internal fun shareActivity(context: android.content.Context, item: TimelineUiItem) {
    val shareText = buildString {
        append(item.actorName.ifEmpty { context.getString(R.string.text_someone) })
        append(context.getString(R.string.share_on_bookwyrm))
        item.bookTitle?.let { title ->
            append("\n📖 ")
            append(title)
            item.bookAuthor?.let { append(" — ").append(it) }
        }
        val content = item.content
        if (item.contentWarning == null && content.isNotBlank() &&
            content != context.getString(R.string.text_no_content)
        ) {
            append("\n\n\"")
            append(content.take(200))
            if (content.length > 200) append("…")
            append("\"")
        }
        append("\n\n")
        append(context.getString(R.string.share_footer))
    }
    val sendIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, shareText)
        type = "text/plain"
    }
    context.startActivity(Intent.createChooser(sendIntent, null))
}

/**
 * Diálogo para visualizar información detallada de una sugerencia de usuario
 * y facilitar la acción de seguirlo.
 *
 * @param suggestedUser Información preliminar del usuario sugerido.
 * @param api Cliente REST para obtener el perfil completo y efectuar el seguimiento.
 * @param instanceUrl URL de la instancia actual para resolver el handle completo del usuario.
 * @param initiallyFollowed Si ya se sabe (por la lista de seguidos) que se sigue al usuario; se
 *   usa mientras se comprueba en su página y si esa comprobación no es concluyente.
 * @param onDismiss Callback invocado al descartar o cerrar el diálogo.
 * @param onFollowChanged Se invoca al seguir (true) o dejar de seguir (false) con éxito, con la
 *   URL del actor y su handle, para que el resto de la app refleje el cambio.
 * @param onFollowRequestHandled Se invoca al aceptar (true) o rechazar (false) una solicitud.
 * @param onFollowSuccess Callback invocado cuando se sigue o deja de seguir con éxito.
 */
@Composable
fun SuggestedUserDialog(
    suggestedUser: com.ferlagod.rocinante.data.model.SuggestedUser,
    api: com.ferlagod.rocinante.data.api.BookWyrmApi,
    instanceUrl: String,
    onDismiss: () -> Unit,
    onFollowSuccess: () -> Unit,
    initiallyFollowed: Boolean = false,
    onFollowChanged: (actorUrl: String, handle: String, followed: Boolean) -> Unit = { _, _, _ -> },
    onFollowRequestHandled: (accepted: Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    var fullProfile by remember { mutableStateOf<BookWyrmProfile?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isFollowingAction by remember { mutableStateOf(false) }
    var isFollowedByMe by remember(suggestedUser) { mutableStateOf(initiallyFollowed) }
    // Una solicitud aceptada deja la ficha abierta con el botón de seguir, para devolver el
    // seguimiento sin tener que buscar al usuario.
    var isPendingRequest by remember(suggestedUser) { mutableStateOf(suggestedUser.isFollowRequest) }
    val coroutineScope = rememberCoroutineScope()

    val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
    val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"

    LaunchedEffect(suggestedUser) {
        isLoading = true
        try {
            var profile: BookWyrmProfile? = null
            val profileUrl = suggestedUser.profileUrl.trim()

            // 1. Si profileUrl es válida, intentar resolver JSON
            if (profileUrl.isNotEmpty()) {
                val jsonUrl = if (profileUrl.endsWith(".json")) profileUrl else "$profileUrl.json"
                try {
                    profile = api.getFullUserProfile(jsonUrl)
                } catch (_: Exception) {
                    try {
                        val resp = api.getRawJsonResponse(jsonUrl)
                        if (resp.isSuccessful) {
                            val raw = resp.body()?.string()
                            if (raw != null && raw.trimStart().startsWith("{")) {
                                val gson = com.google.gson.GsonBuilder()
                                    .registerTypeAdapter(
                                        com.ferlagod.rocinante.data.model.ProfileIcon::class.java,
                                        com.ferlagod.rocinante.data.model.ProfileIconDeserializer()
                                    )
                                    .setLenient()
                                    .create()
                                profile = gson.fromJson(raw, BookWyrmProfile::class.java)
                            }
                        }
                    } catch (_: Exception) {}
                }
            }

            // 2. Si no se obtuvo perfil y tenemos handle, intentar con endpoint local federado
            if (profile == null && suggestedUser.handle.isNotBlank()) {
                val handleClean = suggestedUser.handle.removePrefix("@")
                val localFederatedUrl = "${baseUrl}user/$handleClean.json"
                try {
                    profile = api.getFullUserProfile(localFederatedUrl)
                } catch (_: Exception) {}
            }

            // 3. Fallback: raspado OpenGraph HTML
            if (profile == null && profileUrl.isNotEmpty()) {
                try {
                    val localUrl = if (profileUrl.startsWith("http")) profileUrl else baseUrl + profileUrl.trimStart('/')
                    val htmlResponse = api.getRawHtmlResponse(localUrl)
                    if (htmlResponse.isSuccessful) {
                        val html = htmlResponse.body()?.string() ?: ""
                        val doc = org.jsoup.Jsoup.parse(html)
                        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")
                        val description = doc.selectFirst("meta[property=og:description]")?.attr("content")
                            ?: doc.selectFirst("meta[name=description]")?.attr("content")
                        val image = doc.selectFirst("meta[property=og:image]")?.attr("content")
                        val nameExtracted = title?.substringBefore(" (@") ?: doc.title() ?: suggestedUser.name
                        profile = BookWyrmProfile(
                            id = profileUrl,
                            type = "Person",
                            name = nameExtracted.trim(),
                            summary = description?.trim(),
                            outbox = null,
                            inbox = null,
                            icon = image?.takeIf { it.isNotBlank() }?.let { com.ferlagod.rocinante.data.model.ProfileIcon(it) },
                            preferredUsername = suggestedUser.handle.removePrefix("@").substringBefore("@"),
                            followers = null,
                            following = null
                        )
                    }
                } catch (_: Exception) {}
            }

            fullProfile = profile

            // Verificar si ya le seguimos a través de la página del usuario
            try {
                val targetPath = if (profileUrl.isNotEmpty()) {
                    if (profileUrl.startsWith("http")) profileUrl else baseUrl + profileUrl.trimStart('/')
                } else if (suggestedUser.handle.isNotEmpty()) {
                    "${baseUrl}user/${suggestedUser.handle.removePrefix("@")}"
                } else null

                if (targetPath != null) {
                    val htmlResp = api.getRawHtmlResponse(targetPath)
                    if (htmlResp.isSuccessful) {
                        val html = htmlResp.body()?.string() ?: ""
                        val doc = org.jsoup.Jsoup.parse(html)
                        val unfollowForms = doc.select("form[action*='/unfollow']")
                        val followForms = doc.select("form[action*='/follow']:not([action*='/unfollow'])")
                        val isHidden = { form: org.jsoup.nodes.Element -> 
                            form.hasClass("is-hidden") || form.attr("style").replace(" ", "").contains("display:none") 
                        }
                        
                        val hasVisibleUnfollow = unfollowForms.any { !isHidden(it) }
                        val hasVisibleFollow = followForms.any { !isHidden(it) }
                        
                        // Sin ningún botón visible (página propia, bloqueos, HTML inesperado) no
                        // se sabe nada: se queda lo que ya se sabía por la lista de seguidos.
                        if (hasVisibleUnfollow) {
                            isFollowedByMe = true
                        } else if (hasVisibleFollow) {
                            isFollowedByMe = false
                        }
                    }
                }
            } catch (_: Exception) {}
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            e.printStackTrace()
        } finally {
            isLoading = false
        }
    }

    val handleToUse = when {
        suggestedUser.handle.isNotBlank() -> {
            val h = suggestedUser.handle
            val host = try { java.net.URI(fullProfile?.id?.takeIf { it.isNotBlank() } ?: suggestedUser.profileUrl).host } catch (_: Exception) { "" }
            val myHost = try { java.net.URI(baseUrl).host } catch (_: Exception) { "" }
            if (!host.isNullOrBlank() && !myHost.isNullOrBlank() && !host.equals(myHost, ignoreCase = true) && !h.removePrefix("@").contains("@")) {
                "@${h.removePrefix("@")}@$host"
            } else {
                if (h.startsWith("@")) h else "@$h"
            }
        }
        fullProfile?.preferredUsername != null -> {
            val host = try { java.net.URI(fullProfile?.id ?: baseUrl).host } catch (_: Exception) { "" }
            val myHost = try { java.net.URI(baseUrl).host } catch (_: Exception) { "" }
            if (!host.isNullOrBlank() && !myHost.isNullOrBlank() && !host.equals(myHost, ignoreCase = true)) "@${fullProfile?.preferredUsername?.removePrefix("@")}@$host"
            else "@${fullProfile?.preferredUsername?.removePrefix("@")}"
        }
        suggestedUser.profileUrl.isNotBlank() -> {
            val slug = suggestedUser.profileUrl.removeSuffix(".json").removeSuffix("/").substringAfterLast("/user/")
            val host = try { java.net.URI(suggestedUser.profileUrl).host } catch (_: Exception) { "" }
            val myHost = try { java.net.URI(baseUrl).host } catch (_: Exception) { "" }
            if (slug.isNotBlank() && !slug.startsWith("http")) {
                if (!host.isNullOrBlank() && !myHost.isNullOrBlank() && !host.equals(myHost, ignoreCase = true) && !slug.contains("@")) {
                    "@${slug.removePrefix("@")}@$host"
                } else if (slug.startsWith("@")) slug else "@$slug"
            } else "@${suggestedUser.name}"
        }
        else -> "@${suggestedUser.name}"
    }

    val nameToDisplay = fullProfile?.name?.takeIf { it.isNotBlank() }
        ?: suggestedUser.name.takeIf { it.isNotBlank() }
        ?: handleToUse

    val avatarToUse = fullProfile?.icon?.url?.takeIf { it.isNotBlank() }
        ?: suggestedUser.avatarUrl.takeIf { it.isNotBlank() }

    val handleToFollow = handleToUse.removePrefix("@")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val titleRes = if (suggestedUser.isFollowRequest || suggestedUser.summary != "suggestion") {
                R.string.user_profile_title
            } else {
                R.string.profile_who_to_follow
            }
            Text(stringResource(titleRes), fontWeight = FontWeight.Bold)
        },
        text = {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!avatarToUse.isNullOrEmpty()) {
                        coil.compose.SubcomposeAsyncImage(
                            model = avatarToUse,
                            contentDescription = null,
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentScale = ContentScale.Crop,
                            error = {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(40.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    
                    Text(
                        text = nameToDisplay,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    
                    Text(
                        text = handleToUse,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )

                    val bio = com.ferlagod.rocinante.utils.HtmlUtils.stripHtml(fullProfile?.summary ?: "")
                    if (bio.isNotBlank()) {
                        Text(
                            text = bio,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 5,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (isPendingRequest) {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            isFollowingAction = true
                            try {
                                val formId = suggestedUser.formUserId
                                val cleanHandle = handleToFollow.removePrefix("@")
                                val actorId = fullProfile?.id ?: suggestedUser.profileUrl
                                
                                val result = com.ferlagod.rocinante.data.repository.FollowActions.acceptRequest(api, formId, cleanHandle, actorId)

                                if (result.success) {
                                    Toast.makeText(context, context.getString(R.string.follow_request_accepted), Toast.LENGTH_SHORT).show()
                                    isPendingRequest = false
                                    onFollowRequestHandled(true)
                                } else {
                                    val code = result.code?.toString() ?: "error"
                                    Toast.makeText(context, context.getString(R.string.profile_server_error, code), Toast.LENGTH_LONG).show()
                                }
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                Toast.makeText(context, context.getString(R.string.profile_network_error, e.message), Toast.LENGTH_LONG).show()
                            } finally {
                                isFollowingAction = false
                            }
                        }
                    },
                    enabled = !isLoading && !isFollowingAction
                ) {
                    if (isFollowingAction) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.follow_request_accept))
                    }
                }
            } else if (isFollowedByMe) {
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        coroutineScope.launch {
                            isFollowingAction = true
                            try {
                                val cleanHandle = handleToFollow.removePrefix("@")
                                val actorId = fullProfile?.id ?: suggestedUser.profileUrl

                                val result = com.ferlagod.rocinante.data.repository.FollowActions.unfollow(api, baseUrl, handleToUse, actorId)

                                if (result.success) {
                                    Toast.makeText(context, context.getString(R.string.unfollow_success), Toast.LENGTH_SHORT).show()
                                    isFollowedByMe = false
                                    onFollowChanged(actorId, handleToUse, false)
                                    onFollowSuccess()
                                } else {
                                    val code = result.code?.toString() ?: "error"
                                    Toast.makeText(context, context.getString(R.string.profile_server_error, code), Toast.LENGTH_LONG).show()
                                }
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                Toast.makeText(context, context.getString(R.string.profile_network_error, e.message), Toast.LENGTH_LONG).show()
                            } finally {
                                isFollowingAction = false
                            }
                        }
                    },
                    enabled = !isLoading && !isFollowingAction
                ) {
                    if (isFollowingAction) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.follow_btn_unfollow))
                    }
                }
            } else {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            isFollowingAction = true
                            try {
                                val cleanHandle = handleToFollow.removePrefix("@")
                                val actorId = fullProfile?.id ?: suggestedUser.profileUrl

                                val result = com.ferlagod.rocinante.data.repository.FollowActions.follow(api, baseUrl, handleToUse, actorId)

                                if (result.success) {
                                    // A un usuario de otro servidor o con la cuenta cerrada no se le
                                    // sigue al instante: queda una solicitud pendiente de su lado.
                                    val actorHost = try { java.net.URI(actorId).host } catch (_: Exception) { null }
                                    val myHost = try { java.net.URI(baseUrl).host } catch (_: Exception) { null }
                                    val isRemote = cleanHandle.contains("@") ||
                                        (actorHost != null && myHost != null && !actorHost.equals(myHost, ignoreCase = true))
                                    val isRequest = isRemote || fullProfile?.manuallyApprovesFollowers == true
                                    val msg = if (isRequest) R.string.follow_request_sent else R.string.follow_success
                                    Toast.makeText(context, context.getString(msg), Toast.LENGTH_SHORT).show()
                                    isFollowedByMe = true
                                    onFollowChanged(actorId, handleToUse, true)
                                    onFollowSuccess()
                                } else {
                                    val code = result.code?.toString() ?: "error"
                                    Toast.makeText(context, context.getString(R.string.profile_server_error, code), Toast.LENGTH_LONG).show()
                                }
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                Toast.makeText(context, context.getString(R.string.profile_network_error, e.message), Toast.LENGTH_LONG).show()
                            } finally {
                                isFollowingAction = false
                            }
                        }
                    },
                    enabled = !isLoading && !isFollowingAction
                ) {
                    if (isFollowingAction) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.follow_btn_follow))
                    }
                }
            }
        },
        dismissButton = {
            if (isPendingRequest) {
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        coroutineScope.launch {
                            isFollowingAction = true
                            try {
                                val formId = suggestedUser.formUserId
                                val cleanHandle = if (suggestedUser.handle.isNotEmpty()) {
                                    suggestedUser.handle.removePrefix("@")
                                } else {
                                    val cleanInstanceUrl = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
                                    val host = try { java.net.URL(fullProfile?.id ?: cleanInstanceUrl).host } catch (e: Exception) { java.net.URL(cleanInstanceUrl).host }
                                    "${fullProfile?.preferredUsername}@$host"
                                }
                                val actorId = fullProfile?.id ?: suggestedUser.profileUrl

                                val result = com.ferlagod.rocinante.data.repository.FollowActions.rejectRequest(api, formId, cleanHandle, actorId)

                                if (result.success) {
                                    Toast.makeText(context, context.getString(R.string.follow_request_rejected), Toast.LENGTH_SHORT).show()
                                    onFollowRequestHandled(false)
                                    onDismiss()
                                } else {
                                    val code = result.code?.toString() ?: "error"
                                    Toast.makeText(context, context.getString(R.string.profile_server_error, code), Toast.LENGTH_LONG).show()
                                }
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                Toast.makeText(context, context.getString(R.string.profile_network_error, e.message), Toast.LENGTH_LONG).show()
                            } finally {
                                isFollowingAction = false
                            }
                        }
                    },
                    enabled = !isLoading && !isFollowingAction
                ) {
                    Text(stringResource(R.string.follow_request_reject))
                }
            } else {
                TextButton(onClick = onDismiss, enabled = !isFollowingAction) {
                    Text(stringResource(R.string.post_btn_cancel))
                }
            }
        }
    )
}

@Composable
fun GroupedUsersDialog(
    users: List<com.ferlagod.rocinante.data.model.SuggestedUser>,
    onDismiss: () -> Unit,
    onSelectUser: (com.ferlagod.rocinante.data.model.SuggestedUser) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.user_profile_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                users.forEach { user ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectUser(user) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (user.avatarUrl.isNotBlank()) {
                            coil.compose.SubcomposeAsyncImage(
                                model = user.avatarUrl,
                                contentDescription = user.name,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = user.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = user.handle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }

                        androidx.compose.material3.TextButton(
                            onClick = { onSelectUser(user) }
                        ) {
                            Text(stringResource(R.string.follow_btn_follow))
                        }
                    }
                    if (user != users.last()) {
                        androidx.compose.material3.HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.post_btn_cancel))
            }
        }
    )
}

/**
 * Renderiza la pestaña de actividad (Timeline) mostrando la lista de publicaciones.
 *
 * Soporta refresco manual (Pull-to-refresh) y carga infinita. Muestra estados vacíos y
 * de carga correspondientes.
 *
 * @param modifier Modificador base para el contenedor.
 * @param timeline Lista de elementos de actividad para renderizar.
 * @param profile Perfil del usuario autenticado (utilizado para referencias y avatares por defecto).
 * @param likedStatusIds Conjunto de identificadores de estados marcados como favoritos.
 * @param isLoading Indica si se está realizando la carga inicial de datos.
 * @param isRefreshing Indica si se está ejecutando un refresco manual.
 * @param onRefresh Callback para iniciar un refresco manual.
 * @param onLikeClick Callback al presionar el botón de favorito de un elemento.
 * @param onBoostClick Callback al presionar el botón de retuit.
 * @param onShareClick Callback al presionar el botón de compartir.
 * @param onLoadMore Callback invocado cuando la lista se aproxima al final para paginación.
 * @param onItemClick Callback invocado al seleccionar el cuerpo de un elemento de la lista.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityTab(
    modifier: Modifier = Modifier,
    timeline: List<TimelineUiItem>,
    profile: BookWyrmProfile?,
    likedStatusIds: Set<String>,
    boostedStatusIds: Set<String>,
    isLoading: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    isLoadingMore: Boolean = false,
    onLikeClick: (TimelineUiItem) -> Unit,
    onBoostClick: (TimelineUiItem) -> Unit,
    onShareClick: (TimelineUiItem) -> Unit,
    onLoadMore: () -> Unit,
    onItemClick: (TimelineUiItem) -> Unit,
    api: com.ferlagod.rocinante.data.api.BookWyrmApi,
    onReadingFinished: () -> Unit = {},
    onFindPeople: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    // Donde se guarda la ficha de cada libro que se abre, para volver a enseñarla al instante.
    val bookPageCache = remember(context) { com.ferlagod.rocinante.data.local.TimelineCache(context) }
    var selectedBookDetails by remember { mutableStateOf<com.ferlagod.rocinante.data.model.BookWyrmBookDetails?>(null) }
    var selectedBookReviews by remember { mutableStateOf<List<com.ferlagod.rocinante.data.model.ActivityPubActivity>>(emptyList()) }
    var activeBookKey by remember { mutableStateOf("") }
    var fallbackCoverUrl by remember { mutableStateOf("") }
    // Lo que ya se sabía del libro de la última vez que se abrió su página.
    var selectedBookEnrichment by remember { mutableStateOf<com.ferlagod.rocinante.data.model.BookEnrichment?>(null) }

    selectedBookDetails?.let { details ->
        com.ferlagod.rocinante.ui.components.BookDetailsDialog(
            bookDetails = details,
            reviews = selectedBookReviews,
            activeBookKey = activeBookKey,
            fallbackCoverUrl = fallbackCoverUrl,
            // Sin estantería fija: aquí llegan libros de cualquier sitio (la actividad de
            // otros, las filas del perfil), y darlos todos por «leyendo» hacía que un libro
            // ya terminado ofreciera anotar progreso. La página del libro dice dónde está.
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            onDismiss = {
                selectedBookDetails = null
                selectedBookReviews = emptyList()
            },
            onShelved = { onRefresh() },
            onReadingFinished = onReadingFinished,
            initialEnrichment = selectedBookEnrichment
        )
    }

    // El margen va dentro de la lista y no alrededor: así las tarjetas pasan por debajo del
    // borde al desplazarse, y el hueco de abajo deja la última fuera del botón de escribir.
    val listPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp)
    Column(
        modifier = modifier
            .fillMaxSize()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 600.dp)
    ) {
        if (isLoading && timeline.isEmpty()) {
            // Skeleton loading: muestra tarjetas de carga animadas en la primera carga
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = listPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(5) {
                    ActivitySkeletonCard()
                }
            }
        } else if (timeline.isEmpty()) {
            // Vacío: qué hacer para que deje de estarlo. Dentro de una columna que se desplaza
            // para que tirar hacia abajo siga recargando; sobre una caja quieta no hacía nada.
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.activity_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.activity_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(onClick = onFindPeople) {
                        Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.activity_empty_find_people))
                    }
                    TextButton(onClick = onRefresh) {
                        Text(stringResource(R.string.activity_empty_retry))
                    }
                }
            }
        } else {
            val listState = rememberLazyListState()
            val shouldLoadMore = remember {
                derivedStateOf {
                    val lastVisibleItem = listState.layoutInfo.visibleItemsInfo.lastOrNull()
                    // Umbral ampliado a -5 para anticipar mejor la carga del siguiente lote
                    lastVisibleItem != null && lastVisibleItem.index >= listState.layoutInfo.totalItemsCount - 5
                }
            }
            // También al crecer la lista: si la página nueva trae pocas actividades se sigue cerca
            // del final y hay que pedir otra, aunque «cerca del final» no haya dejado de ser cierto.
            LaunchedEffect(shouldLoadMore.value, timeline.size) {
                if (shouldLoadMore.value) {
                    onLoadMore()
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = listPadding,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = timeline,
                        key = { it.listKey }
                    ) { item ->
                        val isLiked = likedStatusIds.contains(item.objectId)
                        ActivityItemCard(
                            item = item, 
                            currentUserProfile = profile,
                            isLiked = isLiked,
                            isBoosted = boostedStatusIds.contains(item.objectId),
                            onLikeClick = { onLikeClick(item) },
                            onBoostClick = { onBoostClick(item) },
                            onShareClick = { onShareClick(item) },
                            onReplyClick = { onItemClick(item) },
                            onClick = { onItemClick(item) },
                            onBookClick = { bookUrl, coverUrl ->
                                if (bookUrl.isNotEmpty()) {
                                    activeBookKey = bookUrl
                                    fallbackCoverUrl = coverUrl ?: ""
                                    coroutineScope.launch {
                                        selectedBookEnrichment = bookPageCache.loadEnrichment()[
                                            com.ferlagod.rocinante.data.api.BookWyrmScraper.canonicalBookUrl(bookUrl)
                                        ]
                                        com.ferlagod.rocinante.data.repository.BookPageLoader.load(
                                            api = api,
                                            cache = bookPageCache,
                                            cacheKey = bookUrl,
                                            resolveDetailsUrl = {
                                                val localUrl = com.ferlagod.rocinante.data.api.BookWyrmScraper.resolveLocalBookUrl(api, bookUrl) ?: bookUrl
                                                if (localUrl.contains("/book/")) {
                                                    val bookId = com.ferlagod.rocinante.utils.BookWyrmUtils.extractBookId(localUrl)
                                                    "${localUrl.substringBefore("/book/")}/book/$bookId.json"
                                                } else {
                                                    com.ferlagod.rocinante.utils.BookWyrmUtils.ensureJsonUrl(localUrl)
                                                }
                                            },
                                            onDetails = { details, fromCache ->
                                                selectedBookDetails = details
                                                if (fromCache) selectedBookReviews = emptyList()
                                            },
                                            onReviews = { selectedBookReviews = it },
                                            onFailure = { e, hadCache ->
                                                if (!hadCache) {
                                                    com.ferlagod.rocinante.ui.components.AppMessages.show(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, e))
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        )
                    }
                    if (isLoadingMore) {
                        item(key = "timeline_loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tarjeta de carga "skeleton" que muestra rectángulos grises animados como placeholder
 * mientras se carga el timeline por primera vez.
 */
@Composable
private fun ActivitySkeletonCard() {
    val infiniteTransition = rememberInfiniteTransition(label = "skeleton")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )
    val shimmerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(shimmerColor)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(14.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(shimmerColor)
                    )
                    Box(
                        modifier = Modifier
                            .width(80.dp)
                            .height(10.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(shimmerColor)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(shimmerColor)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(14.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(shimmerColor)
            )
        }
    }
}

@Composable
private fun ActivityItemCard(
    item: TimelineUiItem,
    currentUserProfile: BookWyrmProfile?,
    isLiked: Boolean,
    isBoosted: Boolean,
    onLikeClick: () -> Unit,
    onBoostClick: () -> Unit,
    onShareClick: () -> Unit,
    onReplyClick: () -> Unit,
    onClick: () -> Unit,
    onBookClick: (String, String?) -> Unit = { _, _ -> }
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val displayAvatarUrl = item.actorAvatarUrl?.takeIf { it.isNotEmpty() }
        ?: currentUserProfile?.icon?.url
    val displayName = item.actorName.takeIf { it.isNotEmpty() }
        ?: currentUserProfile?.name
        ?: stringResource(R.string.activity_unknown_user)

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {

            // Header: Avatar, Name, Type/Action, Date
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = displayAvatarUrl,
                    contentDescription = stringResource(R.string.profile_avatar_desc),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val (genericText, actionIcon) = getActivityContext(item.type)
                        val actionText = item.actionLabel ?: genericText
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = actionText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "·", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = HtmlUtils.formatRelativeDate(context, item.published) ?: stringResource(R.string.date_unknown),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Body: Content & Book cover
            val hasTextContent = item.content.isNotBlank() &&
                !item.content.equals(stringResource(R.string.text_no_content), ignoreCase = true) &&
                !item.content.equals("Sin contenido", ignoreCase = true) &&
                !item.content.equals("No content", ignoreCase = true)

            // El libro primero: portada, título, autor y nota. Es lo que da sentido a la
            // tarjeta («Fulano ha valorado *Libro*»); antes solo había una portada pequeña.
            if (!item.bookCoverUrl.isNullOrEmpty() || !item.bookUrl.isNullOrEmpty()) {
                ActivityBookRow(item = item, onBookClick = onBookClick)
                if (hasTextContent) Spacer(modifier = Modifier.height(12.dp))
            }

            if (hasTextContent) {
                SpoilerGate(warning = item.contentWarning, key = item.listKey) {
                    Text(
                        text = item.content,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 6,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
            
            // Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Solo iconos, con su tamaño táctil completo: con el texto al lado los cuatro
                // botones llenaban la fila y el de compartir se quedaba en 32 dp. Lo que hace
                // cada uno lo dice su descripción, y el estado se ve en el color.
                IconButton(onClick = { onReplyClick() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = stringResource(R.string.activity_reply),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconToggleButton(checked = isLiked, onCheckedChange = { onLikeClick() }) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = stringResource(R.string.activity_like),
                        tint = if (isLiked) com.ferlagod.rocinante.ui.theme.RocinanteColors.favourite else LocalContentColor.current,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (item.type != "Review") {
                    IconToggleButton(checked = isBoosted, onCheckedChange = { onBoostClick() }) {
                        Icon(
                            imageVector = Icons.Default.Repeat,
                            contentDescription = stringResource(R.string.activity_boost),
                            tint = if (isBoosted) com.ferlagod.rocinante.ui.theme.RocinanteColors.boost else LocalContentColor.current,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = { onShareClick() }) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.share_action),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * El libro de una actividad: portada, título, autor y, si la hay, la nota que le puso quien
 * publica. Todo junto se toca para abrir la ficha, no solo la portada.
 */
@Composable
internal fun ActivityBookRow(
    item: TimelineUiItem,
    onBookClick: (String, String?) -> Unit,
    coverWidth: androidx.compose.ui.unit.Dp = 56.dp
) {
    val bookUrl = item.bookUrl
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = !bookUrl.isNullOrEmpty()) {
                bookUrl?.let { onBookClick(it, item.bookCoverUrl) }
            },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(coverWidth)
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!item.bookCoverUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = item.bookCoverUrl,
                    contentDescription = item.bookTitle ?: stringResource(R.string.book_cover_desc),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = item.bookTitle ?: stringResource(R.string.book_cover_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item.bookTitle?.let { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = com.ferlagod.rocinante.ui.theme.LoraFamily
                    ),
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            item.bookAuthor?.let { author ->
                Text(
                    text = author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            item.rating?.let { rating ->
                Spacer(modifier = Modifier.height(2.dp))
                com.ferlagod.rocinante.ui.components.RatingStars(rating = rating, starSize = 16.dp)
            }
        }
    }
}

/**
 * Tapa el contenido de una actividad con aviso de spoiler hasta que se pide verlo, como hace
 * la web con «Mostrar más». El aviso es el que puso quien publica, o uno genérico si no
 * escribió ninguno. Se recuerda por actividad, así que no vuelve a taparse al desplazarse.
 */
@Composable
internal fun SpoilerGate(
    warning: String?,
    key: String,
    content: @Composable () -> Unit
) {
    if (warning == null) {
        content()
        return
    }
    var revealed by androidx.compose.runtime.saveable.rememberSaveable(key) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = warning.ifBlank { stringResource(R.string.activity_spoiler_default) },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { revealed = !revealed }) {
                    Text(
                        stringResource(
                            if (revealed) R.string.activity_spoiler_hide else R.string.activity_spoiler_show
                        )
                    )
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(visible = revealed) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                content()
            }
        }
    }
}

/**
 * Devuelve el texto descriptivo y el icono correspondiente a cada tipo de actividad
 * de ActivityPub/BookWyrm para mostrar en el header de las tarjetas del timeline.
 *
 * Los tipos aquí listados incluyen tanto los tipos de actividad wrapper (Announce, Add)
 * como los tipos de objeto reales extraídos de actividades Create (Review, Comment, etc.).
 *
 * @param type Tipo de actividad o de objeto.
 * @return Par de (texto localizado, icono Material).
 */
@Composable
private fun getActivityContext(type: String): Pair<String, androidx.compose.ui.graphics.vector.ImageVector> {
    val normalizedType = type.trim().lowercase()
    return when {
        normalizedType.contains("review") || normalizedType.contains("reseñ") ->
            Pair(stringResource(R.string.activity_type_review), Icons.Default.Star)
        normalizedType.contains("started reading") || normalizedType.contains("started-reading") || normalizedType.contains("started_reading") || normalizedType.contains("empezó a leer") || normalizedType.contains("empezo a leer") ->
            Pair(stringResource(R.string.activity_started_reading), Icons.AutoMirrored.Filled.MenuBook)
        normalizedType.contains("finished reading") || normalizedType.contains("finished-reading") || normalizedType.contains("finished_reading") || normalizedType.contains("terminó de leer") || normalizedType.contains("termino de leer") ->
            Pair(stringResource(R.string.activity_finished_reading), Icons.Default.CheckCircle)
        normalizedType.contains("wants to read") || normalizedType.contains("wants-to-read") || normalizedType.contains("wants_to_read") || normalizedType.contains("quiere leer") ->
            Pair(stringResource(R.string.activity_wants_to_read), Icons.Default.BookmarkBorder)
        normalizedType.contains("stopped reading") || normalizedType.contains("stopped-reading") || normalizedType.contains("stopped_reading") || normalizedType.contains("dejó de leer") || normalizedType.contains("dejo de leer") ->
            Pair(stringResource(R.string.activity_stopped_reading), Icons.Default.PauseCircleOutline)
        normalizedType.contains("rating") || normalizedType.contains("puntu") || normalizedType.contains("rated") ->
            Pair(stringResource(R.string.activity_rated), Icons.Default.Star)
        normalizedType.contains("announce") || normalizedType.contains("boost") ->
            Pair(stringResource(R.string.activity_type_announce), Icons.Default.Share)
        normalizedType.contains("note") || normalizedType.contains("comment") || normalizedType.contains("coment") ->
            Pair(stringResource(R.string.activity_type_comment), Icons.Default.Edit)
        normalizedType.contains("quotation") || normalizedType.contains("cita") ->
            Pair(stringResource(R.string.activity_type_cita), Icons.AutoMirrored.Filled.Reply)
        normalizedType.contains("add") || normalizedType.contains("añad") || normalizedType.contains("anad") || normalizedType.contains("create") ->
            Pair(stringResource(R.string.activity_type_add), Icons.Default.Add)
        else -> Pair(type, Icons.Default.Edit)
    }
}

/**
 * Pestaña del Perfil del usuario, que muestra su avatar, información biográfica, y contadores
 * de seguidores y libros. También proporciona la opción de editar el perfil.
 *
 * @param modifier Modificador visual para el layout.
 * @param profile Perfil del usuario cargado.
 * @param username Nombre del usuario autenticado.
 * @param instanceUrl URL de la instancia a la que pertenece.
 * @param cookie Cookie de sesión.
 * @param api Cliente API para realizar acciones en el perfil.
 * @param onProfileUpdated Callback cuando el perfil se actualiza correctamente.
 * @param onFollowingIncremented Callback cuando se sigue a un usuario.
 * @param onFollowingDecremented Callback cuando se deja de seguir a un usuario.
 */
@Composable
fun ProfileTab(
    modifier: Modifier = Modifier,
    profile: BookWyrmProfile?,
    username: String,
    instanceUrl: String,
    @Suppress("UNUSED_PARAMETER") cookie: String,
    api: com.ferlagod.rocinante.data.api.BookWyrmApi,
    onProfileUpdated: (String, String) -> Unit,
    onFollowingIncremented: () -> Unit = {},
    onFollowingDecremented: () -> Unit = {},
    onReadingFinished: () -> Unit = {},
    // Se invoca con el nombre del autor al pulsar su barra en «autores más leídos», para ir a
    // ver esos libros en «Mis libros».
    onOpenAuthor: (String) -> Unit = {},
    // Igual, con el recorte que pide la gráfica que se ha tocado: un año, una nota, un idioma
    // o un formato.
    onOpenFilter: (com.ferlagod.rocinante.utils.ShelfFilter) -> Unit = {}
) {
    val cleanSummary = HtmlUtils.stripHtml(profile?.summary)
    val avatarUrl = profile?.icon?.url
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val cookieJar = remember(api) {
        (NetworkClient.lastOkHttpClient?.cookieJar as? com.ferlagod.rocinante.data.api.SessionCookieJar)
    }

    var readingBooks by remember { mutableStateOf<List<com.ferlagod.rocinante.data.model.ShelfBookItem>>(emptyList()) }
    var toReadBooks by remember { mutableStateOf<List<com.ferlagod.rocinante.data.model.ShelfBookItem>>(emptyList()) }
    var suggestedUsers by remember { mutableStateOf<List<com.ferlagod.rocinante.data.model.SuggestedUser>>(emptyList()) }

    // Estadísticas de lectura: se calculan con lo que ya hay en caché (estantería "Leídos"
    // y datos enriquecidos), así que no añaden ninguna petición al abrir el perfil. Si la
    // estantería no se ha abierto nunca todavía, no hay nada que mostrar.
    val today = remember { java.time.LocalDate.now() }
    val currentYear = today.year
    var readingStats by remember { mutableStateOf<com.ferlagod.rocinante.utils.ReadingStats?>(null) }
    var topRated by remember {
        mutableStateOf<List<com.ferlagod.rocinante.utils.ReadingStatsCalculator.TopRatedBook>>(emptyList())
    }

    // Orden y visibilidad de los bloques, elegidos por el usuario y guardados en ajustes.
    val settingsPreferences = remember(context) {
        com.ferlagod.rocinante.data.local.SettingsPreferences(context)
    }
    val settingsState by settingsPreferences.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.ferlagod.rocinante.data.local.SettingsData()
    )
    val profileLayout = remember(settingsState.profileLayout) {
        com.ferlagod.rocinante.utils.ProfileLayout.decode(settingsState.profileLayout)
    }
    var showLayoutDialog by remember { mutableStateOf(false) }

    var showEditDialog by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf("") }
    var editSummary by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    var refreshTrigger by remember { mutableStateOf(0) }

    // De aquí salen las estadísticas de lectura y también la ficha guardada de cada libro
    // que se abre desde las filas de portadas.
    val dataCache = remember(context) { com.ferlagod.rocinante.data.local.TimelineCache(context) }

    // La estantería de leídos se guarda además tal cual: de ella salen los libros a los que
    // les faltan las páginas, que se pueden poner desde el propio perfil.
    var readBooks by remember { mutableStateOf<List<com.ferlagod.rocinante.data.model.ShelfBookItem>>(emptyList()) }
    var showMissingPages by remember { mutableStateOf(false) }
    var showMissingAuthors by remember { mutableStateOf(false) }
    var showMissingDates by remember { mutableStateOf(false) }
    var showMissingRatings by remember { mutableStateOf(false) }
    // Idioma y formato se escriben como las páginas: con las opciones que da la instancia.
    var showMissingLanguage by remember { mutableStateOf(false) }
    var showMissingFormat by remember { mutableStateOf(false) }
    // Lo enriquecido de cada libro: de ahí sale el nombre del autor, y por tanto quién falta.
    var enrichment by remember {
        mutableStateOf<Map<String, com.ferlagod.rocinante.data.model.BookEnrichment>>(emptyMap())
    }

    var selectedStatsYear by remember { mutableStateOf<Int?>(null) }
    var showYearInReviewDialog by remember { mutableStateOf(false) }

    // Fecha en que se archivó cada libro leído sin ninguna lectura registrada: hace de fecha de
    // fin aproximada en las estadísticas y se propone en el diálogo de las fechas que faltan.
    var shelvedDates by remember { mutableStateOf(com.ferlagod.rocinante.utils.ShelvedDates()) }

    // Las cifras del perfil salen de aquí, se llegue desde la caché o desde la sincronización.
    fun recomputeStats(
        books: List<com.ferlagod.rocinante.data.model.ShelfBookItem>,
        data: Map<String, com.ferlagod.rocinante.data.model.BookEnrichment>
    ) {
        readingStats = if (books.isEmpty()) {
            null
        } else {
            com.ferlagod.rocinante.utils.ReadingStatsCalculator.compute(
                books = books,
                enrichment = data,
                currentYear = currentYear,
                filterYear = selectedStatsYear,
                shelvedDates = shelvedDates
            )
        }
        topRated = com.ferlagod.rocinante.utils.ReadingStatsCalculator.topRated(
            books = books,
            enrichment = com.ferlagod.rocinante.utils.applyShelvedFallback(books, data, shelvedDates).enrichment,
            filterYear = selectedStatsYear
        )
    }

    LaunchedEffect(refreshTrigger, selectedStatsYear) {
        val readShelf = dataCache.loadShelfBooks("read").orEmpty()
        readBooks = readShelf
        val enrichmentData = dataCache.loadEnrichment()
        enrichment = enrichmentData
        dataCache.loadShelvedDates()?.let { shelvedDates = it }
        recomputeStats(readShelf, enrichmentData)
    }

    if (showMissingPages) {
        com.ferlagod.rocinante.ui.components.MissingPagesDialog(
            books = readBooks,
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            // Guardado en la instancia, se apunta también en la copia local: así las cifras
            // dejan de decir que faltan libros sin esperar a releer la estantería, y cuando no
            // queda ninguno la advertencia desaparece sola.
            onSaved = { bookId, pages ->
                val updated = readBooks.map { if (it.id == bookId) it.copy(pages = pages) else it }
                readBooks = updated
                coroutineScope.launch {
                    dataCache.saveShelfBooks("read", updated)
                    refreshTrigger++
                }
            },
            onDismiss = { showMissingPages = false }
        )
    }

    if (showMissingAuthors) {
        com.ferlagod.rocinante.ui.components.MissingAuthorsDialog(
            // Los que el enriquecimiento no sabe de quién son: es de donde sale el aviso.
            books = readBooks.filter { book ->
                book.id?.let { enrichment[it]?.authorName }.isNullOrBlank()
            },
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            onSaved = { bookId, authorName ->
                coroutineScope.launch {
                    val stored = dataCache.loadEnrichment()
                    val before = stored[bookId]
                    val updated = before?.copy(authorName = authorName)
                        ?: com.ferlagod.rocinante.data.model.BookEnrichment(
                            bookId = bookId,
                            authorName = authorName
                        )
                    dataCache.mergeEnrichment(updated)
                    enrichment = dataCache.loadEnrichment()
                    refreshTrigger++
                }
            },
            onDismiss = { showMissingAuthors = false }
        )
    }

    if (showMissingDates) {
        com.ferlagod.rocinante.ui.components.MissingReadDatesDialog(
            // A los que les falta alguna de las dos: sin la de fin no salen en la gráfica por
            // años, y sin las dos no cuentan en los días de lectura. Los dos avisos del perfil
            // llevan aquí, así que la lista es la unión y no una por cada uno.
            // Solo los libros cuya página ya se ha leído: de los demás no se sabe aún si les
            // falta algo, y tras actualizar la app salían todos vacíos mientras se releían.
            books = readBooks.filter { book ->
                val data = book.id?.let { enrichment[it] } ?: return@filter false
                data.finished.isNullOrBlank() || data.started.isNullOrBlank()
            },
            enrichment = enrichment,
            shelvedDates = shelvedDates,
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            onSaved = { bookId, startIso, finishIso ->
                coroutineScope.launch {
                    val stored = dataCache.loadEnrichment()
                    val before = stored[bookId]
                    val updated = before?.copy(started = startIso, finished = finishIso)
                        ?: com.ferlagod.rocinante.data.model.BookEnrichment(
                            bookId = bookId,
                            started = startIso,
                            finished = finishIso
                        )
                    dataCache.mergeEnrichment(updated)
                    enrichment = dataCache.loadEnrichment()
                    refreshTrigger++
                }
            },
            onDismiss = { showMissingDates = false }
        )
    }

    if (showMissingRatings) {
        com.ferlagod.rocinante.ui.components.MissingRatingsDialog(
            books = readBooks.filter { book ->
                book.id?.let { enrichment[it]?.rating } == null
            },
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            onSaved = { bookId, rating ->
                coroutineScope.launch {
                    val stored = dataCache.loadEnrichment()
                    val before = stored[bookId]
                    val updated = before?.copy(rating = rating)
                        ?: com.ferlagod.rocinante.data.model.BookEnrichment(
                            bookId = bookId,
                            rating = rating
                        )
                    dataCache.mergeEnrichment(updated)
                    enrichment = dataCache.loadEnrichment()
                    refreshTrigger++
                }
            },
            onDismiss = { showMissingRatings = false }
        )
    }

    // El idioma y el formato viven en el formulario de la ficha del libro, y rellenarlo desde
    // aquí sería leer y reescribir su HTML. Se listan los libros y se abre la instancia, que
    // además enseña las opciones que acepta.
    val openOnInstance: (String) -> Unit = { url ->
        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }

    if (showMissingLanguage) {
        val withoutLanguage = readBooks.filter { it.languages.orEmpty().none { l -> l.isNotBlank() } }
        com.ferlagod.rocinante.ui.components.MissingBookFieldDialog(
            books = withoutLanguage,
            field = "languages",
            title = pluralStringResource(
                R.plurals.missing_language_title,
                withoutLanguage.size,
                withoutLanguage.size
            ),
            explanation = stringResource(R.string.missing_field_explanation),
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            // Guardado en la instancia, se apunta también en la copia local: así el gráfico
            // deja de decir que faltan libros sin esperar a releer la estantería.
            onSaved = { bookId, value ->
                val updated = readBooks.map {
                    if (it.id == bookId) it.copy(languages = listOf(value)) else it
                }
                readBooks = updated
                coroutineScope.launch {
                    dataCache.saveShelfBooks("read", updated)
                    refreshTrigger++
                }
            },
            onDismiss = { showMissingLanguage = false }
        )
    }

    if (showMissingFormat) {
        val withoutFormat = readBooks.filter { it.physicalFormat.isNullOrBlank() }
        com.ferlagod.rocinante.ui.components.MissingBookFieldDialog(
            books = withoutFormat,
            field = "physical_format",
            title = pluralStringResource(
                R.plurals.missing_format_title,
                withoutFormat.size,
                withoutFormat.size
            ),
            explanation = stringResource(R.string.missing_field_explanation),
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            onSaved = { bookId, value ->
                val updated = readBooks.map {
                    if (it.id == bookId) it.copy(physicalFormat = value) else it
                }
                readBooks = updated
                coroutineScope.launch {
                    dataCache.saveShelfBooks("read", updated)
                    refreshTrigger++
                }
            },
            onDismiss = { showMissingFormat = false }
        )
    }

    val availableStatsYears = remember(readBooks, enrichment) {
        val years = readBooks.flatMap { book ->
            val enriched = book.id?.let { enrichment[it] }
            val readthroughs = enriched?.readthroughs
            if (!readthroughs.isNullOrEmpty()) {
                readthroughs.mapNotNull { rt -> rt.finished?.take(4)?.toIntOrNull() }
            } else {
                listOfNotNull(enriched?.finished?.take(4)?.toIntOrNull())
            }
        }.filter { it in 1900..currentYear }.distinct().sortedDescending()
        if (years.isEmpty() || currentYear !in years) {
            (listOf(currentYear) + years).distinct().sortedDescending()
        } else {
            years
        }
    }

    if (showYearInReviewDialog && readingStats != null) {
        val yearLabel = selectedStatsYear?.toString() ?: currentYear.toString()
        YearInReviewDialog(
            stats = readingStats!!,
            yearLabel = yearLabel,
            onDismiss = { showYearInReviewDialog = false },
            onShareExternal = { shareText ->
                showYearInReviewDialog = false
                val sendIntent = Intent().apply {
                    action = Intent.ACTION_SEND
                    putExtra(Intent.EXTRA_TEXT, shareText)
                    type = "text/plain"
                }
                context.startActivity(Intent.createChooser(sendIntent, null))
            },
            onPostToBookWyrm = { shareText ->
                showYearInReviewDialog = false
                coroutineScope.launch {
                    try {
                        val profileUrl = profile?.id
                        val shelfUrl = if (profileUrl != null) "$profileUrl/books/to-read" else "${instanceUrl.trimEnd('/')}/"
                        val htmlResponse = api.getRawHtmlResponse(shelfUrl)
                        if (htmlResponse.isSuccessful) {
                            val html = htmlResponse.body()?.string() ?: ""
                            val userMatch = "name=[\"']user[\"'][^>]*?value=[\"'](\\d+)[\"']|value=[\"'](\\d+)[\"'][^>]*?name=[\"']user[\"']".toRegex(RegexOption.IGNORE_CASE).find(html)
                            val fallbackMatch = "data-user-id=[\"'](\\d+)[\"']".toRegex(RegexOption.IGNORE_CASE).find(html)
                            val userId = userMatch?.let { it.groups[1]?.value ?: it.groups[2]?.value } ?: fallbackMatch?.groups?.get(1)?.value
                            if (userId != null) {
                                val csrfToken = cookieJar?.currentCsrfToken() ?: ""
                                val response = api.createStatus(
                                    userId = userId,
                                    content = shareText,
                                    privacy = com.ferlagod.rocinante.data.repository.PostPrivacy.forPost(api),
                                    csrfToken = csrfToken
                                )
                                if (com.ferlagod.rocinante.utils.BookWyrmUtils.isWriteSuccess(response)) {
                                    com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.post_success))
                                } else {
                                    com.ferlagod.rocinante.ui.components.AppMessages.show(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, response.code()), long = true)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        com.ferlagod.rocinante.ui.components.AppMessages.show(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, e), long = true)
                    }
                }
            }
        )
    }

    var summary by remember { mutableStateOf("") }
    var rawFollowersCount by remember { mutableStateOf(0) }
    var rawFollowingCount by remember { mutableStateOf(0) }
    var fallbackCoverUrl by remember { mutableStateOf("") }


    val followersViewModel: com.ferlagod.rocinante.ui.screens.home.FollowListViewModel = androidx.hilt.navigation.compose.hiltViewModel(key = "follow_list_FOLLOWERS")
    val followingViewModel: com.ferlagod.rocinante.ui.screens.home.FollowListViewModel = androidx.hilt.navigation.compose.hiltViewModel(key = "follow_list_FOLLOWING")

    val followersState by followersViewModel.uiState.collectAsStateWithLifecycle()
    val followingState by followingViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(username, instanceUrl) {
        val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
        val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
        val cleanUser = username.removePrefix("@").trim()

        followersViewModel.load(baseUrl, cleanUser, FollowListDirection.FOLLOWERS)
        followingViewModel.load(baseUrl, cleanUser, FollowListDirection.FOLLOWING)
    }

    var selectedBookDetails by remember { mutableStateOf<com.ferlagod.rocinante.data.model.BookWyrmBookDetails?>(null) }
    var selectedBookReviews by remember { mutableStateOf<List<com.ferlagod.rocinante.data.model.ActivityPubActivity>>(emptyList()) }
    var activeBookKey by remember { mutableStateOf("") }
    // Lo que ya se sabía del libro de la última vez que se abrió su página.
    var selectedBookEnrichment by remember { mutableStateOf<com.ferlagod.rocinante.data.model.BookEnrichment?>(null) }

    // Abre la ficha del libro desde cualquiera de las filas de portadas del perfil.
    val openBook: (com.ferlagod.rocinante.data.model.ShelfBookItem) -> Unit = { book ->
        val bookId = book.id
        if (!bookId.isNullOrEmpty()) {
            activeBookKey = bookId
            fallbackCoverUrl = book.cover?.url ?: ""
            coroutineScope.launch {
                selectedBookEnrichment = dataCache.loadEnrichment()[
                    com.ferlagod.rocinante.data.api.BookWyrmScraper.canonicalBookUrl(bookId)
                ]
                com.ferlagod.rocinante.data.repository.BookPageLoader.load(
                    api = api,
                    cache = dataCache,
                    cacheKey = bookId,
                    resolveDetailsUrl = { com.ferlagod.rocinante.utils.BookWyrmUtils.ensureJsonUrl(bookId) },
                    onDetails = { details, fromCache ->
                        selectedBookDetails = details
                        if (fromCache) selectedBookReviews = emptyList()
                    },
                    onReviews = { selectedBookReviews = it },
                    onFailure = { e, hadCache ->
                        if (!hadCache) {
                            com.ferlagod.rocinante.ui.components.AppMessages.show(context, com.ferlagod.rocinante.utils.NetworkErrors.message(context, e))
                        }
                    }
                )
            }
        }
    }

    var followSheetDirection by remember { mutableStateOf<FollowListDirection?>(null) }
    var selectedSuggestedUser by remember { mutableStateOf<com.ferlagod.rocinante.data.model.SuggestedUser?>(null) }

    followSheetDirection?.let { dir ->
        FollowListSheet(
            direction = dir,
            instanceUrl = instanceUrl,
            username = username,
            api = api,
            onDismiss = { followSheetDirection = null },
            onFollowToggled = { isFollowing ->
                if (isFollowing) {
                    onFollowingIncremented()
                } else {
                    onFollowingDecremented()
                }
                
                val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
                val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
                val cleanUser = username.removePrefix("@").trim()
                
                if (dir == FollowListDirection.FOLLOWERS) {
                    followingViewModel.load(baseUrl, cleanUser, FollowListDirection.FOLLOWING, forceRefresh = true)
                } else {
                    followersViewModel.load(baseUrl, cleanUser, FollowListDirection.FOLLOWERS, forceRefresh = true)
                }
            }
        )
    }

    selectedBookDetails?.let { details ->
        com.ferlagod.rocinante.ui.components.BookDetailsDialog(
            bookDetails = details,
            reviews = selectedBookReviews,
            activeBookKey = activeBookKey,
            fallbackCoverUrl = fallbackCoverUrl,
            // Sin estantería fija: aquí llegan libros de cualquier sitio (la actividad de
            // otros, las filas del perfil), y darlos todos por «leyendo» hacía que un libro
            // ya terminado ofreciera anotar progreso. La página del libro dice dónde está.
            api = api,
            context = context,
            coroutineScope = coroutineScope,
            onDismiss = {
                selectedBookDetails = null
                selectedBookReviews = emptyList()
            },
            onShelved = { refreshTrigger++ },
            onReadingFinished = onReadingFinished,
            initialEnrichment = selectedBookEnrichment
        )
    }

    selectedSuggestedUser?.let { user ->
        SuggestedUserDialog(
            suggestedUser = user,
            api = api,
            instanceUrl = instanceUrl,
            initiallyFollowed = followingViewModel.isKnownFollowing(user.profileUrl, user.handle),
            onDismiss = { selectedSuggestedUser = null },
            onFollowChanged = { actorUrl, handle, followed ->
                followingViewModel.onFollowChangedElsewhere(actorUrl, handle, followed)
                followersViewModel.onFollowChangedElsewhere(actorUrl, handle, followed)
                // Antes se sumaba uno también al dejar de seguir.
                if (followed) onFollowingIncremented() else onFollowingDecremented()
            },
            onFollowSuccess = { 
                selectedSuggestedUser = null
                refreshTrigger++

                // Refresh the following list in the background
                val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
                val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
                val cleanUser = username.removePrefix("@").trim()
                followingViewModel.load(baseUrl, cleanUser, FollowListDirection.FOLLOWING, forceRefresh = true)
            }
        )
    }

    LaunchedEffect(Unit) {
        val cachedReading = dataCache.loadShelfBooks("reading")
        if (cachedReading != null && readingBooks.isEmpty()) {
            readingBooks = cachedReading
        }
        val cachedToRead = dataCache.loadShelfBooks("to-read")
        if (cachedToRead != null && toReadBooks.isEmpty()) {
            toReadBooks = cachedToRead
        }
        val cachedUsers = dataCache.loadSuggestedUsers()
        if (cachedUsers != null && suggestedUsers.isEmpty()) {
            suggestedUsers = cachedUsers
        }
    }

    LaunchedEffect(username, refreshTrigger) {
        try {
            val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
            val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
            val cleanUser = username.removePrefix("@").substringBefore("@").trim()
            val shelfJsonUrl = "${baseUrl}user/$cleanUser/shelf/reading.json?page=1"
            val fetchedItems = try {
                val response = api.getShelfData(shelfJsonUrl)
                response.orderedItems ?: emptyList()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val shelfHtmlUrl = "${baseUrl}user/$cleanUser/books/reading?page=1"
                com.ferlagod.rocinante.data.api.BookWyrmScraper.scrapeShelfPage(api, shelfHtmlUrl, baseUrl) ?: emptyList()
            }
            readingBooks = fetchedItems
            dataCache.saveShelfBooks("reading", fetchedItems)
        } catch (_: Exception) {
        }
        try {
            val cleanBase = if (instanceUrl.startsWith("http")) instanceUrl else "https://$instanceUrl"
            val baseUrl = if (cleanBase.endsWith("/")) cleanBase else "$cleanBase/"
            val cleanUser = username.removePrefix("@").substringBefore("@").trim()
            // Solo la primera página: aquí basta con las portadas más recientes para la fila.
            val shelfJsonUrl = "${baseUrl}user/$cleanUser/shelf/to-read.json?page=1"
            val fetchedItems = try {
                val response = api.getShelfData(shelfJsonUrl)
                response.orderedItems ?: emptyList()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val shelfHtmlUrl = "${baseUrl}user/$cleanUser/books/to-read?page=1"
                com.ferlagod.rocinante.data.api.BookWyrmScraper.scrapeShelfPage(api, shelfHtmlUrl, baseUrl) ?: emptyList()
            }
            if (fetchedItems.isNotEmpty()) {
                toReadBooks = fetchedItems
                // "Por leer" puede ser una estantería larga y la pantalla de estanterías guarda
                // la lista completa. No se sobrescribe con una sola página: solo se siembra la
                // caché cuando aún no hay nada.
                if (dataCache.loadShelfBooks("to-read").isNullOrEmpty()) {
                    dataCache.saveShelfBooks("to-read", fetchedItems)
                }
            }
        } catch (_: Exception) {
        }
        try {
            com.ferlagod.rocinante.data.repository.ReadingStatsRepository.syncReadStats(
                api = api,
                dataCache = dataCache,
                instanceUrl = instanceUrl,
                username = username,
                onProgress = { updatedBooks, updatedEnrichment ->
                    readBooks = updatedBooks
                    enrichment = updatedEnrichment
                    recomputeStats(updatedBooks, updatedEnrichment)
                }
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
        // Con la estantería y sus fechas ya al día, se buscan las de archivado de los libros
        // que siguen sin fecha de fin. Solo si falta alguna que no se conozca, y como mucho una
        // vez por hora: cuesta las últimas páginas de la estantería.
        try {
            val uncovered = readBooks.filter { book ->
                val data = book.id?.let { enrichment[it] } ?: return@filter false
                val hasFinish = !data.finished.isNullOrBlank() ||
                    data.readthroughs.orEmpty().any { !it.finished.isNullOrBlank() }
                !hasFinish && shelvedDates.dateFor(book) == null
            }
            val age = dataCache.shelvedDatesAge()
            if ((uncovered.isNotEmpty() && age > 60 * 60 * 1000L) || age > 7 * 24 * 60 * 60 * 1000L) {
                com.ferlagod.rocinante.data.api.BookWyrmScraper.scrapeShelvedDates(
                    api = api,
                    instanceUrl = instanceUrl,
                    username = username
                )?.let { fresh ->
                    dataCache.saveShelvedDates(fresh)
                    shelvedDates = fresh
                    recomputeStats(readBooks, enrichment)
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
        try {
            val fetchedUsers = com.ferlagod.rocinante.data.api.BookWyrmScraper.getSuggestedUsers(api, instanceUrl)
            suggestedUsers = fetchedUsers
            dataCache.saveSuggestedUsers(fetchedUsers)
        } catch (_: Exception) {
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            OutlinedCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (!avatarUrl.isNullOrEmpty()) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = stringResource(R.string.profile_avatar_desc),
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = stringResource(R.string.profile_default_avatar_desc),
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(CircleShape)
                            )
                        }

                        Column {
                            Text(
                                text = profile?.name ?: username,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = username,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { followSheetDirection = FollowListDirection.FOLLOWERS }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = profile?.followersCountLocal?.toString() 
                                    ?: if (followersState.users.isNotEmpty()) followersState.users.size.toString() 
                                    else if (!followersState.isLoading && !followersState.isRefreshing) "0" else "-",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.profile_followers),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { followSheetDirection = FollowListDirection.FOLLOWING }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = profile?.followingCountLocal?.toString() 
                                    ?: if (followingState.users.isNotEmpty()) followingState.users.size.toString() 
                                    else if (!followingState.isLoading && !followingState.isRefreshing) "0" else "-",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.profile_following),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        profileLayout.visibleSections.forEach { section ->
            when (section) {
                com.ferlagod.rocinante.utils.ProfileSection.READING_STATS -> {
                    readingStats?.let { stats ->
                        item {
                            com.ferlagod.rocinante.ui.components.ReadingStatsCard(
                                stats = stats,
                                currentYear = currentYear,
                                modifier = Modifier.padding(top = 12.dp),
                                onFixMissingPages = { showMissingPages = true },
                                onFixMissingDates = { showMissingDates = true },
                                onYearClick = {
                                    onOpenFilter(com.ferlagod.rocinante.utils.ShelfFilter.Year(it))
                                },
                                onMonthClick = { y, m ->
                                    onOpenFilter(com.ferlagod.rocinante.utils.ShelfFilter.Month(y, m))
                                },
                                showReadingPace = profile?.readingGoal == null,
                                selectedYear = selectedStatsYear,
                                availableYears = availableStatsYears,
                                onSelectYear = { selectedStatsYear = it },
                                onShareClick = { showYearInReviewDialog = true }
                            )
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.CURRENTLY_READING -> {
                    if (readingBooks.isNotEmpty()) {
                        item {
                            ProfileBookCoverRow(
                                title = stringResource(R.string.profile_currently_reading),
                                books = readingBooks,
                                onBookClick = openBook
                            )
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.TO_READ -> {
                    if (toReadBooks.isNotEmpty()) {
                        item {
                            ProfileBookCoverRow(
                                title = stringResource(R.string.shelf_to_read_title),
                                books = toReadBooks,
                                onBookClick = openBook
                            )
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.BIO -> {
                    item {
                        OutlinedCard(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.profile_bio_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = cleanSummary.ifBlank {
                                        stringResource(R.string.profile_bio_empty)
                                    },
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.READING_GOAL -> {
                    profile?.readingGoal?.let { goal ->
                        item {
                            // Con contorno, igual que las tarjetas de estadísticas: el reto de lectura
                            // muestra cifras del mismo tipo y debe leerse como parte del mismo grupo.
                            OutlinedCard(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.EmojiEvents,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.profile_reading_goal_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    val progressRatio = if (goal.max > 0) (goal.value.toFloat() / goal.max.toFloat()).coerceIn(0f, 1f) else 0f
                                    // La barra del reto cuenta lo leído este año; tocarla lleva
                                    // a esos libros. Mismo sitio y mismo tamaño que antes.
                                    LinearProgressIndicator(
                                        progress = { progressRatio },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable {
                                                onOpenFilter(
                                                    com.ferlagod.rocinante.utils.ShelfFilter.Year(currentYear)
                                                )
                                            },
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = stringResource(R.string.profile_reading_goal_progress, goal.value, goal.max),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    readingStats?.let { stats ->
                                        com.ferlagod.rocinante.ui.components.ReadingGoalPaceSection(
                                            stats = stats,
                                            booksAheadOfSchedule = com.ferlagod.rocinante.utils.ReadingGoalPace
                                                .booksAheadOfSchedule(goal.value, goal.max, today),
                                            onFixMissingDates = { showMissingDates = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.TOP_RATED -> {
                    if (topRated.isNotEmpty()) {
                        item {
                            ProfileTopRatedCard(
                                books = topRated,
                                onBookClick = openBook
                            )
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.TOP_AUTHORS -> {
                    readingStats?.let { stats ->
                        item {
                            com.ferlagod.rocinante.ui.components.TopAuthorsCard(
                                stats = stats,
                                onFixMissingAuthors = { showMissingAuthors = true },
                                onAuthorClick = onOpenAuthor
                            )
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.READING_EXTREMES -> {
                    readingStats?.let { stats ->
                        if (stats.hasExtremes) {
                            item {
                                ProfileReadingExtremesCard(
                                    fastest = stats.fastestRead,
                                    slowest = stats.slowestRead,
                                    longest = stats.longestBook,
                                    shortest = stats.shortestBook,
                                    onBookClick = openBook
                                )
                            }
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.RATINGS -> {
                    readingStats?.let { stats ->
                        item {
                            com.ferlagod.rocinante.ui.components.RatingsCard(
                                stats = stats,
                                onRatingClick = {
                                    onOpenFilter(com.ferlagod.rocinante.utils.ShelfFilter.Rating(it))
                                },
                                onFixMissingRatings = { showMissingRatings = true }
                            )
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.LANGUAGES -> {
                    readingStats?.let { stats ->
                        item {
                            com.ferlagod.rocinante.ui.components.LanguagesCard(
                                stats = stats,
                                onLanguageClick = {
                                    onOpenFilter(com.ferlagod.rocinante.utils.ShelfFilter.Language(it))
                                },
                                onFixMissing = { showMissingLanguage = true }
                            )
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.FORMATS -> {
                    readingStats?.let { stats ->
                        item {
                            com.ferlagod.rocinante.ui.components.FormatsCard(
                                stats = stats,
                                onFormatClick = {
                                    onOpenFilter(com.ferlagod.rocinante.utils.ShelfFilter.Format(it))
                                },
                                onFixMissing = { showMissingFormat = true }
                            )
                        }
                    }
                }
                com.ferlagod.rocinante.utils.ProfileSection.SUGGESTED_USERS -> {
                    if (suggestedUsers.isNotEmpty()) {
                        item {
                            OutlinedCard(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text(
                                        text = stringResource(R.string.profile_who_to_follow),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    androidx.compose.foundation.lazy.LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        items(suggestedUsers, key = { it.handle.ifEmpty { it.profileUrl } }) { user ->
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(100.dp)
                                                    .clickable { selectedSuggestedUser = user }
                                                    .padding(4.dp)
                                            ) {
                                                if (user.avatarUrl.isNotEmpty()) {
                                                    AsyncImage(
                                                        model = user.avatarUrl,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(64.dp).clip(CircleShape),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Default.Person,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(64.dp).clip(CircleShape)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = user.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = user.handle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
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
        }

        // Ajustes de la propia página, al final del todo: se usa una vez y no debe competir
        // con el contenido.
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(onClick = { showLayoutDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_edit_layout))
                }
            }
        }
    }

    if (showLayoutDialog) {
        com.ferlagod.rocinante.ui.components.ProfileLayoutDialog(
            initialLayout = profileLayout,
            onDismiss = { showLayoutDialog = false },
            onSave = { updated ->
                showLayoutDialog = false
                coroutineScope.launch { settingsPreferences.setProfileLayout(updated.encode()) }
            }
        )
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showEditDialog = false },
            title = { Text(stringResource(R.string.profile_edit_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text(stringResource(R.string.profile_edit_name_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSubmitting,
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editSummary,
                        onValueChange = { editSummary = it },
                        label = { Text(stringResource(R.string.profile_edit_bio_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp),
                        enabled = !isSubmitting,
                        maxLines = 6
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isSubmitting = true
                        coroutineScope.launch {
                            try {
                                val csrfToken = cookieJar?.currentCsrfToken() ?: ""
                                val response = api.editProfile(editName, editSummary, csrfToken)
                                if (com.ferlagod.rocinante.utils.BookWyrmUtils.isOkRedirect(response) || response.code() == 201) {
                                    com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.profile_updated))
                                    showEditDialog = false
                                    refreshTrigger++
                                    onProfileUpdated(editName, editSummary)
                                } else {
                                    Toast.makeText(context, context.getString(R.string.profile_server_error, response.code().toString()), Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                Toast.makeText(context, context.getString(R.string.profile_network_error, e.message), Toast.LENGTH_LONG).show()
                            } finally {
                                isSubmitting = false
                            }
                        }
                    },
                    enabled = !isSubmitting
                ) {
                    Text(if (isSubmitting) stringResource(R.string.profile_edit_saving) else stringResource(R.string.profile_edit_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditDialog = false },
                    enabled = !isSubmitting
                ) {
                    Text(stringResource(R.string.profile_edit_cancel))
                }
            }
        )
    }
}

/**
 * Diálogo interactivo que muestra los detalles de una publicación o actividad específica,
 * permitiendo al usuario visualizar las respuestas existentes y redactar una nueva respuesta.
 *
 * @param activity La actividad principal a visualizar.
 * @param onDismiss Callback ejecutado para cerrar el diálogo.
 * @param onReply Callback ejecutado para procesar y enviar la respuesta escrita por el usuario.
 * @param isLoading Indica si el diálogo se encuentra en proceso de cargar respuestas adicionales.
 * @param replies Lista de actividades que son respuesta a la publicación principal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityDetailsDialog(
    item: TimelineUiItem,
    currentUserProfile: BookWyrmProfile?,
    username: String,
    instanceUrl: String,
    api: com.ferlagod.rocinante.data.api.BookWyrmApi,
    isLiked: Boolean,
    isBoosted: Boolean,
    onLikeClick: () -> Unit,
    onBoostClick: () -> Unit,
    onShareClick: () -> Unit,
    onReplySubmit: (String, (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onBookClick: (String, String?) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current

    val displayAvatarUrl = item.actorAvatarUrl?.takeIf { it.isNotEmpty() } ?: currentUserProfile?.icon?.url
    val displayName = item.actorName.takeIf { it.isNotEmpty() } ?: currentUserProfile?.name ?: stringResource(R.string.activity_unknown_user)

    AlertDialog(
        onDismissRequest = { onDismiss() },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = displayAvatarUrl,
                        contentDescription = stringResource(R.string.profile_avatar_desc),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(text = displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(text = HtmlUtils.formatPublishedDate(item.published) ?: stringResource(R.string.date_unknown), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                
                // El tipo traducido, como en la tarjeta: antes salía el de ActivityPub a pelo
                // («Comment», «Quotation») en cualquier idioma.
                Text(text = item.actionLabel ?: getActivityContext(item.type).first, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                
                var isTextExpanded by remember { mutableStateOf(false) }
                var hasVisualOverflow by remember { mutableStateOf(false) }

                if (!item.bookCoverUrl.isNullOrEmpty() || !item.bookUrl.isNullOrEmpty()) {
                    ActivityBookRow(item = item, onBookClick = onBookClick, coverWidth = 72.dp)
                }

                SpoilerGate(warning = item.contentWarning, key = "detail_${item.listKey}") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = item.content.ifBlank { stringResource(R.string.text_no_content) },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = if (isTextExpanded) Int.MAX_VALUE else 6,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        onTextLayout = { textLayoutResult ->
                            if (textLayoutResult.hasVisualOverflow && !isTextExpanded) {
                                hasVisualOverflow = true
                            }
                        }
                    )
                    if (hasVisualOverflow && !isTextExpanded) {
                        Text(
                            text = stringResource(R.string.text_see_more),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { isTextExpanded = true }
                                .padding(top = 4.dp, bottom = 4.dp)
                        )
                    }
                }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onLikeClick) {
                        Icon(
                            imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = stringResource(R.string.activity_like),
                            tint = if (isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (isLiked) stringResource(R.string.activity_liked_by_me) else stringResource(R.string.activity_like_action),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    if (item.type != "Review") {
                        IconButton(onClick = onBoostClick) {
                            Icon(
                                imageVector = Icons.Default.Repeat,
                                contentDescription = stringResource(R.string.activity_boost),
                                tint = if (isBoosted) com.ferlagod.rocinante.ui.theme.RocinanteColors.boost else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(onClick = onShareClick) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.share_action),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                var replyText by remember { mutableStateOf("") }
                var isReplying by remember { mutableStateOf(false) }

                Text(
                    text = stringResource(R.string.activity_reply),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    placeholder = { Text(stringResource(R.string.activity_reply_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                    enabled = !isReplying
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = {
                            if (replyText.isNotBlank()) {
                                isReplying = true
                                onReplySubmit(replyText) { success ->
                                    isReplying = false
                                    if (success) {
                                        replyText = ""
                                        com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.activity_reply_success))
                                    } else {
                                        Toast.makeText(context, context.getString(R.string.activity_reply_error), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        enabled = replyText.isNotBlank() && !isReplying
                    ) {
                        Text(if (isReplying) stringResource(R.string.post_btn_sending) else stringResource(R.string.activity_reply))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { onDismiss() }) {
                Text(stringResource(R.string.activity_close_panel))
            }
        }
    )
}

/**
 * Bloque del perfil con los libros mejor valorados. Al tocar uno se abre su ficha, igual
 * que en las filas de portadas del perfil.
 */
/**
 * La lectura más rápida, la más lenta, y los extremos de longitud (libro más largo y más corto).
 */
@Composable
private fun ProfileReadingExtremesCard(
    fastest: com.ferlagod.rocinante.utils.ReadingStats.ReadSpan?,
    slowest: com.ferlagod.rocinante.utils.ReadingStats.ReadSpan?,
    longest: com.ferlagod.rocinante.utils.ReadingStats.BookPagesSpan? = null,
    shortest: com.ferlagod.rocinante.utils.ReadingStats.BookPagesSpan? = null,
    onBookClick: (com.ferlagod.rocinante.data.model.ShelfBookItem) -> Unit
) {
    data class ExtremeRowItem(
        val label: String,
        val book: com.ferlagod.rocinante.data.model.ShelfBookItem,
        val valueText: String
    )
    val numberFormat = remember { java.text.NumberFormat.getIntegerInstance() }
    val items = buildList {
        if (fastest != null) {
            add(
                ExtremeRowItem(
                    label = stringResource(R.string.profile_reading_fastest),
                    book = fastest.book,
                    valueText = pluralStringResource(R.plurals.reading_days, fastest.days, fastest.days)
                )
            )
        }
        if (slowest != null) {
            add(
                ExtremeRowItem(
                    label = stringResource(R.string.profile_reading_slowest),
                    book = slowest.book,
                    valueText = pluralStringResource(R.plurals.reading_days, slowest.days, slowest.days)
                )
            )
        }
        if (longest != null && shortest != null && longest.pages != shortest.pages) {
            add(
                ExtremeRowItem(
                    label = stringResource(R.string.profile_reading_longest),
                    book = longest.book,
                    valueText = "${numberFormat.format(longest.pages)} págs."
                )
            )
            add(
                ExtremeRowItem(
                    label = stringResource(R.string.profile_reading_shortest),
                    book = shortest.book,
                    valueText = "${numberFormat.format(shortest.pages)} págs."
                )
            )
        }
    }

    if (items.isEmpty()) return

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                text = stringResource(R.string.profile_reading_extremes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            items.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onBookClick(item.book) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val coverModifier = Modifier
                        .width(40.dp)
                        .height(60.dp)
                        .clip(MaterialTheme.shapes.small)
                    val coverUrl = item.book.cover?.url
                    if (!coverUrl.isNullOrEmpty()) {
                        AsyncImage(
                            model = coverUrl,
                            contentDescription = item.book.title
                                ?: stringResource(R.string.book_cover_desc),
                            modifier = coverModifier,
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = coverModifier
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = item.book.title
                                    ?: stringResource(R.string.book_cover_desc),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = item.book.title ?: stringResource(R.string.book_no_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = item.valueText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Diálogo para revisar y compartir los hitos del año o historial (Year in Review)
 * con publicación directa a BookWyrm o al selector de compartir del sistema.
 */
@Composable
private fun YearInReviewDialog(
    stats: com.ferlagod.rocinante.utils.ReadingStats,
    yearLabel: String,
    onDismiss: () -> Unit,
    onShareExternal: (String) -> Unit,
    onPostToBookWyrm: (String) -> Unit
) {
    val numberFormat = remember { java.text.NumberFormat.getIntegerInstance() }
    val topAuthorText = stats.topAuthors.firstOrNull()?.let {
        stringResource(R.string.profile_stats_share_top_author, it.name, it.count)
    } ?: ""
    val topRatedText = stats.fastestRead?.let {
        stringResource(
            R.string.profile_stats_share_top_rated,
            it.book.title ?: "",
            String.format(java.util.Locale.getDefault(), "%.1f", stats.averageRating ?: 5.0)
        )
    } ?: ""
    val avgDaysText = stats.avgReadingDaysThisYear?.let { numberFormat.format(it.roundToInt()) } ?: "–"
    val avgPages = stats.avgPagesPerBookThisYear?.roundToInt() ?: stats.avgPagesPerBook?.roundToInt() ?: 0

    val booksCount = if (stats.filterYear != null) stats.totalBooks else stats.booksThisYear
    val pagesCount = if (stats.filterYear != null) stats.totalPages else stats.pagesThisYear

    val shareText = stringResource(
        R.string.profile_stats_share_content,
        yearLabel,
        booksCount,
        numberFormat.format(pagesCount),
        avgDaysText,
        avgPages,
        topAuthorText,
        topRatedText
    )

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.profile_stats_share_title, yearLabel),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "📚 $booksCount ${stringResource(R.string.profile_stats_books).lowercase()}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "📄 ${numberFormat.format(pagesCount)} págs.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (avgPages > 0) {
                            Text(
                                text = "📏 ~${avgPages} págs./libro  ·  ⏱️ ${avgDaysText} días/libro",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (stats.topAuthors.isNotEmpty()) {
                            val author = stats.topAuthors.first()
                            Text(
                                text = "✍️ Autor/a top: ${author.name} (${author.count})",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        if (stats.longestBook != null) {
                            Text(
                                text = "📖 Más largo: ${stats.longestBook.book.title} (${stats.longestBook.pages} págs.)",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(
                onClick = { onPostToBookWyrm(shareText) }
            ) {
                Text(stringResource(R.string.profile_stats_share_post_bookwyrm))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                androidx.compose.material3.TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
                androidx.compose.material3.FilledTonalButton(
                    onClick = { onShareExternal(shareText) }
                ) {
                    Text(stringResource(R.string.profile_stats_share_external))
                }
            }
        }
    )
}

@Composable
private fun ProfileTopRatedCard(
    books: List<com.ferlagod.rocinante.utils.ReadingStatsCalculator.TopRatedBook>,
    onBookClick: (com.ferlagod.rocinante.data.model.ShelfBookItem) -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                text = stringResource(R.string.profile_top_rated),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            books.forEachIndexed { index, entry ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onBookClick(entry.book) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val coverModifier = Modifier
                        .width(40.dp)
                        .height(60.dp)
                        .clip(MaterialTheme.shapes.small)
                    val coverUrl = entry.book.cover?.url
                    if (!coverUrl.isNullOrEmpty()) {
                        AsyncImage(
                            model = coverUrl,
                            contentDescription = entry.book.title ?: stringResource(R.string.book_cover_desc),
                            modifier = coverModifier,
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = coverModifier.background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = entry.book.title ?: stringResource(R.string.book_cover_desc),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.book.title ?: stringResource(R.string.book_no_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        com.ferlagod.rocinante.ui.components.RatingStars(rating = entry.rating)
                    }
                }
            }
        }
    }
}

/**
 * Fila horizontal de portadas para el perfil ("Leyendo actualmente", "Por leer"…).
 * Solo portada: el título y el resto de datos están a un toque de distancia, en la ficha.
 */
@Composable
private fun ProfileBookCoverRow(
    title: String,
    books: List<com.ferlagod.rocinante.data.model.ShelfBookItem>,
    onBookClick: (com.ferlagod.rocinante.data.model.ShelfBookItem) -> Unit
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 8.dp)
    )
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(books) { book ->
            val coverModifier = Modifier
                .width(90.dp)
                .height(135.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable { onBookClick(book) }
            val coverUrl = book.cover?.url
            if (!coverUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = book.title ?: stringResource(R.string.book_cover_desc),
                    modifier = coverModifier,
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = coverModifier.background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = book.title ?: stringResource(R.string.book_cover_desc),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
