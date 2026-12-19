package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dscorp.ispadmin.presentation.designsystem.components.ScreenTopBar
import com.dscorp.ispadmin.presentation.theme.IspShapes
import com.dscorp.ispadmin.presentation.theme.IspSpacing
import com.dscorp.ispadmin.presentation.theme.IspTheme
import com.dscorp.ispadmin.presentation.ui.features.inventory.ModuleOffNotice
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

const val PICKUP_NOTE_TITLE = "No se pudo recoger"
const val PICKUP_NOTE_LABEL = "Por qué no se pudo recoger"
const val PICKUP_NOTE_HINT = "Esto no cierra el ticket: secretaría lo ve y decide."
const val PICKUP_NOTE_SAVE = "Guardar aviso"
const val PICKUP_NOTE_SAVED_TITLE = "Aviso guardado"
const val PICKUP_NOTE_SAVED_TEXT = "Secretaría verá tu motivo. El ticket sigue abierto."
const val PICKUP_NOTE_BACK = "Volver al ticket"

object PickupNoteTestTags {
    const val FIELD = "pickup_note_field"
    const val SAVE = "pickup_note_save"
    const val RETRY = "pickup_note_retry"
    const val DONE = "pickup_note_done"
}

@Composable
fun PickupNoteRoute(ticketId: Int, onBack: () -> Unit, viewModel: PickupNoteViewModel = koinViewModel { parametersOf(ticketId) }) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PickupNoteContent(state, viewModel::setNote, viewModel::send, onBack)
}

@Composable
fun PickupNoteContent(state: PickupNoteUiState, onNote: (String) -> Unit, onSend: () -> Unit, onBack: () -> Unit) {
    var touched by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenTopBar(title = PICKUP_NOTE_TITLE, icon = Icons.AutoMirrored.Rounded.ArrowBack, iconDescription = "Atrás", onIconClick = onBack)
        when {
            state.moduleOff -> ModuleOffNotice()
            state.sent -> Column(Modifier.weight(1f).padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.md)) {
                Column(Modifier.fillMaxWidth().background(IspTheme.colors.successContainer, IspShapes.card).padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(IspSpacing.sm)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = IspTheme.colors.success)
                        Text(PICKUP_NOTE_SAVED_TITLE, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(PICKUP_NOTE_SAVED_TEXT, style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(PickupNoteTestTags.DONE)) { Text(PICKUP_NOTE_BACK) }
            }
            else -> Column(Modifier.weight(1f).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.sm), verticalArrangement = Arrangement.spacedBy(IspSpacing.md)) {
                OutlinedTextField(
                    value = state.note,
                    onValueChange = { touched = true; onNote(it) },
                    modifier = Modifier.fillMaxWidth().testTag(PickupNoteTestTags.FIELD),
                    enabled = !state.sending,
                    label = { Text(PICKUP_NOTE_LABEL) },
                    isError = touched && !state.valid,
                    supportingText = { Text(if (touched && !state.valid) PICKUP_NOTE_REQUIRED else "${state.note.length} / $PICKUP_NOTE_MAX") },
                    shape = IspShapes.field,
                    minLines = 3,
                )
                state.sendError?.let { message ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = onSend, Modifier.testTag(PickupNoteTestTags.RETRY)) { Text("Reintentar") }
                    }
                }
                Text(PICKUP_NOTE_HINT, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onSend, enabled = state.canSend, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(PickupNoteTestTags.SAVE)) {
                    if (state.sending) CircularProgressIndicator(Modifier.size(IspSpacing.xl), strokeWidth = IspSpacing.xs, color = MaterialTheme.colorScheme.onPrimary)
                    else Text(PICKUP_NOTE_SAVE, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
