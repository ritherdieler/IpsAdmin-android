package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dscorp.ispadmin.domain.model.inventory.ItemCondition
import com.dscorp.ispadmin.presentation.designsystem.components.BadgeTone
import com.dscorp.ispadmin.presentation.designsystem.components.ErrorState
import com.dscorp.ispadmin.presentation.designsystem.components.InlineNote
import com.dscorp.ispadmin.presentation.designsystem.components.ListSkeleton
import com.dscorp.ispadmin.presentation.designsystem.components.ScreenTopBar
import com.dscorp.ispadmin.presentation.designsystem.components.SegmentedChoice
import com.dscorp.ispadmin.presentation.designsystem.components.StatusBadge
import com.dscorp.ispadmin.presentation.theme.IspShapes
import com.dscorp.ispadmin.presentation.theme.IspSpacing
import com.dscorp.ispadmin.presentation.theme.IspTheme
import com.dscorp.ispadmin.presentation.ui.features.inventory.ModuleOffNotice
import com.dscorp.ispadmin.presentation.ui.features.inventory.common.SerialDetector
import com.dscorp.ispadmin.presentation.ui.features.inventory.common.SerialScanner
import com.dscorp.ispadmin.presentation.ui.features.subscriptiondetail.ficha.FICHA_ZONE
import com.dscorp.ispadmin.presentation.util.clock12
import java.time.LocalDate
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

object FieldPickupTestTags {
    const val SAVE = "field_save"
    const val RETRY = "field_retry"
    const val DONE = "field_done"
    fun scan(itemId: Long) = "field_scan_$itemId"
    fun good(itemId: Long) = "field_good_$itemId"
}

class FieldPickupActions(
    val onBack: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onOpenScanner: (Long, Boolean) -> Unit = { _, _ -> },
    val onCloseScanner: () -> Unit = {},
    val onSerial: (String) -> Unit = {},
    val onClearSerial: (Long) -> Unit = {},
    val onCondition: (Long, ItemCondition) -> Unit = { _, _ -> },
    val onCharger: (Long, Boolean) -> Unit = { _, _ -> },
    val onSend: () -> Unit = {},
    val onDone: () -> Unit = {},
)

@Composable
fun FieldPickupRoute(ticketId: Int, userId: Int?, onBack: () -> Unit, onDone: () -> Unit, viewModel: FieldPickupViewModel = koinViewModel(key = "field-$ticketId-$userId") { parametersOf(ticketId, userId) }) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(ticketId) { viewModel.load() }
    FieldPickupContent(
        state,
        FieldPickupActions(
            onBack = onBack,
            onReload = viewModel::reload,
            onOpenScanner = viewModel::openScanner,
            onCloseScanner = viewModel::closeScanner,
            onSerial = viewModel::onSerial,
            onClearSerial = viewModel::clearSerial,
            onCondition = viewModel::setCondition,
            onCharger = viewModel::setCharger,
            onSend = viewModel::send,
            onDone = onDone,
        ),
    )
}

/** a-rec-02 «App · Registrar recojo» and a-rec-03 «App · Recojo guardado». */
@Composable
fun FieldPickupContent(state: FieldPickupUiState, actions: FieldPickupActions, detector: SerialDetector? = null, today: LocalDate = LocalDate.now(FICHA_ZONE)) {
    val scanning = state.scanning
    if (scanning != null && !state.sent) {
        SerialScanner(title = "Escanea el equipo", onSerial = actions.onSerial, onDismiss = actions.onCloseScanner, startManual = state.scanManual, detector = detector)
        return
    }
    if (state.sent) {
        PickupSaved(state, today, actions)
        return
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenTopBar(title = "Registrar recojo", icon = Icons.AutoMirrored.Rounded.ArrowBack, iconDescription = "Atrás", onIconClick = actions.onBack)
        val ticket = state.ticket
        when {
            state.moduleOff -> ModuleOffNotice()
            ticket != null -> Form(state, actions)
            state.loadError != null -> ErrorState("No se pudo cargar el recojo", state.loadError, actions.onReload)
            else -> Column(Modifier.padding(IspSpacing.lg)) { ListSkeleton(rows = 3, label = "Cargando recojo…") }
        }
    }
}

@Composable
private fun Form(state: FieldPickupUiState, actions: FieldPickupActions) {
    val ticket = state.ticket ?: return
    val locked = state.sending
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(IspSpacing.md),
        ) {
            Text(
                listOfNotNull("T-${ticket.ticketId}", ticket.customer?.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.closed) InlineNote(FIELD_CLOSED, BadgeTone.Warning)
            else if (ticket.fieldReport != null) InlineNote(FIELD_RESEND, BadgeTone.Info)
            state.entries.forEach { UnitCard(it, locked || state.closed, actions) }
        }
        Footer(state, actions)
    }
}

@Composable
private fun UnitCard(entry: PickupEntry, locked: Boolean, actions: FieldPickupActions) {
    val id = entry.unit.itemId
    Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card).padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.sm)) {
        if (!entry.scanned) {
            Text(unitTitle(entry.unit), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            entry.unit.identifier?.takeIf { it.isNotBlank() }?.let { Text("Debe ser $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            OutlinedButton(onClick = { actions.onOpenScanner(id, false) }, enabled = !locked, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(FieldPickupTestTags.scan(id))) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(IspSpacing.lg))
                Spacer(Modifier.width(IspSpacing.sm))
                Text("Escanear equipo", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
            Text("Si no lo recogiste, déjalo sin escanear: no se informa.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                unitTitle(entry.unit).substringBefore(' ') + " · " + entry.identifier,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (entry.matches) StatusBadge("serie coincide", BadgeTone.Success)
            TextButton(onClick = { actions.onClearSerial(id) }, enabled = !locked) { Text("Cambiar") }
        }
        if (!entry.matches) InlineNote(FIELD_NOT_MATCHING, BadgeTone.Info)
        HorizontalDivider(color = IspTheme.colors.track)
        Text("Estado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SegmentedChoice(
            options = listOf("Bueno", "Dañado"),
            selected = when (entry.condition) { ItemCondition.GOOD -> 0; ItemCondition.DAMAGED -> 1; else -> -1 },
            onSelect = { actions.onCondition(id, if (it == 0) ItemCondition.GOOD else ItemCondition.DAMAGED) },
            enabled = !locked,
        )
        Text("Cargador", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SegmentedChoice(
            options = listOf("Con cargador", "Sin cargador"),
            selected = when (entry.withCharger) { true -> 0; false -> 1; null -> -1 },
            onSelect = { actions.onCharger(id, it == 0) },
            enabled = !locked,
        )
    }
}

@Composable
private fun Footer(state: FieldPickupUiState, actions: FieldPickupActions) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md),
        verticalArrangement = Arrangement.spacedBy(IspSpacing.sm),
    ) {
        state.sendError?.let { message ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = actions.onSend, Modifier.testTag(FieldPickupTestTags.RETRY)) { Text("Reintentar") }
            }
        }
        if (state.started.any { !it.complete }) {
            Text("Indica el estado y el cargador de cada equipo que escaneaste.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(FIELD_FOOTER, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = actions.onSend, enabled = state.canSend, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(FieldPickupTestTags.SAVE)) {
            if (state.sending) CircularProgressIndicator(Modifier.size(IspSpacing.xl), strokeWidth = IspSpacing.xs, color = MaterialTheme.colorScheme.onPrimary)
            else Text("Guardar recojo", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PickupSaved(state: FieldPickupUiState, today: LocalDate, actions: FieldPickupActions) {
    BackHandler(onBack = actions.onDone)
    val ticket = state.ticket
    val whenText = state.savedAt?.let { "${dayLabel(it, today)} ${clock12(it.hour, it.minute)}" }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenTopBar(title = "Recojo guardado", icon = Icons.AutoMirrored.Rounded.ArrowBack, iconDescription = "Volver", onIconClick = actions.onDone)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(IspSpacing.md),
        ) {
            ticket?.let { Text("T-${it.ticketId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Column(Modifier.fillMaxWidth().background(IspTheme.colors.successContainer, IspShapes.card).padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(IspSpacing.sm)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = IspTheme.colors.success)
                    Text("Recogido en campo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Text(listOfNotNull(whenText, state.savedSummary.takeIf { it.isNotBlank() }).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
            Text(FIELD_SAVED_TEXT, style = MaterialTheme.typography.bodyLarge)
            state.withYou?.takeIf { it.isNotEmpty() }?.let { rows ->
                Text("Por entregar en almacén", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card)) {
                    rows.forEachIndexed { index, row ->
                        if (index > 0) HorizontalDivider(color = IspTheme.colors.track)
                        Row(Modifier.fillMaxWidth().padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.article.orEmpty().ifBlank { "Equipo" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text(listOfNotNull(row.customer, row.ticketId?.let { "T-$it" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusBadge("Contigo", BadgeTone.Info)
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md)) {
            Button(onClick = actions.onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(FieldPickupTestTags.DONE)) {
                Text("Volver a mis tickets", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
