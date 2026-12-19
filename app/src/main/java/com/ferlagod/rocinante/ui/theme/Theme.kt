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
package com.ferlagod.rocinante.ui.theme


import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

internal val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight
)

internal val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark
)

/**
 * Tema principal de Compose de la aplicación Rocinante.
 * Configura los esquemas de color (soportando colores dinámicos a partir de Android 12+),
 * la tipografía de texto y el estilo de la barra de estado del sistema.
 *
 * @param darkTheme Determina si el tema oscuro debe aplicarse. Por defecto detecta los ajustes del sistema.
 * @param dynamicColor Indica si se debe intentar usar el tema dinámico (Material You) del dispositivo.
 * @param palette Paleta propia que se usa cuando no hay colores dinámicos.
 * @param content El contenido de la UI que heredará este estilo de diseño.
 */
@Composable
fun RocinanteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Activamos la dinámica de colores de Android 12 para tener el diseño de Google
    dynamicColor: Boolean = true,
    // Negro puro de fondo en el tema oscuro (pantallas OLED).
    pureBlack: Boolean = false,
    // Paleta propia, para cuando no se usan los colores del fondo de pantalla.
    palette: com.ferlagod.rocinante.data.local.AppPalette = com.ferlagod.rocinante.data.local.AppPalette.ROCINANTE,
    content: @Composable () -> Unit
) {
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> when (palette) {
            com.ferlagod.rocinante.data.local.AppPalette.PARCHMENT ->
                if (darkTheme) ParchmentDarkScheme else ParchmentLightScheme
            com.ferlagod.rocinante.data.local.AppPalette.LIBRARY ->
                if (darkTheme) LibraryDarkScheme else LibraryLightScheme
            com.ferlagod.rocinante.data.local.AppPalette.ROCINANTE ->
                if (darkTheme) DarkColorScheme else LightColorScheme
        }
    }
    // El fondo y las superficies a negro, y los contenedores un punto por encima para que
    // tarjetas y hojas se sigan distinguiendo del fondo.
    val colorScheme = if (darkTheme && pureBlack) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0E0E10),
            surfaceContainer = Color(0xFF141416),
            surfaceContainerHigh = Color(0xFF1C1C1F),
            surfaceContainerHighest = Color(0xFF242428)
        )
    } else baseScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalExtendedColors provides if (darkTheme) DarkExtendedColors else LightExtendedColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = Typography,
            shapes      = Shapes,
            content     = content
        )
    }
}

/** Los colores propios de la app, junto a los de Material: `RocinanteColors.star`… */
val RocinanteColors: ExtendedColors
    @Composable
    @androidx.compose.runtime.ReadOnlyComposable
    get() = LocalExtendedColors.current