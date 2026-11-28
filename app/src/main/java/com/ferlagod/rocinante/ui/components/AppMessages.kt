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

import android.content.Context
import android.widget.Toast
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Avisos cortos de la app («Añadido a Leídos», «Sin conexión»…) como Snackbar.
 *
 * Un Toast no deja deshacer, TalkBack lo lee a destiempo y Android 13 lo recorta; un Snackbar
 * sí, pero vive dentro de una pantalla concreta. Cada pantalla que puede enseñarlos registra
 * el suyo con [RegisterSnackbarHost], y el aviso sale en el último registrado, que es el que
 * está delante: la pantalla principal o, encima de ella, la ficha de un libro.
 *
 * Un diálogo o una hoja que se quedan abiertos tapan ese Snackbar, así que los avisos que se
 * dan con ellos delante siguen siendo un Toast ([toast]). Sin ninguna pantalla registrada
 * también se cae al Toast, para que ningún aviso se pierda.
 */
object AppMessages {

    private val hosts = mutableListOf<SnackbarHostState>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    internal fun register(host: SnackbarHostState) {
        hosts.remove(host)
        hosts.add(host)
    }

    internal fun unregister(host: SnackbarHostState) {
        hosts.remove(host)
    }

    /**
     * Enseña un aviso. Con [actionLabel] y [onAction] lleva un botón («Deshacer») y dura más,
     * para dar tiempo a pulsarlo.
     */
    fun show(
        context: Context,
        message: String,
        long: Boolean = false,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        scope.launch {
            // Un respiro antes de elegir dónde: quien avisa suele cerrar a la vez su diálogo,
            // y el aviso debe salir en la pantalla que queda, no en la que se va.
            delay(SETTLE_MS)
            val host = hosts.lastOrNull()
            if (host == null) {
                Toast.makeText(appContext, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                return@launch
            }
            // El nuevo manda: no se queda en cola detrás de uno que ya no importa.
            host.currentSnackbarData?.dismiss()
            val result = host.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                withDismissAction = actionLabel != null,
                duration = when {
                    actionLabel != null -> SnackbarDuration.Long
                    long -> SnackbarDuration.Long
                    else -> SnackbarDuration.Short
                }
            )
            if (result == SnackbarResult.ActionPerformed) onAction?.invoke()
        }
    }

    /** Aviso con un diálogo u hoja delante, que taparía el Snackbar. */
    fun toast(context: Context, message: String, long: Boolean = false) {
        Toast.makeText(context, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    private const val SETTLE_MS = 120L
}

/** Registra [host] como destino de los avisos mientras esta pantalla esté compuesta. */
@Composable
fun RegisterSnackbarHost(host: SnackbarHostState) {
    DisposableEffect(host) {
        AppMessages.register(host)
        onDispose { AppMessages.unregister(host) }
    }
}
