package com.dscorp.ispadmin.data.repository

import com.dscorp.ispadmin.data.datasource.remote.ArticleDto
import com.dscorp.ispadmin.data.datasource.remote.FieldReportDto
import com.dscorp.ispadmin.data.datasource.remote.FieldReportRequestDto
import com.dscorp.ispadmin.data.datasource.remote.IssueDetailDto
import com.dscorp.ispadmin.data.datasource.remote.IssueLineDto
import com.dscorp.ispadmin.data.datasource.remote.IssueLineRequestDto
import com.dscorp.ispadmin.data.datasource.remote.IssueRequestDto
import com.dscorp.ispadmin.data.datasource.remote.IssueSummaryDto
import com.dscorp.ispadmin.data.datasource.remote.PickupListDto
import com.dscorp.ispadmin.data.datasource.remote.PickupRowDto
import com.dscorp.ispadmin.data.datasource.remote.PickupTicketDto
import com.dscorp.ispadmin.data.datasource.remote.PickupUnitDto
import com.dscorp.ispadmin.data.datasource.remote.ReportRequestDto
import com.dscorp.ispadmin.data.datasource.remote.ReportedLineDto
import com.dscorp.ispadmin.data.datasource.remote.RetiredDto
import com.dscorp.ispadmin.data.datasource.remote.RetiredReportDto
import com.dscorp.ispadmin.domain.model.inventory.Article
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.domain.model.inventory.FieldReport
import com.dscorp.ispadmin.domain.model.inventory.FieldReportInput
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueLine
import com.dscorp.ispadmin.domain.model.inventory.IssueReport
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.IssueSummary
import com.dscorp.ispadmin.domain.model.inventory.ItemCondition
import com.dscorp.ispadmin.domain.model.inventory.NewIssue
import com.dscorp.ispadmin.domain.model.inventory.PickupList
import com.dscorp.ispadmin.domain.model.inventory.PickupRow
import com.dscorp.ispadmin.domain.model.inventory.PickupTicket
import com.dscorp.ispadmin.domain.model.inventory.PickupUnit
import com.dscorp.ispadmin.domain.model.inventory.ReportedLine
import com.dscorp.ispadmin.domain.model.inventory.RetiredReport
import com.dscorp.ispadmin.domain.model.inventory.RetiredUnit
import com.dscorp.ispadmin.domain.model.inventory.SuggestedLine
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import java.math.BigDecimal
import java.time.LocalDate

internal fun IssueSummaryDto.toDomain() = IssueSummary(
    id = id,
    code = code.orEmpty(),
    status = IssueStatus.from(status),
    origin = origin,
    customerName = customerName,
    placeName = placeName,
    technicianName = technicianName,
    requestedAt = requestedAt,
    deliveredAt = deliveredAt,
    lineCount = lines ?: 0,
    overdueDays = overdueDays,
)

internal fun IssueDetailDto.toDomain() = Issue(
    id = id,
    code = code.orEmpty(),
    status = IssueStatus.from(status),
    origin = origin,
    installationOrderId = installationOrderId,
    assistanceTicketId = assistanceTicketId,
    customerName = customerName,
    placeName = placeName,
    technicianUserId = technicianUserId,
    technicianName = technicianName,
    requestedByName = requestedByName,
    requestedAt = requestedAt,
    deliveredByName = deliveredByName,
    deliveredAt = deliveredAt,
    rejectReason = rejectReason,
    lines = lines.orEmpty().map { it.toDomain() },
    reportedAt = reportedAt,
    settledByName = settledByName,
    settledAt = settledAt,
    retired = retired.orEmpty().map { it.toDomain() },
    reportedRetiredNoneNote = reportedRetiredNoneNote,
    retiredNoneNote = retiredNoneNote,
)

private fun IssueLineDto.toDomain() = IssueLine(
    id = id,
    articleId = articleId,
    articleName = articleName,
    tracking = Tracking.from(tracking),
    unit = ArticleUnit.from(unit),
    requestedQty = requestedQty ?: BigDecimal.ZERO,
    deliveredQty = deliveredQty,
    itemId = itemId,
    identifier = identifier,
    reportedInstalledQty = reportedInstalledQty,
    reportedReturnedQty = reportedReturnedQty,
    installedQty = installedQty,
    returnedQty = returnedQty,
)

private fun RetiredDto.toDomain() = RetiredUnit(
    id = id,
    itemId = itemId,
    identifier = identifier,
    reportedCondition = reportedCondition?.let(ItemCondition::from),
    reportedWithCharger = reportedWithCharger,
    received = received,
    condition = condition?.let(ItemCondition::from),
)

internal fun ArticleDto.toDomain() = Article(
    id = id,
    name = name.orEmpty(),
    category = category,
    tracking = Tracking.from(tracking),
    unit = ArticleUnit.from(unit),
    brand = brand,
    model = model,
    suggestedPerInstall = suggestedPerInstall,
    active = active ?: true,
)

internal fun PickupListDto.toDomain(): PickupList {
    val rows = items.orEmpty().map { it.toDomain() }
    return PickupList(total = total ?: rows.size, overdue = overdue ?: rows.count { it.overdue }, items = rows)
}

private fun PickupRowDto.toDomain() = PickupRow(
    itemId = itemId,
    article = article,
    identifier = identifier,
    subscriptionId = subscriptionId,
    customer = customer,
    phone = phone,
    address = address,
    placeId = placeId,
    place = place,
    cancelledAt = cancelledAt?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() },
    days = days,
    bucket = bucket,
    overdue = overdue ?: false,
    ticketId = ticketId,
    technicianId = technicianId,
    technicianName = technicianName,
    fieldReportedAt = fieldReportedAt,
    fieldReportHasUnits = fieldReportHasUnits ?: false,
)

internal fun PickupTicketDto.toDomain() = PickupTicket(
    ticketId = ticketId,
    ticketStatus = ticketStatus,
    subscriptionId = subscriptionId,
    customer = customer,
    phone = phone,
    address = address,
    place = place,
    technicianId = technicianId,
    technicianName = technicianName,
    createdAt = createdAt,
    closedAt = closedAt,
    outcome = outcome,
    units = units.orEmpty().map { it.toDomain() },
    fieldReport = fieldReport?.toDomain(),
    cancelledAt = cancelledAt,
    cancelledAtFromTicket = cancelledAtFromTicket,
)

private fun PickupUnitDto.toDomain() = PickupUnit(
    itemId = itemId,
    type = type,
    brand = brand,
    model = model,
    identifier = identifier,
    condition = condition?.let(ItemCondition::from),
    status = status,
)

private fun FieldReportDto.toDomain() = FieldReport(
    items = items.orEmpty().map { RetiredReport(it.identifier, ItemCondition.from(it.condition), it.withCharger) },
    note = note,
    reportedAt = reportedAt,
    reportedByName = reportedByName,
)

internal fun IssueLineRequestDto.toDomain() = SuggestedLine(articleId, quantity)

internal fun NewIssue.toDto() = IssueRequestDto(
    installationOrderId = installationOrderId,
    assistanceTicketId = assistanceTicketId,
    lines = lines.map { IssueLineRequestDto(it.articleId, it.quantity) },
)

internal fun IssueReport.toDto() = ReportRequestDto(
    installed = installed.map { it.toDto() },
    returned = returned.map { it.toDto() },
    retired = retired.map { it.toDto() },
    retiredNone = retiredNone,
    retiredNote = retiredNote,
)

private fun ReportedLine.toDto() = ReportedLineDto(articleId, quantity, identifiers)

private fun RetiredReport.toDto() = RetiredReportDto(identifier, condition.name, withCharger)

internal fun FieldReportInput.toDto() = FieldReportRequestDto(items.map { it.toDto() }, note)
