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
package com.ferlagod.rocinante.ui.screens.settings


import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import com.ferlagod.rocinante.ui.theme.ParchmentLightScheme
import com.ferlagod.rocinante.ui.theme.ParchmentDarkScheme
import com.ferlagod.rocinante.ui.theme.LightColorScheme
import com.ferlagod.rocinante.ui.theme.LibraryLightScheme
import com.ferlagod.rocinante.ui.theme.LibraryDarkScheme
import com.ferlagod.rocinante.ui.theme.DarkColorScheme
import com.ferlagod.rocinante.data.local.AppPalette
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.ferlagod.rocinante.R
import com.ferlagod.rocinante.R.string.settings_clear_cache_desc
import com.ferlagod.rocinante.R.string.settings_version
import com.ferlagod.rocinante.data.local.SettingsPreferences
import com.ferlagod.rocinante.data.local.ThemeMode

/**
 * Pantalla principal de ajustes y configuración de la aplicación.
 * Permite al usuario modificar preferencias visuales, opciones de comportamiento,
 * gestionar notificaciones y cerrar la sesión activa.
 *
 * @param username Nombre del usuario autenticado actualmente, utilizado para advertencias de confirmación.
 * @param onBack Callback para retroceder a la pantalla anterior en la navegación.
 * @param onLogout Callback ejecutado al confirmar el cierre de sesión.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoilApi::class)
@Composable
fun SettingsScreen(
    username: String,
    onBack: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val settingsPreferences = remember { SettingsPreferences(context) }
    val viewModel: SettingsViewModel = androidx.hilt.navigation.compose.hiltViewModel()

    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }

    // Notifications permission state
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            hasNotificationPermission = isGranted
            if (isGranted && settingsState.reminderEnabled) {
                com.ferlagod.rocinante.workers.ReminderManager.schedule(context, settingsState.reminderHour, settingsState.reminderMinute)
                com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.reminder_activated_toast))
            } else if (!isGranted) {
                viewModel.setReminderEnabled(false)
                com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.permission_denied_toast))
            }
        }
    )

    val snackbarHost = remember { androidx.compose.material3.SnackbarHostState() }
    com.ferlagod.rocinante.ui.components.RegisterSnackbarHost(snackbarHost)
    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHost) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Apariencia
            item {
                SettingsGroup(stringResource(R.string.settings_appearance)) {
                    ThemeSelector(
                        currentTheme = settingsState.themeMode,
                        onThemeSelected = { viewModel.setThemeMode(it) }
                    )
                    PaletteSelector(
                        // Con los colores del fondo de pantalla puestos no se ve ninguna paleta propia.
                        selected = settingsState.palette.takeUnless {
                            settingsState.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        },
                        onSelected = { viewModel.setPalette(it) }
                    )
                    // Material You solo existe desde Android 12: antes no hay nada que elegir.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SettingsSwitch(
                            title = stringResource(R.string.settings_dynamic_color),
                            subtitle = stringResource(R.string.settings_dynamic_color_desc),
                            icon = Icons.Outlined.Palette,
                            checked = settingsState.dynamicColor,
                            onCheckedChange = { viewModel.setDynamicColor(it) }
                        )
                    }
                    SettingsSwitch(
                        title = stringResource(R.string.settings_pure_black),
                        subtitle = stringResource(R.string.settings_pure_black_desc),
                        icon = Icons.Outlined.DarkMode,
                        checked = settingsState.pureBlack,
                        onCheckedChange = { viewModel.setPureBlack(it) }
                    )
                    SettingsItem(
                        title = stringResource(R.string.settings_language),
                        // El nombre del idioma en sí mismo («Español», «Dansk»), no su código («es-ES»).
                        subtitle = AppCompatDelegate.getApplicationLocales().get(0)?.let { locale ->
                            locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
                        } ?: stringResource(R.string.settings_theme_system),
                        icon = Icons.Outlined.Translate,
                        onClick = { showLanguageDialog = true }
                    )
                }
            }

            // Notificaciones
            item {
                SettingsGroup(stringResource(R.string.settings_notifications)) {
                    SettingsSwitch(
                        title = stringResource(R.string.settings_notifications),
                        subtitle = stringResource(R.string.settings_notifications_desc),
                        icon = Icons.Outlined.Notifications,
                        checked = settingsState.reminderEnabled,
                        onCheckedChange = { checked ->
                            viewModel.setReminderEnabled(checked)
                            if (checked) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    com.ferlagod.rocinante.workers.ReminderManager.schedule(context, settingsState.reminderHour, settingsState.reminderMinute)
                                    com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.reminder_activated_toast))
                                }
                            } else {
                                com.ferlagod.rocinante.workers.ReminderManager.cancel(context)
                                com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.notifications_disabled_toast))
                            }
                        }
                    )
                }
            }

            // Comportamiento
            item {
                SettingsGroup(stringResource(R.string.settings_behavior)) {
                    SettingsSwitch(
                        title = stringResource(R.string.settings_open_links),
                        subtitle = stringResource(R.string.settings_open_links_desc),
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        checked = settingsState.openLinksExternally,
                        onCheckedChange = { viewModel.setOpenLinksExternally(it) }
                    )
                    SettingsItem(
                        title = stringResource(R.string.settings_clear_cache),
                        subtitle = stringResource(settings_clear_cache_desc),
                        icon = Icons.Outlined.CleaningServices,
                        onClick = {
                            context.imageLoader.diskCache?.clear()
                            context.imageLoader.memoryCache?.clear()
                            com.ferlagod.rocinante.ui.components.AppMessages.show(context, context.getString(R.string.settings_cache_cleared))
                        }
                    )
                }
            }

            // Acerca de
            item {
                SettingsGroup(stringResource(R.string.settings_about)) {
                    val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                    SettingsItem(
                        title = stringResource(settings_version),
                        subtitle = "${packageInfo.versionName} (${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(packageInfo)})",
                        icon = Icons.Outlined.Info,
                        onClick = null
                    )
                    SettingsItem(
                        title = stringResource(R.string.settings_developer),
                        subtitle = "ferlagod",
                        icon = Icons.Outlined.Person,
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.ferlagod.eu/")))
                        }
                    )
                    SettingsItem(
                        title = stringResource(R.string.settings_website),
                        subtitle = "rocinante-app.eu",
                        icon = Icons.Outlined.Language,
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://rocinante-app.eu/")))
                        }
                    )
                    SettingsItem(
                        title = stringResource(R.string.settings_rate),
                        subtitle = stringResource(R.string.settings_rate_desc),
                        icon = Icons.Outlined.StarOutline,
                        onClick = {
                            // Se abre la ficha de Google Play; si no está instalada, la web de Play
                            val pkg = "com.ferlagod.rocinante"
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
                                        .setPackage("com.android.vending")
                                )
                            } catch (_: android.content.ActivityNotFoundException) {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                                )
                            }
                        }
                    )
                    SettingsItem(
                        title = stringResource(R.string.settings_donate),
                        icon = ImageVector.vectorResource(R.drawable.ic_liberapay),
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://liberapay.com/ferlagod./")))
                        }
                    )
                }
            }

            // Cuenta
            item {
                SettingsGroup(stringResource(R.string.settings_account)) {
                    SettingsItem(
                        title = stringResource(R.string.settings_logout),
                        subtitle = stringResource(R.string.settings_logout_desc),
                        icon = Icons.AutoMirrored.Outlined.Logout,
                        titleColor = MaterialTheme.colorScheme.error,
                        iconTint = MaterialTheme.colorScheme.error,
                        onClick = { showLogoutDialog = true }
                    )
                }
            }
        }
    }

    if (showLanguageDialog) {
        LanguageDialog(
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(stringResource(R.string.settings_logout)) },
            text = { Text(stringResource(R.string.settings_logout_confirm, username)) },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    onLogout()
                }) {
                    Text(stringResource(R.string.settings_logout_confirm_btn), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(stringResource(R.string.settings_logout_cancel))
                }
            }
        )
    }
}

/**
 * Sección de ajustes: un título y, debajo, sus filas dentro de una tarjeta redondeada.
 *
 * @param title Título de la sección.
 * @param content Filas de la sección.
 */
@Composable
fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column {
        SettingsSectionTitle(title)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

/**
 * Componente visual que muestra un título de sección dentro de la pantalla de ajustes.
 * @param title Texto del título a mostrar.
 */
@Composable
fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
    )
}

/**
 * Icono de la columna izquierda de una fila de ajustes.
 */
@Composable
private fun SettingsIcon(icon: ImageVector, tint: Color) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(24.dp)
    )
    Spacer(modifier = Modifier.width(16.dp))
}

/**
 * Título y subtítulo de una fila de ajustes.
 */
@Composable
private fun RowScope.SettingsTexts(title: String, subtitle: String?, titleColor: Color) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = titleColor
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Elemento de configuración genérico clicable con un icono, título, subtítulo y una acción opcional.
 *
 * @param title Título principal del ajuste.
 * @param subtitle Descripción secundaria del ajuste.
 * @param icon Icono principal a mostrar.
 * @param titleColor Color del título.
 * @param iconTint Color del icono.
 * @param onClick Acción a realizar al pulsar el elemento; sin ella la fila no es pulsable.
 */
@Composable
fun SettingsItem(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null, onClick = { onClick?.invoke() })
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) SettingsIcon(icon, iconTint)
        SettingsTexts(title, subtitle, titleColor)
        if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/**
 * Ajuste tipo interruptor (Switch) para opciones booleanas (ej. mostrar notificaciones).
 *
 * @param title Título del ajuste.
 * @param subtitle Descripción del ajuste.
 * @param icon Icono principal.
 * @param checked Estado actual del interruptor.
 * @param onCheckedChange Callback ejecutado cuando se cambia el estado.
 */
@Composable
fun SettingsSwitch(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) SettingsIcon(icon, MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsTexts(title, subtitle, MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.primary,
                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
            )
        )
    }
}

/**
 * Selector de tema de la aplicación (Sistema, Claro, Oscuro) como botones segmentados.
 *
 * @param currentTheme Tema actualmente seleccionado.
 * @param onThemeSelected Callback al seleccionar un nuevo tema.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSelector(
    currentTheme: ThemeMode,
    onThemeSelected: (ThemeMode) -> Unit
) {
    val options = listOf(
        ThemeMode.SYSTEM to R.string.settings_theme_system,
        ThemeMode.LIGHT to R.string.settings_theme_light,
        ThemeMode.DARK to R.string.settings_theme_dark
    )
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        options.forEachIndexed { index, (mode, textRes) ->
            SegmentedButton(
                selected = currentTheme == mode,
                onClick = { onThemeSelected(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size)
            ) {
                Text(stringResource(textRes), maxLines = 1)
            }
        }
    }
}

/**
 * Diálogo para seleccionar el idioma de la interfaz de la aplicación.
 * Permite cambiar la configuración regional (Locale) dinámicamente.
 *
 * @param onDismiss Callback ejecutado al cerrar el diálogo.
 */
@Composable
fun LanguageDialog(onDismiss: () -> Unit) {
    val languages = listOf(
        "" to stringResource(R.string.settings_theme_system),
        "es" to "Español",
        "en" to "English",
        "gl" to "Galego",
        "ca" to "Català",
        "fr" to "Français",
        "de" to "Deutsch",
        "it" to "Italiano",
        "pt" to "Português",
        "nl" to "Nederlands",
        "pl" to "Polski",
        "ro" to "Română",
        "cs" to "Čeština",
        "sv" to "Svenska",
        "el" to "Ελληνικά",
        "fi" to "Suomi",
        "uk" to "Українська",
        "da" to "Dansk"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_language)) },
        text = {
            LazyColumn {
                items(languages.size) { index ->
                    val (tag, name) = languages[index]
                    Text(
                        text = if (tag.isEmpty()) stringResource(R.string.settings_theme_system) else name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                AppCompatDelegate.setApplicationLocales(
                                    if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                                    else LocaleListCompat.forLanguageTags(tag)
                                )
                                onDismiss()
                            }
                            .padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_logout_cancel))
            }
        }
    )
}

// WorkManager functions removed, using ReminderManager instead

/**
 * Selector de la paleta propia de la app: una muestra redonda por paleta, con los colores que
 * tendrá en el modo (claro u oscuro) que se está viendo ahora.
 *
 * @param selected Paleta en uso, o null si mandan los colores del fondo de pantalla.
 * @param onSelected Callback al elegir una paleta.
 */
@Composable
fun PaletteSelector(
    selected: AppPalette?,
    onSelected: (AppPalette) -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val options = listOf(
        Triple(AppPalette.ROCINANTE, R.string.palette_rocinante, if (isDark) DarkColorScheme else LightColorScheme),
        Triple(AppPalette.PARCHMENT, R.string.palette_parchment, if (isDark) ParchmentDarkScheme else ParchmentLightScheme),
        Triple(AppPalette.LIBRARY, R.string.palette_library, if (isDark) LibraryDarkScheme else LibraryLightScheme)
    )
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.settings_palette),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            options.forEach { (palette, nameRes, scheme) ->
                val isSelected = palette == selected
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelected(palette) }
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // Fondo de la paleta con su color principal en el centro.
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHighest)
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(scheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(nameRes),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
