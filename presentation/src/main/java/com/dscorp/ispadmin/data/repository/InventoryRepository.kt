package com.dscorp.ispadmin.data.repository

import com.dscorp.ispadmin.domain.model.inventory.Article
import com.dscorp.ispadmin.domain.model.inventory.FieldReportInput
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueReport
import com.dscorp.ispadmin.domain.model.inventory.IssueSummary
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.NewIssue
import com.dscorp.ispadmin.domain.model.inventory.PickupList
import com.dscorp.ispadmin.domain.model.inventory.PickupTicket
import com.dscorp.ispadmin.domain.model.inventory.SuggestedLine
import kotlinx.coroutines.flow.Flow

/** Warehouse access for the staff app. Every call returns an [InventoryResult]; none throws on HTTP or network errors. */
interface InventoryRepository {
    /** Cached in memory. False until [refreshCapabilities] says otherwise; keeps the last value when a refresh has no network, false on any other failure. */
    fun isInventoryEnabled(): Flow<Boolean>

    /** True once a capabilities read answered (on or off); a failed read (no network, server error) leaves it as it was. Additive: does not change [isInventoryEnabled]. */
    fun capabilitiesResolved(): Flow<Boolean>

    /** Reads GET /api/platform/capabilities; call it when the app opens and when a session starts. */
    suspend fun refreshCapabilities()

    suspend fun getIssues(status: String? = null, installationOrderId: Int? = null): InventoryResult<List<IssueSummary>>
    suspend fun getIssue(id: Long): InventoryResult<Issue>
    suspend fun getSuggestion(installationOrderId: Int): InventoryResult<List<SuggestedLine>>
    suspend fun requestIssue(issue: NewIssue): InventoryResult<Issue>
    suspend fun cancelIssue(id: Long): InventoryResult<Issue>
    suspend fun reportIssue(id: Long, report: IssueReport): InventoryResult<Issue>
    suspend fun getArticles(): InventoryResult<List<Article>>
    suspend fun getPickups(): InventoryResult<PickupList>
    suspend fun getPickupTicket(ticketId: Int): InventoryResult<PickupTicket>
    suspend fun fieldReport(ticketId: Int, report: FieldReportInput): InventoryResult<PickupTicket>
}
