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
package com.ferlagod.rocinante.data.repository

import com.ferlagod.rocinante.data.api.BookWyrmApi
import com.ferlagod.rocinante.data.api.BookWyrmScraper
import com.ferlagod.rocinante.data.model.ShelfBookItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Lectura de una página de una estantería, común a «Mis libros» y a las estadísticas.
 *
 * Con estanterías grandes (más de mil libros son más de cien páginas) alguna petición acaba
 * fallando por el camino: un tiempo agotado, o la instancia que frena la ráfaga. Antes esa
 * página fallida se tomaba por vacía, es decir, por el final de la estantería, y la lista
 * truncada se guardaba como si estuviera completa: cada vez se veía un número distinto.
 */
object ShelfPaging {

    /**
     * Una página leída.
     *
     * @property items Los libros de la página.
     * @property hasNext true si la instancia dice que hay otra página detrás, false si dice que
     *   es la última, null si no lo dice (página raspada del HTML): entonces el final se deduce
     *   de que no lleguen libros nuevos.
     */
    data class Result(val items: List<ShelfBookItem>, val hasNext: Boolean?)

    private const val ATTEMPTS = 3

    /**
     * Pide la página [page] de la estantería [slug], reintentando si falla.
     *
     * @param alternatePaths Rutas de reserva para el `.json` (p. ej. `shelf` además de `books`).
     * @return La página, o null si no se pudo leer de ninguna manera. null no es «vacía»: quien
     *   llama no debe tomarlo por el final de la estantería.
     */
    suspend fun fetch(
        api: BookWyrmApi,
        baseUrl: String,
        user: String,
        slug: String,
        page: Int,
        alternatePaths: List<String> = emptyList()
    ): Result? {
        val paths = listOf("books") + alternatePaths
        for (attempt in 1..ATTEMPTS) {
            for (path in paths) {
                try {
                    val response = api.getShelfData("${baseUrl}user/$user/$path/$slug.json?page=$page")
                    val next = response.next
                    val hasNext = next != null && !next.isJsonNull &&
                        !(next.isJsonPrimitive && next.asString.isBlank())
                    return Result(response.orderedItems.orEmpty(), hasNext)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
            }
            BookWyrmScraper.scrapeShelfPage(api, "${baseUrl}user/$user/books/$slug?page=$page", baseUrl)
                ?.let { return Result(it, null) }
            if (attempt < ATTEMPTS) delay(800L * attempt)
        }
        return null
    }

    /**
     * Si hay que pedir la página siguiente, dado lo que trajo esta.
     *
     * @param newItems Los libros de la página que no se habían visto en las anteriores.
     */
    fun shouldContinue(result: Result, newItems: List<ShelfBookItem>): Boolean = when {
        result.items.isEmpty() -> false
        // La instancia lo dice: se le hace caso aunque la página repita libros ya vistos, que
        // pasa cuando varios comparten fecha y el orden entre ellos cambia de una consulta a otra.
        result.hasNext != null -> result.hasNext
        else -> newItems.isNotEmpty()
    }
}
