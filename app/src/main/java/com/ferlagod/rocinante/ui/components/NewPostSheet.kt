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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ferlagod.rocinante.R
import com.ferlagod.rocinante.data.api.BookWyrmApi

/**
 * Lo que se va a publicar: texto, privacidad y, si lo lleva, aviso de spoiler (null si no).
 */
data class NewPost(val text: String, val privacy: String, val contentWarning: String?)

/**
 * Hoja para escribir una publicación suelta desde el feed.
 *
 * Trae lo mismo que el formulario de la web: a quién va dirigida (empieza en la privacidad
 * por defecto del usuario, como allí) y el aviso de spoiler. El diálogo de antes solo tenía
 * el texto y publicaba siempre con la privacidad por defecto, sin poder cambiarla.
 *
 * @param isSending Mientras se envía: se bloquea todo y el botón enseña que está en ello.
 * @param onSubmit Publica. Quien la abre decide cuándo cerrarla, según salga bien o no.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewPostSheet(
    api: BookWyrmApi,
    isSending: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (NewPost) -> Unit
) {
    // Guardado: girar el móvil o pasar a otra app a mitad de escribir no debe borrar el texto.
    var text by rememberSaveable { mutableStateOf("") }
    var privacy by rememberSaveable { mutableStateOf("followers") }
    var privacyTouched by rememberSaveable { mutableStateOf(false) }
    var withSpoiler by rememberSaveable { mutableStateOf(false) }
    var spoilerText by rememberSaveable { mutableStateOf("") }
    var privacyExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val preferred = com.ferlagod.rocinante.data.repository.PostPrivacy.defaultFor(api)
        if (preferred != null && !privacyTouched) privacy = preferred
    }

    val privacyOptions = listOf(
        "public" to stringResource(R.string.progress_privacy_public),
        "unlisted" to stringResource(R.string.privacy_unlisted),
        "followers" to stringResource(R.string.progress_privacy_followers),
        "direct" to stringResource(R.string.progress_privacy_private)
    )

    ModalBottomSheet(
        onDismissRequest = { if (!isSending) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.post_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, enabled = !isSending) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.post_btn_cancel))
                }
            }

            // El aviso va antes que el texto, como en la web: es lo primero que se lee.
            if (withSpoiler) {
                OutlinedTextField(
                    value = spoilerText,
                    onValueChange = { spoilerText = it },
                    placeholder = { Text(stringResource(R.string.progress_spoiler_hint)) },
                    leadingIcon = { Icon(Icons.Default.Warning, contentDescription = null) },
                    singleLine = true,
                    enabled = !isSending,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.post_dialog_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp),
                enabled = !isSending,
                // Cuántos caracteres lleva, para hacerse una idea de lo que ocupa en el feed.
                supportingText = {
                    Text(
                        text = text.length.toString(),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = withSpoiler,
                    onClick = { withSpoiler = !withSpoiler },
                    enabled = !isSending,
                    label = { Text(stringResource(R.string.progress_spoiler_alert)) },
                    leadingIcon = { Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = privacyExpanded,
                    onExpandedChange = { if (!isSending) privacyExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = privacyOptions.firstOrNull { it.first == privacy }?.second.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        enabled = !isSending,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = privacyExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = privacyExpanded,
                        onDismissRequest = { privacyExpanded = false }
                    ) {
                        privacyOptions.forEach { (value, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    privacy = value
                                    privacyTouched = true
                                    privacyExpanded = false
                                }
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        onSubmit(
                            NewPost(
                                text = text.trim(),
                                privacy = privacy,
                                contentWarning = spoilerText.trim().takeIf { withSpoiler }
                            )
                        )
                    },
                    enabled = text.isNotBlank() && !isSending
                ) {
                    if (isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.post_btn_sending))
                    } else {
                        Text(stringResource(R.string.post_btn_publish))
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
