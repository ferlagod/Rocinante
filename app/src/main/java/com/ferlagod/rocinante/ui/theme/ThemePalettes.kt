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

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/*
 * Temas de color opcionales, cada uno en claro y oscuro. Los tonos salen de paletas tonales
 * HCT (el método de Material 3) generadas a partir de un color base, para que el contraste
 * entre cada color y su texto encima sea el que pide Material en los dos modos.
 *
 * Pergamino: burdeos sobre papel crema, con tinta marrón y dorado viejo. En oscuro el
 * dorado pasa a principal sobre marrón cuero: un burdeos claro sobre fondo oscuro se ve rosa.
 * Biblioteca: verde de biblioteca clásica sobre marfil, con detalles de latón.
 */

internal val ParchmentLightScheme = lightColorScheme(
    primary = Color(0xFF9A4341),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDAD7),
    onPrimaryContainer = Color(0xFF400105),
    inversePrimary = Color(0xFFFFB3AF),
    secondary = Color(0xFF795747),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBCC),
    onSecondaryContainer = Color(0xFF2D1509),
    tertiary = Color(0xFF785A00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDF9D),
    onTertiaryContainer = Color(0xFF251A00),
    background = Color(0xFFFFF8F0),
    onBackground = Color(0xFF201B0E),
    surface = Color(0xFFFFF8F0),
    onSurface = Color(0xFF201B0E),
    surfaceVariant = Color(0xFFF1E1C0),
    onSurfaceVariant = Color(0xFF50462E),
    surfaceTint = Color(0xFF9A4341),
    inverseSurface = Color(0xFF353022),
    inverseOnSurface = Color(0xFFFBF0DA),
    outline = Color(0xFF82765A),
    outlineVariant = Color(0xFFD4C5A5),
    surfaceBright = Color(0xFFFFF8F0),
    surfaceDim = Color(0xFFE3D9C4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDF2DD),
    surfaceContainer = Color(0xFFF8EDD8),
    surfaceContainerHigh = Color(0xFFF2E7D2),
    surfaceContainerHighest = Color(0xFFECE1CD)
)

internal val ParchmentDarkScheme = darkColorScheme(
    primary = Color(0xFFECC161),
    onPrimary = Color(0xFF3F2E00),
    primaryContainer = Color(0xFF5B4300),
    onPrimaryContainer = Color(0xFFFFDF9D),
    inversePrimary = Color(0xFF785A00),
    secondary = Color(0xFFEABDA9),
    onSecondary = Color(0xFF452A1C),
    secondaryContainer = Color(0xFF5F3F31),
    onSecondaryContainer = Color(0xFFFFDBCC),
    tertiary = Color(0xFFFFB3AF),
    onTertiary = Color(0xFF522120),
    tertiaryContainer = Color(0xFF6D3735),
    onTertiaryContainer = Color(0xFFFFDAD7),
    background = Color(0xFF171307),
    onBackground = Color(0xFFECE1CD),
    surface = Color(0xFF171307),
    onSurface = Color(0xFFECE1CD),
    surfaceVariant = Color(0xFF50462E),
    onSurfaceVariant = Color(0xFFD4C5A5),
    surfaceTint = Color(0xFFECC161),
    inverseSurface = Color(0xFFECE1CD),
    inverseOnSurface = Color(0xFF353022),
    outline = Color(0xFF9D8F72),
    outlineVariant = Color(0xFF50462E),
    surfaceBright = Color(0xFF3E392A),
    surfaceDim = Color(0xFF171307),
    surfaceContainerLowest = Color(0xFF120E04),
    surfaceContainerLow = Color(0xFF201B0E),
    surfaceContainer = Color(0xFF241F12),
    surfaceContainerHigh = Color(0xFF2F291C),
    surfaceContainerHighest = Color(0xFF3A3426)
)

internal val LibraryLightScheme = lightColorScheme(
    primary = Color(0xFF2D6A44),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB1F1C2),
    onPrimaryContainer = Color(0xFF00210E),
    inversePrimary = Color(0xFF95D5A7),
    secondary = Color(0xFF526255),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5E7D6),
    onSecondaryContainer = Color(0xFF0F1F14),
    tertiary = Color(0xFF775A00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDF99),
    onTertiaryContainer = Color(0xFF251A00),
    background = Color(0xFFFEF9EB),
    onBackground = Color(0xFF1D1C14),
    surface = Color(0xFFFEF9EB),
    onSurface = Color(0xFF1D1C14),
    surfaceVariant = Color(0xFFE8E3CC),
    onSurfaceVariant = Color(0xFF494736),
    surfaceTint = Color(0xFF2D6A44),
    inverseSurface = Color(0xFF323128),
    inverseOnSurface = Color(0xFFF5F1E3),
    outline = Color(0xFF7B7864),
    outlineVariant = Color(0xFFCBC7B1),
    surfaceBright = Color(0xFFFEF9EB),
    surfaceDim = Color(0xFFDEDACD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F3E6),
    surfaceContainer = Color(0xFFF2EEE0),
    surfaceContainerHigh = Color(0xFFEDE8DA),
    surfaceContainerHighest = Color(0xFFE7E2D5)
)

internal val LibraryDarkScheme = darkColorScheme(
    primary = Color(0xFF95D5A7),
    onPrimary = Color(0xFF00391D),
    primaryContainer = Color(0xFF11512E),
    onPrimaryContainer = Color(0xFFB1F1C2),
    inversePrimary = Color(0xFF2D6A44),
    secondary = Color(0xFFB9CBBA),
    onSecondary = Color(0xFF243428),
    secondaryContainer = Color(0xFF3A4B3E),
    onSecondaryContainer = Color(0xFFD5E7D6),
    tertiary = Color(0xFFEBC15B),
    onTertiary = Color(0xFF3F2E00),
    tertiaryContainer = Color(0xFF5A4300),
    onTertiaryContainer = Color(0xFFFFDF99),
    background = Color(0xFF15140C),
    onBackground = Color(0xFFE7E2D5),
    surface = Color(0xFF15140C),
    onSurface = Color(0xFFE7E2D5),
    surfaceVariant = Color(0xFF494736),
    onSurfaceVariant = Color(0xFFCBC7B1),
    surfaceTint = Color(0xFF95D5A7),
    inverseSurface = Color(0xFFE7E2D5),
    inverseOnSurface = Color(0xFF323128),
    outline = Color(0xFF95917D),
    outlineVariant = Color(0xFF494736),
    surfaceBright = Color(0xFF3B3930),
    surfaceDim = Color(0xFF15140C),
    surfaceContainerLowest = Color(0xFF0F0E07),
    surfaceContainerLow = Color(0xFF1D1C14),
    surfaceContainer = Color(0xFF212017),
    surfaceContainerHigh = Color(0xFF2C2A21),
    surfaceContainerHighest = Color(0xFF36352C)
)
