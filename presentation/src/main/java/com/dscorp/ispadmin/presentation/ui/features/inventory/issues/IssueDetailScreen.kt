package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueLine
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import com.dscorp.ispadmin.presentation.designsystem.components.EmptyState
import com.dscorp.ispadmin.presentation.designsystem.components.ErrorState
import com.dscorp.ispadmin.presentation.designsystem.components.ListSkeleton
import com.dscorp.ispadmin.presentation.designsystem.components.ScreenTopBar
import com.dscorp.ispadmin.presentation.designsystem.components.StatusBadge
import com.dscorp.ispadmin.presentation.theme.IspShapes
import com.dscorp.ispadmin.presentation.theme.IspTheme
import com.dscorp.ispadmin.presentation.ui.features.inventory.ModuleOffNotice
import com.dscorp.ispadmin.presentation.util.clock12
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

const val ISSUE_REPORT_BUTTON = "issue_detail_report"

@Composable
fun IssueDetailRoute(issueId: Long, onBack: () -> Unit, onReport: (Long) -> Unit = {}, viewModel: IssueDetailViewModel = koinViewModel { parametersOf(issueId) }) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(issueId) { viewModel.load() }
    IssueDetailContent(state, onBack, viewModel::refresh, onReport)
}

/** Read-only issue: what was ordered, what was delivered (with serials) and where it stands. «Rendir» appears once it is delivered. */
@Composable
fun IssueDetailContent(state: IssueDetailUiState, onBack: () -> Unit, onRetry: () -> Unit, onReport: (Long) -> Unit = {}) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenTopBar(title = state.issue?.code ?: "Pedido", icon = Icons.AutoMirrored.Rounded.ArrowBack, iconDescription = "Atrás", onIconClick = onBack)
        val issue = state.issue
        when {
            state.moduleOff -> ModuleOffNotice()
            issue != null -> IssueBody(issue, onReport)
            state.error != null -> ErrorState("No se pudo cargar el pedido", state.error, onRetry)
            else -> Column(Modifier.padding(16.dp)) { ListSkeleton(rows = 3, label = "Cargando pedido…") }
        }
    }
}

@Composable
private fun IssueBody(issue: Issue, onReport: (Long) -> Unit) {
    val colors = IspTheme.colors
    val status = issueStatusUi(issue.status)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().background(colors.card, IspShapes.card).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(issue.origin.orEmpty(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.weight(1f))
                StatusBadge(status.label, status.tone)
            }
            Text(issue.customerName.orEmpty().titleCase().ifBlank { "Sin cliente" }, Modifier.padding(top = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            issue.placeName?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(top = 4.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            issue.requestedAt?.let { Text("Pedido el ${it.dayText()} · ${clock12(it.hour, it.minute)}", Modifier.padding(top = 8.dp), fontSize = 13.sp) }
            issue.deliveredAt?.let { Text("Entregado el ${it.dayText()} · ${clock12(it.hour, it.minute)}", Modifier.padding(top = 4.dp), fontSize = 13.sp) }
            if (issue.status == IssueStatus.REJECTED) {
                Text(issue.rejectReason?.let { "Motivo: $it" } ?: "Secretaría rechazó este pedido.", Modifier.padding(top = 8.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
            }
        }
        if (issue.lines.isEmpty()) {
            EmptyState(Icons.Rounded.Inventory2, "Sin equipos", "Este pedido no tiene artículos.")
        } else {
            Column(Modifier.fillMaxWidth().background(colors.card, IspShapes.card)) {
                issue.lines.forEachIndexed { index, line ->
                    if (index > 0) HorizontalDivider(color = colors.track)
                    LineRow(line)
                }
            }
        }
        if (issue.status == IssueStatus.DELIVERED) {
            Button(onClick = { onReport(issue.id) }, modifier = Modifier.fillMaxWidth().height(48.dp).testTag(ISSUE_REPORT_BUTTON)) {
                Text("Rendir", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LineRow(line: IssueLine) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(line.articleName?.takeIf { it.isNotBlank() } ?: "Artículo", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        val ordered = "Pedido: ${formatQuantity(line.requestedQty, line.unit)}"
        val delivered = line.deliveredQty?.let { " · Entregado: ${formatQuantity(it, line.unit)}" }.orEmpty()
        Text(ordered + delivered, Modifier.padding(top = 4.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (line.tracking == Tracking.SERIAL && line.identifier != null) {
            Text("Serie ${line.identifier}", Modifier.padding(top = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun java.time.LocalDateTime.dayText(): String = "%02d/%02d/%d".format(dayOfMonth, monthValue, year)
