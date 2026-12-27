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
package com.ferlagod.rocinante.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Las novedades tienen que ser las de la versión que se publica: la 1.4.4 salió enseñando las
 * de la 1.4.3 (#10).
 */
class ChangelogVersionTest {
    @Test
    fun `las novedades son las de la version de la app`() {
        // Gradle ejecuta los tests unitarios desde la carpeta del módulo.
        val versionName = Regex("""versionName\s*=\s*"([^"]+)"""")
            .find(File("build.gradle.kts").readText())
            ?.groupValues?.get(1)

        assertEquals(versionName, Changelog.CURRENT_VERSION)
    }
}
