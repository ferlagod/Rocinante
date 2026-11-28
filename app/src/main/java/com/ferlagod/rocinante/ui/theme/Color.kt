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


import androidx.compose.ui.graphics.Color

/**
 * Paleta de colores para el tema claro y oscuro de la aplicación.
 * Sigue la línea de diseño de Google (Material 3 Baseline).
 */

val PrimaryLight = Color(0xFF2962FF) // Vibrant Royal Blue
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFD6E4FF)
val OnPrimaryContainerLight = Color(0xFF001947)

val SecondaryLight = Color(0xFF00838F) // Vibrant Teal/Cyan
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFBCEBF0)
val OnSecondaryContainerLight = Color(0xFF00282C)

val TertiaryLight = Color(0xFF6200EA) // Vibrant Deep Purple
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFEADBFF)
val OnTertiaryContainerLight = Color(0xFF21005E)

val BackgroundLight = Color(0xFFF9FAFF) // Slightly bluish white
val OnBackgroundLight = Color(0xFF191C20)
val SurfaceLight = Color(0xFFF3F6FC) // Very light blue-grey for surface
val OnSurfaceLight = Color(0xFF191C20)
val SurfaceVariantLight = Color(0xFFDFE2EB)
val OnSurfaceVariantLight = Color(0xFF43474E)
val OutlineLight = Color(0xFF74777F)

val PrimaryDark = Color(0xFFB4C5FF) // Light vibrant blue
val OnPrimaryDark = Color(0xFF002A78)
val PrimaryContainerDark = Color(0xFF003FA4)
val OnPrimaryContainerDark = Color(0xFFD6E4FF)

val SecondaryDark = Color(0xFF4DD0E1)
val OnSecondaryDark = Color(0xFF00363D)
val SecondaryContainerDark = Color(0xFF004F58)
val OnSecondaryContainerDark = Color(0xFFBCEBF0)

val TertiaryDark = Color(0xFFD0BCFF)
val OnTertiaryDark = Color(0xFF381E72)
val TertiaryContainerDark = Color(0xFF4F378B)
val OnTertiaryContainerDark = Color(0xFFEADBFF)

val BackgroundDark = Color(0xFF111318)
val OnBackgroundDark = Color(0xFFE1E2E8)
val SurfaceDark = Color(0xFF191C20) // Slightly bluish dark
val OnSurfaceDark = Color(0xFFE1E2E8)
val SurfaceVariantDark = Color(0xFF43474E)
val OnSurfaceVariantDark = Color(0xFFC4C6D0)
val OutlineDark = Color(0xFF8E9099)

/**
 * Colores con significado propio que Material 3 no trae: las estrellas de una valoración, la
 * difusión hecha y el corazón de favoritos. Cada uno tiene su tono claro y oscuro, para que
 * no se queden fijos mientras el resto de la app cambia de tema o toma los colores del
 * fondo de pantalla. Antes había tres amarillos distintos para las mismas estrellas.
 */
@androidx.compose.runtime.Immutable
data class ExtendedColors(
    val star: Color,
    val boost: Color,
    val favourite: Color
)

val LightExtendedColors = ExtendedColors(
    star = Color(0xFFE09100),
    boost = Color(0xFF2E7D32),
    favourite = Color(0xFFD32F2F)
)

val DarkExtendedColors = ExtendedColors(
    star = Color(0xFFFFC145),
    boost = Color(0xFF81C784),
    favourite = Color(0xFFFF6B6B)
)

val LocalExtendedColors = androidx.compose.runtime.staticCompositionLocalOf { LightExtendedColors }
