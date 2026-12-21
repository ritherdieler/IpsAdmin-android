package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dscorp.ispadmin.domain.model.inventory.PickupTicket
import com.dscorp.ispadmin.presentation.designsystem.components.BadgeTone
import com.dscorp.ispadmin.presentation.designsystem.components.InlineNote
import com.dscorp.ispadmin.presentation.designsystem.components.StatusBadge
import com.dscorp.ispadmin.presentation.theme.IspShapes
import com.dscorp.ispadmin.presentation.theme.IspSpacing
import com.dscorp.ispadmin.presentation.theme.IspTheme
import com.dscorp.ispadmin.presentation.ui.features.subscriptiondetail.ficha.FICHA_ZONE
import com.dscorp.ispadmin.presentation.ui.features.supportTicket.list.compose.ContactIntentHelper
import java.time.LocalDate
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

const val PICKUP_REGISTER = "Registrar recojo"
const val PICKUP_NOT_COLLECTED = "No se pudo recoger"
const val PICKUP_BLOCK_RETRY = "Reintentar"
const val PICKUP_TICKET_FOOTER = "Este ticket no envía encuesta y el cliente no lo ve en Mi GigaFiber."

object PickupTicketBlockTestTags {
    const val BLOCK = "pickup_block"
    const val REGISTER = "pickup_register"
    const val RETRY = "pickup_block_retry"
    const val NOT_COLLECTED = "pickup_not_collected"
    const val FIELD_NOTE = "pickup_field_note"
}

/** Equipment-to-collect block of a pickup ticket (a-rec-01); the ticket screen decides when it applies (see [isPickupTicket]). */
@Composable
fun PickupTicketRoute(ticketId: Int, onRegister: () -> Unit, onNotCollected: () -> Unit, viewModel: PickupTicketBlockViewModel = koinViewModel(key = "pickup-$ticketId") { parametersOf(ticketId) }) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(ticketId) { viewModel.load() }
    val context = LocalContext.current
    PickupTicketBlock(
        state = state,
        today = LocalDate.now(FICHA_ZONE),
        onRetry = viewModel::load,
        onRegister = onRegister,
        onNotCollected = onNotCollected,
        onCall = { phone -> ContactIntentHelper.openDialer(context, phone) },
        onWhatsApp = { phone -> ContactIntentHelper.openWhatsApp(context, phone) },
        onDirections = { address -> openDirections(context, address) },
    )
}

internal fun openDirections(context: Context, address: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(address)}"))
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No maps app installed: nothing to open.
    }
}

@Composable
fun PickupTicketBlock(
    state: PickupBlockState,
    today: LocalDate,
    onRetry: () -> Unit,
    onRegister: () -> Unit,
    onNotCollected: () -> Unit,
    onCall: (String) -> Unit,
    onWhatsApp: (String) -> Unit,
    onDirections: (String) -> Unit,
) {
    when (state) {
        PickupBlockState.Hidden, PickupBlockState.Loading -> Unit
        is PickupBlockState.Unavailable -> Row(Modifier.fillMaxWidth().testTag(PickupTicketBlockTestTags.BLOCK), verticalAlignment = Alignment.CenterVertically) {
            Text(state.message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onRetry, Modifier.testTag(PickupTicketBlockTestTags.RETRY)) { Text(PICKUP_BLOCK_RETRY) }
        }
        is PickupBlockState.Ready -> Ready(state.ticket, today, onRegister, onNotCollected, onCall, onWhatsApp, onDirections)
    }
}

@Composable
private fun Ready(ticket: PickupTicket, today: LocalDate, onRegister: () -> Unit, onNotCollected: () -> Unit, onCall: (String) -> Unit, onWhatsApp: (String) -> Unit, onDirections: (String) -> Unit) {
    val closed = ticket.outcome != null || ticket.closedAt != null
    val reportedIdentifiers = ticket.fieldReport?.items?.map { normalizeIdentifier(it.identifier) }.orEmpty()
    val days = daysSince(ticket.createdAt?.toLocalDate(), today)
    val address = listOfNotNull(ticket.address?.takeIf { it.isNotBlank() }, ticket.place?.takeIf { it.isNotBlank() && ticket.address?.contains(it, ignoreCase = true) != true }).joinToString(", ")
    Column(Modifier.fillMaxWidth().testTag(PickupTicketBlockTestTags.BLOCK), verticalArrangement = Arrangement.spacedBy(IspSpacing.md)) {
        Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card).padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.sm)) {
            Text(ticket.customer.orEmpty().ifBlank { "Sin cliente" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val sub = listOfNotNull(ticket.subscriptionId?.let { "#$it" }, days?.let(::sinceBajaLabel)).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(IspSpacing.sm)) {
                val phone = ticket.phone?.takeIf { it.isNotBlank() }
                if (phone != null) {
                    ActionButton("Llamar", Icons.Outlined.Phone, Modifier.weight(1f)) { onCall(phone) }
                    ActionButton("WhatsApp", Icons.AutoMirrored.Outlined.Chat, Modifier.weight(1f)) { onWhatsApp(phone) }
                }
                if (address.isNotEmpty()) ActionButton("Cómo llegar", Icons.Outlined.Directions, Modifier.weight(1f)) { onDirections(address) }
            }
        }
        if (address.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card).padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.xs)) {
                Text("Dirección", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(address, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Text("Equipos a traer", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.fillMaxWidth().background(IspTheme.colors.card, IspShapes.card)) {
            if (ticket.units.isEmpty()) Text("Este ticket no lista equipos.", Modifier.padding(IspSpacing.lg), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ticket.units.forEachIndexed { index, unit ->
                if (index > 0) HorizontalDivider(color = IspTheme.colors.track)
                val reported = unit.identifier?.let { normalizeIdentifier(it) in reportedIdentifiers } == true
                Row(Modifier.fillMaxWidth().padding(horizontal = IspSpacing.lg, vertical = IspSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(unitTitle(unit), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        unit.identifier?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (reported) StatusBadge("Registrado", BadgeTone.Success) else StatusBadge("Pendiente", BadgeTone.Warning)
                }
            }
        }
        fieldNote(ticket, today)?.let { note ->
            InlineNote(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(note.title) }
                    note.whenText?.let { append(" · $it") }
                    append("\n${note.text}")
                },
                BadgeTone.Warning,
                Modifier.fillMaxWidth().testTag(PickupTicketBlockTestTags.FIELD_NOTE),
            )
        }
        val created = ticket.createdAt?.toLocalDate()?.let(::fullDate)
        Text(
            listOfNotNull("Ticket T-${ticket.ticketId}", created?.let { "creado automáticamente tras la baja del $it" }).joinToString(" · ") + ". $PICKUP_TICKET_FOOTER",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!closed) {
            Button(onClick = onRegister, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(PickupTicketBlockTestTags.REGISTER)) {
                Text(registerLabel(ticket), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(onClick = onNotCollected, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(PickupTicketBlockTestTags.NOT_COLLECTED)) {
                Text(PICKUP_NOT_COLLECTED, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(IspSpacing.lg))
        Spacer(Modifier.width(IspSpacing.xs))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

internal fun normalizeIdentifier(raw: String): String = raw.filterNot { it.isWhitespace() }.uppercase()
