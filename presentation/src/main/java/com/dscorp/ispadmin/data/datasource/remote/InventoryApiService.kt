package com.dscorp.ispadmin.data.datasource.remote

import java.math.BigDecimal
import java.time.LocalDateTime
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Warehouse endpoints the staff app uses. With the module off every /api/inventory call answers 503 MODULE_DISABLED. */
interface InventoryApiService {
    /** A technician only ever gets their own issues: the Core ignores [technicianId] for that role. */
    @GET("api/inventory/issues")
    suspend fun getIssues(
        @Query("technicianId") technicianId: Int? = null,
        @Query("status") status: String? = null,
        @Query("installationOrderId") installationOrderId: Int? = null,
    ): List<IssueSummaryDto>

    @GET("api/inventory/issues/{id}")
    suspend fun getIssue(@Path("id") id: Long): IssueDetailDto

    @GET("api/inventory/issues/suggestion")
    suspend fun getSuggestion(@Query("installationOrderId") installationOrderId: Int): List<IssueLineRequestDto>

    @POST("api/inventory/issues")
    suspend fun requestIssue(@Body body: IssueRequestDto): IssueDetailDto

    @POST("api/inventory/issues/{id}/cancel")
    suspend fun cancelIssue(@Path("id") id: Long): IssueDetailDto

    @POST("api/inventory/issues/{id}/report")
    suspend fun reportIssue(@Path("id") id: Long, @Body body: ReportRequestDto): IssueDetailDto

    @GET("api/inventory/articles")
    suspend fun getArticles(): List<ArticleDto>

    @GET("api/inventory/pickups")
    suspend fun getPickups(): PickupListDto

    @GET("api/inventory/pickup-tickets/{ticketId}")
    suspend fun getPickupTicket(@Path("ticketId") ticketId: Int): PickupTicketDto

    @POST("api/inventory/pickup-tickets/{ticketId}/field-report")
    suspend fun fieldReport(@Path("ticketId") ticketId: Int, @Body body: FieldReportRequestDto): PickupTicketDto

    /** Outside the inventory package: answers 200 even with the module off. */
    @GET("api/platform/capabilities")
    suspend fun getCapabilities(): CapabilitiesDto
}

data class CapabilitiesDto(val inventory: ModuleCapabilityDto? = null)

data class ModuleCapabilityDto(val enabled: Boolean? = null)

data class IssueSummaryDto(
    val id: Long = 0,
    val code: String? = null,
    val status: String? = null,
    val origin: String? = null,
    val customerName: String? = null,
    val placeName: String? = null,
    val technicianName: String? = null,
    val requestedAt: LocalDateTime? = null,
    val deliveredAt: LocalDateTime? = null,
    val lines: Int? = null,
    val overdueDays: Int? = null,
)

/** Cost fields the Core also sends (installedCost) are left out on purpose: technicians never see costs. */
data class IssueDetailDto(
    val id: Long = 0,
    val code: String? = null,
    val status: String? = null,
    val origin: String? = null,
    val installationOrderId: Int? = null,
    val assistanceTicketId: Int? = null,
    val customerName: String? = null,
    val placeName: String? = null,
    val technicianUserId: Int? = null,
    val technicianName: String? = null,
    val requestedByName: String? = null,
    val requestedAt: LocalDateTime? = null,
    val deliveredByName: String? = null,
    val deliveredAt: LocalDateTime? = null,
    val rejectReason: String? = null,
    val lines: List<IssueLineDto>? = null,
    val reportedAt: LocalDateTime? = null,
    val settledByName: String? = null,
    val settledAt: LocalDateTime? = null,
    val retired: List<RetiredDto>? = null,
    val reportedRetiredNoneNote: String? = null,
    val retiredNoneNote: String? = null,
)

data class IssueLineDto(
    val id: Long = 0,
    val articleId: Long = 0,
    val articleName: String? = null,
    val tracking: String? = null,
    val unit: String? = null,
    val requestedQty: BigDecimal? = null,
    val deliveredQty: BigDecimal? = null,
    val itemId: Long? = null,
    val identifier: String? = null,
    val reportedInstalledQty: BigDecimal? = null,
    val reportedReturnedQty: BigDecimal? = null,
    val installedQty: BigDecimal? = null,
    val returnedQty: BigDecimal? = null,
)

data class RetiredDto(
    val id: Long = 0,
    val itemId: Long? = null,
    val identifier: String? = null,
    val reportedCondition: String? = null,
    val reportedWithCharger: Boolean? = null,
    val received: Boolean? = null,
    val condition: String? = null,
)

data class IssueLineRequestDto(val articleId: Long = 0, val quantity: BigDecimal = BigDecimal.ZERO)

/** Exactly one of [installationOrderId] and [assistanceTicketId]; a technician omits [technicianUserId]. */
data class IssueRequestDto(
    val installationOrderId: Int? = null,
    val assistanceTicketId: Int? = null,
    val technicianUserId: Int? = null,
    val lines: List<IssueLineRequestDto> = emptyList(),
)

data class ReportedLineDto(val articleId: Long, val quantity: BigDecimal? = null, val identifiers: List<String> = emptyList())

data class RetiredReportDto(val identifier: String, val condition: String, val withCharger: Boolean? = null)

data class ReportRequestDto(
    val installed: List<ReportedLineDto>,
    val returned: List<ReportedLineDto>,
    val retired: List<RetiredReportDto>,
    val retiredNone: Boolean,
    val retiredNote: String? = null,
)

/** Stock, damaged/issued counts and stockValue are also sent but never mapped (cost data). */
data class ArticleDto(
    val id: Long = 0,
    val name: String? = null,
    val category: String? = null,
    val tracking: String? = null,
    val unit: String? = null,
    val brand: String? = null,
    val model: String? = null,
    val suggestedPerInstall: BigDecimal? = null,
    val active: Boolean? = null,
)

data class PickupListDto(val total: Int? = null, val overdue: Int? = null, val items: List<PickupRowDto>? = null)

/** [cancelledAt] arrives as yyyy-MM-dd and the app's Gson only knows LocalDateTime, so it stays a String here. */
data class PickupRowDto(
    val itemId: Long = 0,
    val article: String? = null,
    val identifier: String? = null,
    val subscriptionId: Int? = null,
    val customer: String? = null,
    val phone: String? = null,
    val address: String? = null,
    val placeId: Int? = null,
    val place: String? = null,
    val cancelledAt: String? = null,
    val days: Int? = null,
    val bucket: String? = null,
    val overdue: Boolean? = null,
    val ticketId: Int? = null,
    val technicianId: Int? = null,
    val technicianName: String? = null,
    val fieldReportedAt: LocalDateTime? = null,
    val fieldReportHasUnits: Boolean? = null,
)

data class PickupUnitDto(
    val itemId: Long = 0,
    val type: String? = null,
    val brand: String? = null,
    val model: String? = null,
    val identifier: String? = null,
    val condition: String? = null,
    val status: String? = null,
)

data class FieldReportDto(
    val items: List<RetiredReportDto>? = null,
    val note: String? = null,
    val reportedAt: LocalDateTime? = null,
    val reportedByName: String? = null,
)

data class PickupTicketDto(
    val ticketId: Int = 0,
    val ticketStatus: String? = null,
    val subscriptionId: Int? = null,
    val customer: String? = null,
    val phone: String? = null,
    val address: String? = null,
    val place: String? = null,
    val technicianId: Int? = null,
    val technicianName: String? = null,
    val createdAt: LocalDateTime? = null,
    val closedAt: LocalDateTime? = null,
    val outcome: String? = null,
    val units: List<PickupUnitDto>? = null,
    val fieldReport: FieldReportDto? = null,
    val cancelledAt: LocalDateTime? = null,
    val cancelledAtFromTicket: Boolean = false,
)

data class FieldReportRequestDto(val items: List<RetiredReportDto>, val note: String? = null)
