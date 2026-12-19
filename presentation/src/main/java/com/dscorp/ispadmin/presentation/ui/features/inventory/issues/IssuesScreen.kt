package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dscorp.ispadmin.presentation.designsystem.components.EmptyState
import com.dscorp.ispadmin.presentation.designsystem.components.ErrorState
import com.dscorp.ispadmin.presentation.designsystem.components.ListSkeleton
import com.dscorp.ispadmin.presentation.designsystem.components.StaleBanner
import com.dscorp.ispadmin.presentation.designsystem.components.StatusBadge
import com.dscorp.ispadmin.presentation.theme.IspShapes
import com.dscorp.ispadmin.presentation.theme.IspTheme
import com.dscorp.ispadmin.presentation.ui.features.inventory.ModuleOffNotice
import org.koin.androidx.compose.koinViewModel

const val PARTIAL_NOTICE = "Algunos pedidos se muestran sin su detalle."

object IssuesTestTags {
    const val LIST = "issues_list"
    fun chip(filter: IssuesFilter) = "issues_chip_${filter.name.lowercase()}"
    fun request(card: IssueCard) = "issues_request_${card.key}"
    fun pickUp(card: IssueCard) = "issues_pickup_${card.key}"
    fun card(card: IssueCard) = "issues_card_${card.key}"
}

/**
 * Calls [onRefresh] every time the screen is entered (first time, back from the detail or from a request, tab
 * reselected) and every time the app comes back to the foreground: a lifecycle observer replays ON_RESUME on attach.
 */
@Composable
internal fun RefreshOnEnter(onRefresh: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(onRefresh)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) current() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

/** «Pedidos» tab; see [RefreshOnEnter] for when it reloads. */
@Composable
fun IssuesRoute(onRequest: (orderId: Int) -> Unit, onOpenIssue: (issueId: Long) -> Unit, viewModel: IssuesViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RefreshOnEnter(viewModel::refresh)
    IssuesContent(state, viewModel::select, viewModel::refresh, onRequest, onOpenIssue)
}

/** a-ped-01 «App · Pedidos del técnico»: light header, chips Hoy / Por rendir / Cerradas, one card per order. */
@Composable
fun IssuesContent(
    state: IssuesUiState,
    onFilter: (IssuesFilter) -> Unit,
    onRetry: () -> Unit,
    onRequest: (orderId: Int) -> Unit,
    onOpenIssue: (issueId: Long) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Pedidos", fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
            Text("Equipos para mis instalaciones", fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            state.moduleOff -> ModuleOffNotice()
            state.groups == null && state.error != null -> ErrorState("No se pudieron cargar los pedidos", state.error, onRetry)
            state.groups == null -> Column(Modifier.padding(16.dp)) { ListSkeleton(rows = 3, label = "Cargando pedidos…") }
            else -> {
                (state.error ?: PARTIAL_NOTICE.takeIf { state.partial })?.let { text ->
                    StaleBanner(if (state.error != null) "No se pudo actualizar. $text" else text, onRetry, Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
                }
                FilterChips(state, onFilter)
                if (state.visible.isEmpty()) {
                    val (title, message) = emptyCopy(state.filter)
                    EmptyState(Icons.Rounded.Inventory2, title, message)
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize().testTag(IssuesTestTags.LIST),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.visible, key = { it.key }) { card -> IssueCardItem(card, onRequest, onOpenIssue) }
                    }
                }
            }
        }
    }
}

private fun emptyCopy(filter: IssuesFilter): Pair<String, String> = when (filter) {
    IssuesFilter.TODAY -> "Nada para hoy" to "Cuando tengas instalaciones asignadas, podrás pedir sus equipos desde aquí."
    IssuesFilter.TO_REPORT -> "Nada por rendir" to "Aquí aparecen los equipos que ya recogiste y falta rendir."
    IssuesFilter.CLOSED -> "Sin pedidos cerrados" to "Los pedidos que termines aparecerán aquí."
}

@Composable
private fun FilterChips(state: IssuesUiState, onFilter: (IssuesFilter) -> Unit) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IssuesFilter.entries.forEach { filter ->
            val count = when (filter) {
                IssuesFilter.TODAY -> state.groups?.today?.size
                IssuesFilter.TO_REPORT -> state.groups?.toReport?.size
                IssuesFilter.CLOSED -> null
            }
            FilterChip(filter.label, count, filter == state.filter, Modifier.testTag(IssuesTestTags.chip(filter))) { onFilter(filter) }
        }
    }
}

@Composable
private fun FilterChip(label: String, count: Int?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val container = if (selected) scheme.primary else IspTheme.colors.card
    val content = if (selected) scheme.onPrimary else scheme.onSurface
    Row(
        modifier.heightIn(min = 48.dp).selectable(selected = selected, role = Role.Tab, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.height(32.dp).background(container, IspShapes.pill).border(1.dp, if (selected) scheme.primary else scheme.outline, IspShapes.pill)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = content)
            count?.let { Text(it.toString(), Modifier.alpha(0.8f), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = content) }
        }
    }
}

@Composable
private fun IssueCardItem(card: IssueCard, onRequest: (Int) -> Unit, onOpenIssue: (Long) -> Unit) {
    val colors = IspTheme.colors
    val open = card.issueId?.let { id -> Modifier.clickable(role = Role.Button) { onOpenIssue(id) } } ?: Modifier
    Column(
        Modifier.fillMaxWidth().testTag(IssuesTestTags.card(card)).background(colors.card, IspShapes.card).then(open).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(card.code, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.weight(1f))
            StatusBadge(card.statusUi.label, card.statusUi.tone)
        }
        Text(card.customer, Modifier.padding(top = 8.dp), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
        if (card.detail.isNotEmpty()) {
            Text(card.detail, Modifier.padding(top = 4.dp), fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(card.items, Modifier.padding(top = 8.dp), fontSize = 13.sp, lineHeight = 18.sp)
        if (card.canPickUp) {
            val id = card.issueId
            Button(
                onClick = { id?.let(onOpenIssue) },
                modifier = Modifier.padding(top = 12.dp).fillMaxWidth().height(48.dp).testTag(IssuesTestTags.pickUp(card)),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
            ) { Text("Ver qué recoger", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        } else if (card.canRequest) {
            val orderId = card.orderId
            Button(
                onClick = { orderId?.let(onRequest) },
                modifier = Modifier.padding(top = 12.dp).fillMaxWidth().height(48.dp).testTag(IssuesTestTags.request(card)),
                colors = ButtonDefaults.buttonColors(containerColor = colors.selectedContainer, contentColor = colors.onSelectedContainer),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Pedir equipos", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
