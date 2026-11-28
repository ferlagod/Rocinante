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
package com.ferlagod.rocinante.ui.screens.notifications

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.IconButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import coil.compose.AsyncImage
import com.ferlagod.rocinante.R
import com.ferlagod.rocinante.data.api.BookWyrmApi
import com.ferlagod.rocinante.data.model.NotificationUiItem

/**
 * Pestaña principal de notificaciones para la pantalla de inicio.
 * Muestra una lista de notificaciones con soporte para Pull-to-refresh y maneja
 * los diferentes estados de carga (Loading, Error, Success, Empty).
 *
 * @param api Cliente de BookWyrm configurado para la sesión actual.
 * @param instanceUrl URL base de la instancia.
 * @param onUrlClicked Callback ejecutado al hacer clic en un enlace (permalink) de notificación.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsTab(
    api: BookWyrmApi,
    instanceUrl: String,
    onItemClicked: (NotificationUiItem) -> Unit,
    // Aceptar (true) o rechazar (false) una solicitud de seguimiento desde la propia tarjeta.
    // Devuelve por el callback si salió bien, para quitar los botones.
    onRespondFollowRequest: ((NotificationUiItem, Boolean, (Boolean) -> Unit) -> Unit)? = null
) {
    val viewModel: NotificationsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val state by viewModel.state.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    val announcements by viewModel.announcements.collectAsState()

    val context = LocalContext.current
    var isClearing by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    // Solicitudes ya contestadas desde la tarjeta (id → aceptada), y las que están en ello.
    var answeredRequests by remember { mutableStateOf(mapOf<String, Boolean>()) }
    var busyRequests by remember { mutableStateOf(setOf<String>()) }

    // Aviso de novedades de la versión. Va aquí y no dentro de la lista de notificaciones: esa
    // es la del servidor —el botón de vaciar la borra entera— y una tarjeta con avatar y
    // remitente haría pasar por persona lo que dice la propia app.
    val settingsPreferences = remember(context) {
        com.ferlagod.rocinante.data.local.SettingsPreferences(context)
    }
    val settingsState by settingsPreferences.settingsFlow.collectAsState(
        initial = com.ferlagod.rocinante.data.local.SettingsData()
    )
    val coroutineScope = rememberCoroutineScope()
    var showChangelog by remember { mutableStateOf(false) }
    val showNews = settingsState.newsSeenVersion !=
        com.ferlagod.rocinante.ui.components.Changelog.CURRENT_VERSION

    fun markNewsSeen() {
        coroutineScope.launch {
            settingsPreferences.setNewsSeenVersion(
                com.ferlagod.rocinante.ui.components.Changelog.CURRENT_VERSION
            )
        }
    }

    // Leerlas no las quita de en medio: el aviso se va cuando se dice que se vaya, con la ×.
    // Así se pueden volver a abrir las veces que haga falta.
    if (showChangelog) {
        com.ferlagod.rocinante.ui.components.ChangelogDialog(
            onDismiss = { showChangelog = false }
        )
    }

    // Vaciar borra en la instancia y no tiene vuelta atrás: se pregunta antes. Antes era el
    // botón flotante, lo más a mano de la pantalla, y bastaba un toque sin querer.
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
            title = { Text(stringResource(R.string.notifications_clear_confirm_title)) },
            text = { Text(stringResource(R.string.notifications_clear_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    isClearing = true
                    viewModel.clearAllNotifications(api) { result ->
                        isClearing = false
                        val message = if (result.success) {
                            context.getString(R.string.notifications_cleared)
                        } else {
                            context.getString(R.string.error_generic, result.detail)
                        }
                        com.ferlagod.rocinante.ui.components.AppMessages.show(context, message)
                    }
                }) {
                    Text(
                        stringResource(R.string.notifications_clear_confirm_btn),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.progress_btn_cancel))
                }
            }
        )
    }

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize()
    ) {
        // Todo dentro de una sola lista que se desplaza: así tirar hacia abajo recarga también
        // con la lista vacía o con un error, que era justo cuando más falta hacía y no iba.
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showNews) {
                item(key = "news") {
                    AppNewsCard(
                        onOpen = { showChangelog = true },
                        onDismiss = { markNewsSeen() }
                    )
                }
            }
            items(announcements, key = { "announcement_${it.id}" }) { announcement ->
                com.ferlagod.rocinante.ui.components.ServerAnnouncementCard(
                    announcement = announcement,
                    onDismiss = { viewModel.dismissAnnouncement(announcement.id) }
                )
            }
            when (val s = state) {
                is NotificationsState.Loading -> item(key = "loading") {
                    Box(
                        modifier = Modifier.fillParentMaxHeight(0.7f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is NotificationsState.Error -> item(key = "error") {
                    NotificationsMessage(
                        icon = Icons.Default.CloudOff,
                        title = stringResource(R.string.notifications_error_title),
                        body = s.message,
                        actionLabel = stringResource(R.string.notifications_retry),
                        onAction = { viewModel.refresh() }
                    )
                }
                is NotificationsState.Success -> {
                    if (s.notifications.isEmpty()) {
                        item(key = "empty") {
                            NotificationsMessage(
                                icon = Icons.Default.Notifications,
                                title = stringResource(R.string.notifications_empty_title),
                                body = stringResource(R.string.notifications_empty_body)
                            )
                        }
                    } else {
                        // Vaciar, arriba y discreto: es algo que se hace de vez en cuando.
                        item(key = "clear") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = { showClearConfirm = true },
                                    enabled = !isClearing
                                ) {
                                    if (isClearing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.DeleteSweep,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.clear_notifications))
                                }
                            }
                        }
                        items(s.notifications, key = { it.id }) { notif ->
                            val canAnswer = onRespondFollowRequest != null &&
                                notif.type == com.ferlagod.rocinante.data.model.NotificationType.FOLLOW_REQUEST &&
                                notif.id !in answeredRequests &&
                                // Varias personas juntas: se contesta a cada una desde su ficha.
                                notif.relatedUsers.size <= 1
                            NotificationItemCard(
                                item = notif,
                                onItemClicked = onItemClicked,
                                requestBusy = notif.id in busyRequests,
                                onRespond = if (canAnswer) { accept ->
                                    busyRequests = busyRequests + notif.id
                                    onRespondFollowRequest?.invoke(notif, accept) { ok ->
                                        busyRequests = busyRequests - notif.id
                                        if (ok) answeredRequests = answeredRequests + (notif.id to accept)
                                    }
                                } else null
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Estado sin notificaciones o con error: icono, explicación y, si la hay, qué hacer. */
@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.NotificationsMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillParentMaxHeight(0.7f)
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            androidx.compose.material3.Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/**
 * Aviso de que la versión instalada trae novedades, arriba de las notificaciones.
 *
 * El diálogo que sale al actualizar se ve una sola vez y quien lo cierra sin leerlo no vuelve a
 * dar con él; desde aquí se puede leer cuando se quiera, y las veces que haga falta. Solo la ×
 * lo quita, y entonces no vuelve hasta la versión siguiente.
 *
 * @param onOpen Abrir las novedades, que siguen aquí después de leerlas.
 * @param onDismiss Quitar el aviso.
 */
@Composable
private fun AppNewsCard(onOpen: () -> Unit, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        R.string.news_card_title,
                        com.ferlagod.rocinante.ui.components.Changelog.CURRENT_VERSION
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.news_card_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.news_card_dismiss)
                )
            }
        }
    }
}

/**
 * Componente visual que representa una única tarjeta de notificación en la lista.
 * Interpreta el HTML y muestra el avatar del usuario, la fecha, y aplica un fondo
 * ligeramente tintado si la notificación no ha sido leída.
 *
 * @param item Datos de la notificación extraídos por scraping.
 * @param onUrlClicked Callback para abrir el permalink de la notificación en el navegador.
 */
@Composable
fun NotificationItemCard(
    item: NotificationUiItem,
    onItemClicked: (NotificationUiItem) -> Unit,
    requestBusy: Boolean = false,
    // Con él, una solicitud de seguimiento lleva sus botones de aceptar y rechazar.
    onRespond: ((Boolean) -> Unit)? = null
) {
    val type = notificationTypeIcon(item.type)
    val unreadDesc = stringResource(R.string.notifications_unread_desc)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onItemClicked(item) }
            .then(
                if (item.isUnread) Modifier.semantics { stateDescription = unreadDesc } else Modifier
            ),
        // Sin leer resalta con el color principal; leída se queda en la superficie de siempre.
        // Antes la sin leer llevaba un azul al 30 % que podía verse más apagado que la leída.
        colors = CardDefaults.cardColors(
            containerColor = if (item.isUnread) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Avatar con el tipo encima, en una esquina: de un vistazo se sabe si es un me
            // gusta, una mención o alguien que te sigue.
            Box {
                if (item.relatedUsers.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                        item.relatedUsers.take(3).forEach { user ->
                            NotificationAvatar(url = user.avatarUrl.takeIf { it.isNotBlank() }, description = user.name, size = 36.dp)
                        }
                    }
                } else {
                    NotificationAvatar(url = item.actorAvatarUrl, description = item.actorName, size = 44.dp)
                }
                if (type != null) {
                    androidx.compose.material3.Surface(
                        shape = CircleShape,
                        color = type.second,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 4.dp, y = 4.dp)
                            .size(20.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = type.first,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.actorName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.weight(1f).widthIn(min = 8.dp))
                    Text(
                        text = item.date,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    if (item.isUnread) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))

                val parsedContent = notificationText(item.content)
                Text(
                    text = parsedContent,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )

                if (onRespond != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Button(
                            onClick = { onRespond(true) },
                            enabled = !requestBusy
                        ) { Text(stringResource(R.string.follow_request_accept)) }
                        androidx.compose.material3.OutlinedButton(
                            onClick = { onRespond(false) },
                            enabled = !requestBusy
                        ) { Text(stringResource(R.string.follow_request_reject)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationAvatar(url: String?, description: String, size: androidx.compose.ui.unit.Dp) {
    if (url != null) {
        AsyncImage(
            model = url,
            contentDescription = description,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Icono y color del tipo de notificación, o null si no se sabe de qué es. */
@Composable
private fun notificationTypeIcon(
    type: com.ferlagod.rocinante.data.model.NotificationType
): Pair<androidx.compose.ui.graphics.vector.ImageVector, androidx.compose.ui.graphics.Color>? {
    val colors = com.ferlagod.rocinante.ui.theme.RocinanteColors
    return when (type) {
        com.ferlagod.rocinante.data.model.NotificationType.FAVORITE -> Icons.Default.Favorite to colors.favourite
        com.ferlagod.rocinante.data.model.NotificationType.BOOST -> Icons.Default.Repeat to colors.boost
        com.ferlagod.rocinante.data.model.NotificationType.REPLY -> Icons.AutoMirrored.Filled.Reply to MaterialTheme.colorScheme.primary
        com.ferlagod.rocinante.data.model.NotificationType.MENTION -> Icons.Default.AlternateEmail to MaterialTheme.colorScheme.primary
        com.ferlagod.rocinante.data.model.NotificationType.FOLLOW -> Icons.Default.PersonAdd to MaterialTheme.colorScheme.tertiary
        com.ferlagod.rocinante.data.model.NotificationType.FOLLOW_REQUEST -> Icons.Default.PersonAdd to MaterialTheme.colorScheme.tertiary
        com.ferlagod.rocinante.data.model.NotificationType.UNKNOWN -> null
    }
}

/**
 * Diálogo que muestra el detalle completo de una notificación.
 * Permite leer todo el contenido y ofrece un botón para abrir el enlace original en el navegador.
 */
@Composable
fun NotificationDetailDialog(
    item: NotificationUiItem,
    onDismiss: () -> Unit,
    onUrlClicked: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (item.actorAvatarUrl != null) {
                    AsyncImage(
                        model = item.actorAvatarUrl,
                        contentDescription = item.actorName,
                        modifier = Modifier.size(40.dp).clip(CircleShape)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp).clip(CircleShape)
                    )
                }
                Column {
                    Text(text = item.actorName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(text = item.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                val parsedContent = notificationText(item.content)
                Text(
                    text = parsedContent,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.book_close)) // "Cerrar"
            }
        }
    )
}

/**
 * El texto de una notificación sin su HTML. Las imágenes que trae (el avatar, iconos) quedan
 * como un carácter de sustitución «￼» que se veía como una cajita delante del texto.
 */
private fun notificationText(html: String): String =
    HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
        .replace("￼", "")
        .replace(Regex("[ \\t]+"), " ")
        .trim()
