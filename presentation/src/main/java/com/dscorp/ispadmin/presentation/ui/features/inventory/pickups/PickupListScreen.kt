package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dscorp.ispadmin.domain.model.User.UserType
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import com.dscorp.ispadmin.presentation.designsystem.components.BadgeTone
import com.dscorp.ispadmin.presentation.designsystem.components.EmptyState
import com.dscorp.ispadmin.presentation.designsystem.components.ErrorState
import com.dscorp.ispadmin.presentation.designsystem.components.ListSkeleton
import com.dscorp.ispadmin.presentation.designsystem.components.ScreenTopBar
import com.dscorp.ispadmin.presentation.designsystem.components.StaleBanner
import com.dscorp.ispadmin.presentation.designsystem.components.StatusBadge
import com.dscorp.ispadmin.presentation.theme.IspShapes
import com.dscorp.ispadmin.presentation.theme.IspSpacing
import com.dscorp.ispadmin.presentation.theme.IspTheme
import com.dscorp.ispadmin.presentation.ui.features.inventory.ModuleOffNotice
import com.dscorp.ispadmin.presentation.ui.features.inventory.issues.RefreshOnEnter
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

object PickupListTestTags {
    const val LIST = "pickups_list"
    fun row(group: PickupGroup) = "pickups_row_${group.key}"
}

/** [scope] is the ReminderScope name of the notification that opened the list (null from «Más»). */
@Composable
fun PickupListRoute(
    scope: String?,
    role: UserType?,
    userId: Int?,
    onBack: () -> Unit,
    onOpenTicket: (Int) -> Unit,
    viewModel: PickupListViewModel = koinViewModel(key = "pickups-$scope-$role-$userId") { parametersOf(ReminderScope.from(scope), role, userId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RefreshOnEnter(viewModel::refresh)
    PickupListContent(state, onBack, viewModel::refresh, onOpenTicket)
}

/** a-rec-04 «Mis recojos» / «Sin asignar»: one card per ticket, the oldest baja first. */
@Composable
fun PickupListContent(state: PickupListUiState, onBack: () -> Unit, onRetry: () -> Unit, onOpenTicket: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenTopBar(title = state.mode.title, icon = Icons.AutoMirrored.Rounded.ArrowBack, iconDescription = "Atrás", onIconClick = onBack)
        val groups = state.groups
        when {
            state.moduleOff -> ModuleOffNotice()
            groups == null && state.error != null -> ErrorState("No se pudieron cargar los recojos", state.error, onRetry)
            groups == null -> Column(Modifier.padding(IspSpacing.lg)) { ListSkeleton(rows = 4, label = "Cargando recojos…") }
            else -> {
                state.error?.let { StaleBanner("No se pudo actualizar. $it", onRetry, Modifier.padding(horizontal = IspSpacing.lg).padding(top = IspSpacing.sm)) }
                if (groups.isEmpty()) {
                    EmptyState(Icons.Rounded.Inventory2, state.mode.emptyTitle, state.mode.emptyMessage)
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize().testTag(PickupListTestTags.LIST),
                        contentPadding = PaddingValues(horizontal = IspSpacing.lg, vertical = IspSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(IspSpacing.md),
                    ) {
                        items(groups, key = { it.key }) { group -> PickupCard(group, onOpenTicket) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickupCard(group: PickupGroup, onOpenTicket: (Int) -> Unit) {
    val ticketId = group.ticketId
    val open = if (ticketId != null) Modifier.clickable { onOpenTicket(ticketId) } else Modifier
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).background(IspTheme.colors.card, IspShapes.card).then(open).padding(IspSpacing.lg).testTag(PickupListTestTags.row(group)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(IspSpacing.xs)) {
            Text(group.customer.orEmpty().ifBlank { "Sin cliente" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(group.place?.takeIf { it.isNotBlank() }, group.articles.takeIf { it.isNotEmpty() }?.joinToString(" · ")).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(IspSpacing.xs)) {
            if (group.reported) StatusBadge("Recogido", BadgeTone.Success)
            group.days?.let { StatusBadge(daysLabel(it), if (group.overdue) BadgeTone.Error else BadgeTone.Neutral) }
        }
    }
}
