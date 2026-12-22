package com.dscorp.ispadmin.data.repository

import com.dscorp.ispadmin.data.datasource.remote.InventoryApiService
import com.dscorp.ispadmin.domain.model.inventory.Article
import com.dscorp.ispadmin.domain.model.inventory.FieldReportInput
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueReport
import com.dscorp.ispadmin.domain.model.inventory.IssueSummary
import com.dscorp.ispadmin.domain.model.inventory.NewIssue
import com.dscorp.ispadmin.domain.model.inventory.PickupList
import com.dscorp.ispadmin.domain.model.inventory.PickupTicket
import com.dscorp.ispadmin.domain.model.inventory.SuggestedLine
import com.google.gson.JsonParser
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.HttpException

const val INVENTORY_NO_CONNECTION_MESSAGE = "Sin conexión. Revisa tu señal e inténtalo de nuevo."
const val INVENTORY_GENERIC_FAILURE_MESSAGE = "No pudimos completar la acción. Inténtalo de nuevo."
private const val MODULE_DISABLED_CODE = "MODULE_DISABLED"

class InventoryRepositoryImpl(private val api: InventoryApiService) : InventoryRepository {
    private val enabled = MutableStateFlow(false)
    private val resolved = MutableStateFlow(false)

    override fun isInventoryEnabled(): Flow<Boolean> = enabled.asStateFlow()

    override fun capabilitiesResolved(): Flow<Boolean> = resolved.asStateFlow()

    override suspend fun refreshCapabilities() {
        try {
            enabled.value = api.getCapabilities().inventory?.enabled == true
            resolved.value = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: HttpException) {
            if (error.isModuleDisabled()) {
                enabled.value = false
                resolved.value = true
            }
            // Any other HTTP failure (5xx, 401) says nothing about the module: keep what we knew and stay unresolved.
        } catch (_: IOException) {
            // No signal in the field: keep what we knew so the tabs do not vanish offline.
        } catch (_: Exception) {
            enabled.value = false
        }
    }

    override suspend fun getIssues(status: String?, installationOrderId: Int?): InventoryResult<List<IssueSummary>> =
        call { api.getIssues(status = status, installationOrderId = installationOrderId).map { it.toDomain() } }

    override suspend fun getIssue(id: Long): InventoryResult<Issue> = call { api.getIssue(id).toDomain() }

    override suspend fun getSuggestion(installationOrderId: Int): InventoryResult<List<SuggestedLine>> =
        call { api.getSuggestion(installationOrderId).map { it.toDomain() } }

    override suspend fun requestIssue(issue: NewIssue): InventoryResult<Issue> = call { api.requestIssue(issue.toDto()).toDomain() }

    override suspend fun cancelIssue(id: Long): InventoryResult<Issue> = call { api.cancelIssue(id).toDomain() }

    override suspend fun reportIssue(id: Long, report: IssueReport): InventoryResult<Issue> =
        call { api.reportIssue(id, report.toDto()).toDomain() }

    override suspend fun getArticles(): InventoryResult<List<Article>> = call { api.getArticles().map { it.toDomain() } }

    override suspend fun getPickups(): InventoryResult<PickupList> = call { api.getPickups().toDomain() }

    override suspend fun getPickupTicket(ticketId: Int): InventoryResult<PickupTicket> =
        call { api.getPickupTicket(ticketId).toDomain() }

    override suspend fun fieldReport(ticketId: Int, report: FieldReportInput): InventoryResult<PickupTicket> =
        call { api.fieldReport(ticketId, report.toDto()).toDomain() }

    private suspend fun <T> call(block: suspend () -> T): InventoryResult<T> = try {
        InventoryResult.Success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: HttpException) {
        error.toResult()
    } catch (_: IOException) {
        InventoryResult.Failure(INVENTORY_NO_CONNECTION_MESSAGE)
    } catch (_: Exception) {
        InventoryResult.Failure(INVENTORY_GENERIC_FAILURE_MESSAGE)
    }

    private fun errorJson(error: HttpException) = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
        ?.let { runCatching { JsonParser.parseString(it).asJsonObject }.getOrNull() }

    private fun HttpException.isModuleDisabled(): Boolean =
        code() == 503 && errorJson(this)?.get("code")?.takeIf { it.isJsonPrimitive }?.asString == MODULE_DISABLED_CODE

    private fun HttpException.toResult(): InventoryResult<Nothing> {
        val json = errorJson(this)
        if (code() == 503 && json?.get("code")?.takeIf { it.isJsonPrimitive }?.asString == MODULE_DISABLED_CODE) {
            enabled.value = false
            resolved.value = true
            return InventoryResult.ModuleOff
        }
        val coreMessage = json?.get("message")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
        val carriesCoreText = code() in setOf(400, 403, 404, 409)
        return InventoryResult.Failure(if (carriesCoreText && coreMessage != null) coreMessage else INVENTORY_GENERIC_FAILURE_MESSAGE, code())
    }
}
