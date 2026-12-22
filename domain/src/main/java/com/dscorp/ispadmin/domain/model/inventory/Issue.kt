package com.dscorp.ispadmin.domain.model.inventory

import java.math.BigDecimal
import java.time.LocalDateTime

enum class IssueStatus {
    REQUESTED, DELIVERED, REPORTED, SETTLED, REJECTED, CANCELLED, UNKNOWN;

    companion object {
        fun from(raw: String?): IssueStatus = entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

enum class ItemCondition {
    NEW, GOOD, DAMAGED, UNKNOWN;

    companion object {
        fun from(raw: String?): ItemCondition = entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

/** One row of the "Pedidos" list. It carries no order or ticket id: open the detail for that. */
data class IssueSummary(
    val id: Long,
    val code: String,
    val status: IssueStatus,
    val origin: String?,
    val customerName: String?,
    val placeName: String?,
    val technicianName: String?,
    val requestedAt: LocalDateTime?,
    val deliveredAt: LocalDateTime?,
    val lineCount: Int,
    val overdueDays: Int?,
)

data class IssueLine(
    val id: Long,
    val articleId: Long,
    val articleName: String?,
    val tracking: Tracking,
    val unit: ArticleUnit,
    val requestedQty: BigDecimal,
    val deliveredQty: BigDecimal?,
    val itemId: Long?,
    val identifier: String?,
    val reportedInstalledQty: BigDecimal?,
    val reportedReturnedQty: BigDecimal?,
    val installedQty: BigDecimal?,
    val returnedQty: BigDecimal?,
)

/** A unit taken back from the customer, as reported by the technician and as received. */
data class RetiredUnit(
    val id: Long,
    val itemId: Long?,
    val identifier: String?,
    val reportedCondition: ItemCondition?,
    val reportedWithCharger: Boolean?,
    val received: Boolean?,
    val condition: ItemCondition?,
)

/** A materials issue ("salida"). Exactly one of [installationOrderId] and [assistanceTicketId] is set. */
data class Issue(
    val id: Long,
    val code: String,
    val status: IssueStatus,
    val origin: String?,
    val installationOrderId: Int?,
    val assistanceTicketId: Int?,
    val customerName: String?,
    val placeName: String?,
    val technicianUserId: Int?,
    val technicianName: String?,
    val requestedByName: String?,
    val requestedAt: LocalDateTime?,
    val deliveredByName: String?,
    val deliveredAt: LocalDateTime?,
    val rejectReason: String?,
    val lines: List<IssueLine>,
    val reportedAt: LocalDateTime?,
    val settledByName: String?,
    val settledAt: LocalDateTime?,
    val retired: List<RetiredUnit>,
    val reportedRetiredNoneNote: String?,
    val retiredNoneNote: String?,
)

/** Suggested materials for an installation order (names come from the catalog). */
data class SuggestedLine(val articleId: Long, val quantity: BigDecimal)

/** Request body of a new issue: for an order or for a ticket, never both. */
data class NewIssue(
    val installationOrderId: Int? = null,
    val assistanceTicketId: Int? = null,
    val lines: List<SuggestedLine>,
)

/** SERIAL articles go by [identifiers]; QUANTITY articles go by [quantity]. */
data class ReportedLine(val articleId: Long, val quantity: BigDecimal? = null, val identifiers: List<String> = emptyList())

data class RetiredReport(val identifier: String, val condition: ItemCondition, val withCharger: Boolean? = null)

data class IssueReport(
    val installed: List<ReportedLine>,
    val returned: List<ReportedLine>,
    val retired: List<RetiredReport>,
    val retiredNone: Boolean,
    val retiredNote: String? = null,
)
