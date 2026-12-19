package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.presentation.designsystem.components.ErrorState
import com.dscorp.ispadmin.presentation.designsystem.components.ListSkeleton
import com.dscorp.ispadmin.presentation.designsystem.components.ScreenTopBar
import com.dscorp.ispadmin.presentation.theme.IspShapes
import com.dscorp.ispadmin.presentation.theme.IspSpacing
import com.dscorp.ispadmin.presentation.theme.IspTheme
import com.dscorp.ispadmin.presentation.ui.features.inventory.ModuleOffNotice
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private val TARGET = 48.dp
private val METER_FIELD = 96.dp

const val NEW_ISSUE_FOOTER = "Pide lo justo para esta instalación. Lo que sobre se devuelve en la misma orden."
const val NEW_ISSUE_SEND = "Enviar pedido a secretaría"

object NewIssueTestTags {
    const val SEND = "new_issue_send"
    const val ADD = "new_issue_add"
    const val RETRY = "new_issue_retry"
    const val BACK_TO_ORDERS = "new_issue_back_to_orders"
    fun input(articleId: Long) = "new_issue_input_$articleId"
    fun plus(articleId: Long) = "new_issue_plus_$articleId"
    fun minus(articleId: Long) = "new_issue_minus_$articleId"
}

@Composable
fun NewIssueRoute(
    orderId: Int,
    onBack: () -> Unit,
    onSent: () -> Unit,
    onOpenIssue: (Long) -> Unit,
    viewModel: NewIssueViewModel = koinViewModel { parametersOf(orderId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(orderId) { viewModel.load() }
    LaunchedEffect(state.navigation) {
        when (val target = state.navigation) {
            NewIssueNavigation.Sent -> onSent()
            is NewIssueNavigation.OpenIssue -> onOpenIssue(target.issueId)
            null -> return@LaunchedEffect
        }
        viewModel.navigationHandled()
    }
    NewIssueContent(
        state = state,
        onBack = onBack,
        onReload = viewModel::reload,
        onChange = viewModel::onQuantityChange,
        onStep = viewModel::step,
        onAdd = viewModel::addArticle,
        onSend = viewModel::send,
        onOpenExisting = viewModel::openExisting,
        onDismissExisting = viewModel::dismissExisting,
        onBackToOrders = onSent,
    )
}

/** a-ped-02 «App · Pedir equipos para la orden»: order card, Equipos and Materiales with steppers, footer and send. */
@Composable
fun NewIssueContent(
    state: NewIssueUiState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onChange: (Long, String) -> Unit,
    onStep: (Long, Int) -> Unit,
    onAdd: (Long) -> Unit,
    onSend: () -> Unit,
    onOpenExisting: () -> Unit,
    onDismissExisting: () -> Unit,
    onBackToOrders: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenTopBar(title = "Pedir equipos", icon = Icons.AutoMirrored.Rounded.ArrowBack, iconDescription = "Atrás", onIconClick = onBack)
        when {
            state.moduleOff -> ModuleOffNotice()
            state.loadError != null && !state.loaded -> ErrorState("No se pudo preparar el pedido", state.loadError, onReload)
            !state.loaded -> Column(Modifier.padding(IspSpacing.lg)) { ListSkeleton(rows = 4, label = "Preparando pedido…") }
            else -> Form(state, onChange, onStep, onAdd, onSend, onBackToOrders)
        }
    }
    state.existing?.let { existing ->
        AlertDialog(
            onDismissRequest = onDismissExisting,
            title = { Text("Esta orden ya tiene un pedido") },
            text = { Text(existing.message) },
            confirmButton = { TextButton(onClick = onOpenExisting) { Text("Ver pedido") } },
            dismissButton = { TextButton(onClick = onDismissExisting) { Text("Cerrar") } },
        )
    }
}

@Composable
private fun Form(state: NewIssueUiState, onChange: (Long, String) -> Unit, onStep: (Long, Int) -> Unit, onAdd: (Long) -> Unit, onSend: () -> Unit, onBackToOrders: () -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(IspSpacing.md),
        ) {
            Text("Para la orden ${state.header?.code.orEmpty()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            state.header?.takeIf { it.customer.isNotBlank() || it.detail.isNotBlank() }?.let { OrderCard(it) }
            if (state.lines.isEmpty()) {
                Text("El plan no sugiere materiales para esta orden. Agrega los que necesites.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Section("Equipos", state.equipment, onChange, onStep)
            Section("Materiales", state.materials, onChange, onStep)
            OutlinedButton(
                onClick = { picking = true },
                modifier = Modifier.fillMaxWidth().height(TARGET).testTag(NewIssueTestTags.ADD),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(IspSpacing.lg))
                Spacer(Modifier.width(IspSpacing.sm))
                Text("Agregar artículo", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        Footer(state, onSend, onBackToOrders)
    }
    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Agregar artículo") },
            text = {
                if (state.pickable.isEmpty()) {
                    Text("No hay más artículos en el catálogo.")
                } else {
                    LazyColumn {
                        items(state.pickable, key = { it.id }) { article ->
                            Text(
                                article.name,
                                Modifier.fillMaxWidth().clickable { onAdd(article.id); picking = false }.padding(vertical = IspSpacing.md),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Cerrar") } },
        )
    }
}

@Composable
private fun OrderCard(header: OrderHeader) {
    Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md)) {
        Text(listOf(header.code, header.customer).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (header.detail.isNotBlank()) {
            Text(header.detail, Modifier.padding(top = IspSpacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Section(title: String, lines: List<RequestLine>, onChange: (Long, String) -> Unit, onStep: (Long, Int) -> Unit) {
    if (lines.isEmpty()) return
    Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card)) {
        lines.forEachIndexed { index, line ->
            if (index > 0) HorizontalDivider(color = IspTheme.colors.track)
            LineRow(line, onChange, onStep)
        }
    }
}

@Composable
private fun LineRow(line: RequestLine, onChange: (Long, String) -> Unit, onStep: (Long, Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = IspSpacing.lg, vertical = IspSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(line.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(line.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { onStep(line.articleId, -1) }, Modifier.size(TARGET).testTag(NewIssueTestTags.minus(line.articleId))) {
                Icon(Icons.Rounded.Remove, contentDescription = "Quitar uno de ${line.name}")
            }
            val isMeter = line.unit == ArticleUnit.METER
            Row(Modifier.width(METER_FIELD), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                BasicTextField(
                    value = line.text,
                    onValueChange = { onChange(line.articleId, it) },
                    modifier = Modifier.weight(1f).testTag(NewIssueTestTags.input(line.articleId)),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(keyboardType = if (isMeter) KeyboardType.Decimal else KeyboardType.Number),
                )
                if (isMeter) Text(" m", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { onStep(line.articleId, +1) }, Modifier.size(TARGET).testTag(NewIssueTestTags.plus(line.articleId))) {
                Icon(Icons.Rounded.Add, contentDescription = "Agregar uno de ${line.name}")
            }
        }
        line.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun Footer(state: NewIssueUiState, onSend: () -> Unit, onBackToOrders: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md),
        verticalArrangement = Arrangement.spacedBy(IspSpacing.sm),
    ) {
        state.sendError?.let { message ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (state.sendBlocked) {
                    TextButton(onClick = onBackToOrders, Modifier.testTag(NewIssueTestTags.BACK_TO_ORDERS)) { Text("Volver a Pedidos") }
                } else {
                    TextButton(onClick = onSend, Modifier.testTag(NewIssueTestTags.RETRY)) { Text("Reintentar") }
                }
            }
        }
        Text(NEW_ISSUE_FOOTER, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onSend, enabled = state.canSend, modifier = Modifier.fillMaxWidth().height(TARGET).testTag(NewIssueTestTags.SEND)) {
            if (state.sending) {
                CircularProgressIndicator(Modifier.size(IspSpacing.xl), strokeWidth = IspSpacing.xs, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text(NEW_ISSUE_SEND, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
