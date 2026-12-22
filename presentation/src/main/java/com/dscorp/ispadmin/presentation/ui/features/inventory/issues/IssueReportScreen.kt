package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.domain.model.inventory.ItemCondition
import com.dscorp.ispadmin.presentation.designsystem.components.BadgeTone
import com.dscorp.ispadmin.presentation.designsystem.components.EmptyState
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
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private val TARGET = 48.dp
private val QUANTITY_FIELD = 96.dp

const val CHANGE_RETIRED_HINT = "Llévala a bodega con la rendición. Si no llega, queda en «Recojos sin recibir»."
const val REPORT_INTRO = "Informa qué instalaste y qué devuelves."

object IssueReportTestTags {
    const val SEND = "report_send"
    const val RETRY = "report_retry"
    const val SCAN_UNITS = "report_scan_units"
    const val SCAN_RETIRED = "report_scan_retired"
    const val RETIRED_NONE = "report_retired_none"
    const val RETIRED_NOTE = "report_retired_note"
    const val SCAN_AGAIN = "report_scan_again"
    const val TYPE_SERIAL = "report_type_serial"
    fun unit(lineId: Long) = "report_unit_$lineId"
    fun input(lineId: Long) = "report_input_$lineId"
    fun plus(lineId: Long) = "report_plus_$lineId"
    fun minus(lineId: Long) = "report_minus_$lineId"
}

/** Everything the screen can ask the ViewModel for, so previews and tests need no ViewModel. */
class IssueReportActions(
    val onBack: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onUnitInstalled: (Long, Boolean) -> Unit = { _, _ -> },
    val onInstalledChange: (Long, String) -> Unit = { _, _ -> },
    val onStep: (Long, Int) -> Unit = { _, _ -> },
    val onCondition: (ItemCondition) -> Unit = {},
    val onCharger: (Boolean) -> Unit = {},
    val onRetiredNone: (Boolean) -> Unit = {},
    val onOpenScanner: (ScanTarget, Boolean) -> Unit = { _, _ -> },
    val onCloseScanner: () -> Unit = {},
    val onSerial: (String) -> Unit = {},
    val onRetryScan: (Boolean) -> Unit = {},
    val onRetiredNote: (String) -> Unit = {},
    val onDismissWrongSerial: () -> Unit = {},
    val onSend: () -> Unit = {},
)

@Composable
fun IssueReportRoute(
    issueId: Long,
    onBack: () -> Unit,
    onSent: () -> Unit,
    viewModel: IssueReportViewModel = koinViewModel { parametersOf(issueId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(issueId) { viewModel.load() }
    LaunchedEffect(state.navigation) {
        if (state.navigation == IssueReportNavigation.Sent) {
            onSent()
            viewModel.navigationHandled()
        }
    }
    IssueReportContent(
        state,
        IssueReportActions(
            onBack = onBack,
            onReload = viewModel::reload,
            onUnitInstalled = viewModel::setUnitInstalled,
            onInstalledChange = viewModel::onInstalledChange,
            onStep = viewModel::step,
            onCondition = viewModel::setRetiredCondition,
            onCharger = viewModel::setRetiredCharger,
            onRetiredNone = viewModel::setRetiredNone,
            onOpenScanner = viewModel::openScanner,
            onCloseScanner = viewModel::closeScanner,
            onSerial = viewModel::onSerial,
            onRetryScan = viewModel::retryScan,
            onRetiredNote = viewModel::setRetiredNote,
            onDismissWrongSerial = viewModel::dismissWrongSerial,
            onSend = viewModel::send,
        ),
    )
}

/** a-ent-01 «App · Rendir la salida», a-cam-01 «Rendir un cambio de ONU» and a-err-01 «Serie que no corresponde». */
@Composable
fun IssueReportContent(state: IssueReportUiState, actions: IssueReportActions, detector: SerialDetector? = null) {
    val scanner = state.scanner
    if (scanner != null) {
        val title = if (scanner.target == ScanTarget.RETIRED) "Escanea la unidad retirada" else "Escanea la serie"
        SerialScanner(title = title, onSerial = actions.onSerial, onDismiss = actions.onCloseScanner, startManual = scanner.manual, detector = detector)
        return
    }
    val issue = state.issue
    // Back from the error screen returns to the report with every answer kept.
    BackHandler(enabled = state.wrongSerial != null, onBack = actions.onDismissWrongSerial)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenTopBar(title = "Rendir salida", icon = Icons.AutoMirrored.Rounded.ArrowBack, iconDescription = "Atrás", onIconClick = actions.onBack)
        when {
            state.moduleOff -> ModuleOffNotice()
            state.wrongSerial != null -> WrongSerialBody(state, state.wrongSerial, actions)
            issue != null && state.isEmpty -> EmptyState(Icons.Rounded.Inventory2, "Sin equipos ni materiales", "Esta salida no tiene nada que rendir.")
            issue != null -> Report(state, actions)
            state.loadError != null -> ErrorState("No se pudo cargar la salida", state.loadError, actions.onReload)
            else -> Column(Modifier.padding(IspSpacing.lg)) { ListSkeleton(rows = 4, label = "Cargando salida…") }
        }
    }
}

private fun IssueReportUiState.subtitle(): String {
    val issue = issue ?: return ""
    return when {
        issue.assistanceTicketId != null -> "T-${issue.assistanceTicketId} · cambio de ONU"
        issue.installationOrderId != null -> "OI-${issue.installationOrderId} · lo instalado y lo que vuelve"
        else -> "${issue.code} · lo instalado y lo que vuelve"
    }
}

@Composable
private fun Report(state: IssueReportUiState, actions: IssueReportActions) {
    val colors = IspTheme.colors
    val issue = state.issue ?: return
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(IspSpacing.md),
        ) {
            Text(state.subtitle(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.fillMaxWidth().background(colors.card, IspShapes.card).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(issue.code, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    StatusBadge("Entregado", BadgeTone.Success)
                }
                Text(issue.customerName.orEmpty().titleCase().ifBlank { "Sin cliente" }, Modifier.padding(top = IspSpacing.sm), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                issue.placeName?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(top = IspSpacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (!state.isChange) InlineNote(REPORT_INTRO, BadgeTone.Info)
            if (state.units.isNotEmpty()) UnitsSection(state, actions)
            if (state.materials.isNotEmpty()) MaterialsSection(state, actions)
            if (state.isChange) RetiredSection(state, actions)
        }
        Footer(state, actions)
    }
}

/** True for equipment names that take the feminine form: «Instalada», «La devuelvo». */
internal fun isFeminine(name: String?): Boolean = name.orEmpty().trim().lowercase().let { it.startsWith("onu") || it.startsWith("antena") }

@Composable
private fun UnitsSection(state: IssueReportUiState, actions: IssueReportActions) {
    Text(if (state.isChange) "Instalaste" else "Equipos con serie", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card)) {
        state.units.forEachIndexed { index, unit ->
            if (index > 0) HorizontalDivider(color = IspTheme.colors.track)
            Column(Modifier.fillMaxWidth().padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md).testTag(IssueReportTestTags.unit(unit.line.id)), verticalArrangement = Arrangement.spacedBy(IspSpacing.sm)) {
                val confirmed = if (unit.confirmed) " · confirmada" else ""
                Text("${unit.line.articleName ?: "Equipo"} · ${unit.identifier}$confirmed", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                if (!state.isChange) {
                    val feminine = isFeminine(unit.line.articleName)
                    SegmentedChoice(
                        options = listOf(if (feminine) "Instalada" else "Instalado", if (feminine) "La devuelvo" else "Lo devuelvo"),
                        selected = if (unit.installed) 0 else 1,
                        onSelect = { actions.onUnitInstalled(unit.line.id, it == 0) },
                        enabled = !state.sending && !state.sent,
                    )
                }
            }
        }
    }
    val confirmed = state.units.count { it.confirmed }
    OutlinedButton(
        onClick = { actions.onOpenScanner(ScanTarget.UNITS, false) },
        modifier = Modifier.fillMaxWidth().height(TARGET).testTag(IssueReportTestTags.SCAN_UNITS),
        enabled = !state.sending && !state.sent,
    ) {
        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(IspSpacing.lg))
        Spacer(Modifier.width(IspSpacing.sm))
        Text(if (confirmed == 0) "Escanear para confirmar" else "Escanear otra (confirmadas $confirmed de ${state.units.size})", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MaterialsSection(state: IssueReportUiState, actions: IssueReportActions) {
    Text("Materiales usados", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card)) {
        state.materials.forEachIndexed { index, material ->
            if (index > 0) HorizontalDivider(color = IspTheme.colors.track)
            val locked = state.sending || state.sent
            val id = material.line.id
            Column(Modifier.fillMaxWidth().padding(horizontal = IspSpacing.lg, vertical = IspSpacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(material.line.articleName ?: "Material", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        val returned = material.returned?.let { formatQuantity(it, material.unit) } ?: "—"
                        Text("Llevaste ${formatQuantity(material.delivered, material.unit)} · devuelves $returned", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { actions.onStep(id, -1) }, Modifier.size(TARGET).testTag(IssueReportTestTags.minus(id)), enabled = !locked) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Quitar uno de ${material.line.articleName}")
                    }
                    val isMeter = material.unit == ArticleUnit.METER
                    Row(Modifier.width(QUANTITY_FIELD), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        BasicTextField(
                            value = material.installedText,
                            onValueChange = { actions.onInstalledChange(id, it) },
                            modifier = Modifier.weight(1f).testTag(IssueReportTestTags.input(id)),
                            enabled = !locked,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface),
                            keyboardOptions = KeyboardOptions(keyboardType = if (isMeter) KeyboardType.Decimal else KeyboardType.Number),
                        )
                        if (isMeter) Text(" m", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { actions.onStep(id, +1) }, Modifier.size(TARGET).testTag(IssueReportTestTags.plus(id)), enabled = !locked) {
                        Icon(Icons.Rounded.Add, contentDescription = "Agregar uno de ${material.line.articleName}")
                    }
                }
                material.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun RetiredSection(state: IssueReportUiState, actions: IssueReportActions) {
    val locked = state.sending || state.sent
    val retired = state.retired
    Text("Retiraste al cliente", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md), verticalArrangement = Arrangement.spacedBy(IspSpacing.sm)) {
        if (retired.identifier.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(retired.identifier, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { actions.onOpenScanner(ScanTarget.RETIRED, false) }, enabled = !locked) { Text("Cambiar") }
            }
        } else {
            OutlinedButton(
                onClick = { actions.onOpenScanner(ScanTarget.RETIRED, false) },
                modifier = Modifier.fillMaxWidth().height(TARGET).testTag(IssueReportTestTags.SCAN_RETIRED),
                enabled = !locked && !state.retiredNone,
            ) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(IspSpacing.lg))
                Spacer(Modifier.width(IspSpacing.sm))
                Text("Escanear la unidad retirada", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        Text("Cómo está", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SegmentedChoice(
            options = listOf("Buena", "Dañada"),
            selected = when (retired.condition) { ItemCondition.GOOD -> 0; ItemCondition.DAMAGED -> 1; else -> -1 },
            onSelect = { actions.onCondition(if (it == 0) ItemCondition.GOOD else ItemCondition.DAMAGED) },
            enabled = !locked,
        )
        Text("Cargador", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SegmentedChoice(
            options = listOf("Con cargador", "Sin cargador"),
            selected = when (retired.withCharger) { true -> 0; false -> 1; null -> -1 },
            onSelect = { actions.onCharger(it == 0) },
            enabled = !locked,
        )
        Text(CHANGE_RETIRED_HINT, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(
            onClick = { actions.onRetiredNone(!state.retiredNone) },
            modifier = Modifier.fillMaxWidth().height(TARGET).testTag(IssueReportTestTags.RETIRED_NONE),
            enabled = !locked,
        ) {
            Text(if (state.retiredNone) "✓ No la retiré" else "No la retiré", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        if (state.retiredNone) {
            OutlinedTextField(
                value = state.retiredNote,
                onValueChange = actions.onRetiredNote,
                modifier = Modifier.fillMaxWidth().testTag(IssueReportTestTags.RETIRED_NOTE),
                enabled = !locked,
                label = { Text(RETIRED_NONE_REASON_LABEL) },
                isError = state.noteError != null,
                supportingText = state.noteError?.let { message -> { Text(message) } },
                shape = IspShapes.field,
                minLines = 2,
            )
        }
    }
}

@Composable
private fun Footer(state: IssueReportUiState, actions: IssueReportActions) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md),
        verticalArrangement = Arrangement.spacedBy(IspSpacing.sm),
    ) {
        state.sendError?.let { message ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = actions.onSend, Modifier.testTag(IssueReportTestTags.RETRY)) { Text("Reintentar") }
            }
        }
        if (state.isChange && !state.changeAnswered) {
            Text("Indica la unidad que retiraste, o toca «No la retiré» y cuenta por qué.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(REPORT_FOOTER, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = actions.onSend, enabled = state.canSend, modifier = Modifier.fillMaxWidth().height(TARGET).testTag(IssueReportTestTags.SEND)) {
            if (state.sending) {
                CircularProgressIndicator(Modifier.size(IspSpacing.xl), strokeWidth = IspSpacing.xs, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text(REPORT_SEND, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun WrongSerialBody(state: IssueReportUiState, wrong: WrongSerial, actions: IssueReportActions) {
    val target = if (wrong.target == ScanTarget.RETIRED) "la unidad retirada" else "la serie de la ONU"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.sm), verticalArrangement = Arrangement.spacedBy(IspSpacing.md)) {
        Text(state.subtitle(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Escanea $target", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(wrong.serial, Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.field).padding(IspSpacing.lg), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer, IspShapes.field).padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.xs)) {
            Text(wrong.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
            Text(wrong.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        Button(onClick = { actions.onRetryScan(false) }, modifier = Modifier.fillMaxWidth().height(TARGET).testTag(IssueReportTestTags.SCAN_AGAIN)) {
            Text("Escanear de nuevo", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(onClick = { actions.onRetryScan(true) }, modifier = Modifier.fillMaxWidth().height(TARGET).testTag(IssueReportTestTags.TYPE_SERIAL)) {
            Text("Escribir la serie", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
