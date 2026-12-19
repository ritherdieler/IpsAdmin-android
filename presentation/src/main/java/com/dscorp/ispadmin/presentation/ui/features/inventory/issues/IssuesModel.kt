package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import com.dscorp.ispadmin.data.model.InstallationOrderDto
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueLine
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.IssueSummary
import com.dscorp.ispadmin.presentation.designsystem.components.BadgeTone
import com.dscorp.ispadmin.presentation.util.clock12
import java.math.BigDecimal
import java.time.LocalDate

enum class IssuesFilter(val label: String) { TODAY("Hoy"), TO_REPORT("Por rendir"), CLOSED("Cerradas") }

/** Spanish label and badge tone for every Core status; [null] is an order that has no issue yet. */
data class IssueStatusUi(val label: String, val tone: BadgeTone)

fun issueStatusUi(status: IssueStatus?): IssueStatusUi = when (status) {
    null -> IssueStatusUi("Sin pedido", BadgeTone.Neutral)
    IssueStatus.REQUESTED -> IssueStatusUi("Esperando a secretaría", BadgeTone.Warning)
    IssueStatus.DELIVERED -> IssueStatusUi("Listo para recoger", BadgeTone.Success)
    IssueStatus.REPORTED -> IssueStatusUi("Rendición enviada", BadgeTone.Info)
    IssueStatus.SETTLED -> IssueStatusUi("Cerrado", BadgeTone.Neutral)
    IssueStatus.REJECTED -> IssueStatusUi("Rechazado", BadgeTone.Error)
    IssueStatus.CANCELLED -> IssueStatusUi("Cancelado", BadgeTone.Neutral)
    IssueStatus.UNKNOWN -> IssueStatusUi("En proceso", BadgeTone.Neutral)
}

/** Statuses for which the list loads the full issue (to join it with its order and show the items). */
val ACTIVE_ISSUE_STATUSES = setOf(IssueStatus.REQUESTED, IssueStatus.DELIVERED, IssueStatus.REPORTED)
private val CLOSED_STATUSES = setOf(IssueStatus.REPORTED, IssueStatus.SETTLED, IssueStatus.REJECTED, IssueStatus.CANCELLED)

/** One card of «Pedidos»: an installation order of mine (with or without issue) or a ticket-based issue. */
data class IssueCard(
    val key: String,
    val code: String,
    val status: IssueStatus?,
    val customer: String,
    val detail: String,
    val items: String,
    val orderId: Int?,
    val issueId: Long?,
    val forToday: Boolean,
    /** An order whose issue could not be checked (its detail failed to load): do not offer a new request. */
    val unverified: Boolean = false,
) {
    val statusUi: IssueStatusUi get() = issueStatusUi(status)
    val canRequest: Boolean get() = issueId == null && orderId != null && !unverified
    val canPickUp: Boolean get() = issueId != null && status == IssueStatus.DELIVERED
}

data class IssueGroups(val today: List<IssueCard>, val toReport: List<IssueCard>, val closed: List<IssueCard>) {
    operator fun get(filter: IssuesFilter): List<IssueCard> = when (filter) {
        IssuesFilter.TODAY -> today
        IssuesFilter.TO_REPORT -> toReport
        IssuesFilter.CLOSED -> closed
    }

    val isEmpty: Boolean get() = today.isEmpty() && toReport.isEmpty() && closed.isEmpty()
}

object IssuesModel {
    private const val NO_ISSUE_ITEMS = "Sin equipos pedidos"

    /**
     * [orders] are my open installation orders; [summaries] every issue of mine; [details] the full issues of the
     * active ones. An order joins the newest live issue that points at it (rejected or cancelled ones do not count).
     */
    fun build(orders: List<InstallationOrderDto>, summaries: List<IssueSummary>, details: Map<Long, Issue>, today: LocalDate, incomplete: Boolean = false): IssueGroups {
        val used = mutableSetOf<Long>()
        val orderCards = orders.sortedBy { it.scheduledDate }.map { order ->
            val issue = details.values
                .filter { it.installationOrderId == order.id && it.status != IssueStatus.REJECTED && it.status != IssueStatus.CANCELLED }
                .maxByOrNull { it.id }
            issue?.let { used += it.id }
            val scheduled = order.scheduledDate
            IssueCard(
                key = "order-${order.id}",
                code = "OI-${order.id}",
                status = issue?.status,
                customer = "${order.customerFirstName} ${order.customerLastName}".trim().titleCase(),
                detail = listOfNotNull(order.customerAddress.takeIf { it.isNotBlank() }, scheduled?.let { clock12(it.hour, it.minute) }).joinToString(" · "),
                items = issue?.let { itemsLine(it.lines) } ?: NO_ISSUE_ITEMS,
                orderId = order.id,
                issueId = issue?.id,
                forToday = scheduled == null || !scheduled.toLocalDate().isAfter(today),
                unverified = incomplete && issue == null,
            )
        }
        val detailCards = details.values.filter { it.id !in used }.sortedByDescending { it.id }.map { issue ->
            used += issue.id
            IssueCard(
                key = "issue-${issue.id}",
                code = issue.code,
                status = issue.status,
                customer = issue.customerName.orEmpty().titleCase().ifBlank { issue.origin.orEmpty() },
                detail = listOfNotNull(issue.placeName, issue.origin).distinct().joinToString(" · "),
                items = itemsLine(issue.lines),
                orderId = issue.installationOrderId,
                issueId = issue.id,
                forToday = issue.status == IssueStatus.REQUESTED || issue.status == IssueStatus.DELIVERED,
            )
        }
        val summaryCards = summaries.filter { it.id !in used }.sortedByDescending { it.id }.map { summary ->
            IssueCard(
                key = "issue-${summary.id}",
                code = summary.code,
                status = summary.status,
                customer = summary.customerName.orEmpty().titleCase().ifBlank { summary.origin.orEmpty() },
                detail = listOfNotNull(summary.placeName, summary.origin).distinct().joinToString(" · "),
                items = if (summary.lineCount == 1) "1 artículo" else "${summary.lineCount} artículos",
                orderId = null,
                issueId = summary.id,
                forToday = summary.status == IssueStatus.REQUESTED || summary.status == IssueStatus.DELIVERED,
            )
        }
        val all = orderCards + detailCards + summaryCards
        return IssueGroups(
            today = all.filter { it.forToday },
            toReport = all.filter { it.status == IssueStatus.DELIVERED },
            closed = all.filter { it.status in CLOSED_STATUSES },
        )
    }

    fun itemsLine(lines: List<IssueLine>): String = lines.joinToString(" · ") { it.label() }

    /** «ONU», «Conectores ×4», «Cable drop 150 m». */
    fun IssueLine.label(): String {
        val name = articleName?.takeIf { it.isNotBlank() } ?: "Artículo"
        val qty = (deliveredQty ?: requestedQty).stripTrailingZeros()
        val shown = qty.toPlainString()
        return when {
            unit == ArticleUnit.METER -> "$name $shown m"
            qty.compareTo(BigDecimal.ONE) == 0 -> name
            else -> "$name ×$shown"
        }
    }
}

/** «4», «150 m». */
fun formatQuantity(value: BigDecimal, unit: ArticleUnit): String =
    value.stripTrailingZeros().toPlainString() + if (unit == ArticleUnit.METER) " m" else ""

internal fun String.titleCase(): String = trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    .joinToString(" ") { word -> word.lowercase().replaceFirstChar { it.uppercase() } }
