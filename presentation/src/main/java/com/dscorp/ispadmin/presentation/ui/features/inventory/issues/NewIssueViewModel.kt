package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.inventory.Article
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.NewIssue
import com.dscorp.ispadmin.domain.model.inventory.SuggestedLine
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import com.dscorp.ispadmin.presentation.ui.features.home.FieldGateway
import java.math.BigDecimal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val NEW_ISSUE_LOAD_ERROR = "No se pudo preparar el pedido. Revisa tu conexión y vuelve a intentar."
const val HINT_SUGGESTED = "Sugerida por el plan"
const val HINT_OPTIONAL = "Opcional"
const val HINT_ADDED = "Agregado por ti"
const val WHOLE_NUMBER_ERROR = "Usa un número entero"
const val INVALID_NUMBER_ERROR = "Número no válido"
private const val MAX_INPUT_LENGTH = 8
private val EQUIPMENT_CATEGORIES = setOf("ONU", "ROUTER", "REPEATER", "ANTENNA", "TV_DECODER", "OTHER_EQUIPMENT")

enum class LineSection { EQUIPMENT, MATERIAL }

/** «OI-1216» · customer and address of the order the materials are for; the Core's order list has no plan name. */
data class OrderHeader(val code: String, val customer: String, val detail: String)

/** One row of the form. [text] is exactly what the technician typed: it is parsed on demand, never trusted. */
data class RequestLine(
    val articleId: Long,
    val name: String,
    val unit: ArticleUnit,
    val tracking: Tracking,
    val section: LineSection,
    val hint: String,
    val text: String,
) {
    private val parsed: Parsed get() = parseQuantity(text, unit)
    val quantity: BigDecimal? get() = (parsed as? Parsed.Valid)?.value
    val error: String? get() = (parsed as? Parsed.Invalid)?.message
}

/** The Core refused the request because the order already has an open issue; [issueId] is that issue. */
data class ExistingIssue(val message: String, val issueId: Long)

sealed interface NewIssueNavigation {
    data object Sent : NewIssueNavigation
    data class OpenIssue(val issueId: Long) : NewIssueNavigation
}

data class NewIssueUiState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val loadError: String? = null,
    val moduleOff: Boolean = false,
    val header: OrderHeader? = null,
    val lines: List<RequestLine> = emptyList(),
    val catalog: List<Article> = emptyList(),
    val sending: Boolean = false,
    val sendError: String? = null,
    /** The error will not go away by resending (409 with no open issue to show): hide «Reintentar». */
    val sendBlocked: Boolean = false,
    val existing: ExistingIssue? = null,
    val navigation: NewIssueNavigation? = null,
) {
    val equipment: List<RequestLine> get() = lines.filter { it.section == LineSection.EQUIPMENT }
    val materials: List<RequestLine> get() = lines.filter { it.section == LineSection.MATERIAL }

    /** Active catalog articles that are not in the form yet (what the picker offers). */
    val pickable: List<Article> get() = catalog.filter { article -> article.active && lines.none { it.articleId == article.id } }

    private val toSend: List<RequestLine> get() = lines.filter { (it.quantity ?: BigDecimal.ZERO).signum() > 0 }
    val canSend: Boolean get() = loaded && !sending && lines.none { it.error != null } && toSend.isNotEmpty()
}

sealed interface Parsed {
    data class Valid(val value: BigDecimal) : Parsed
    data class Invalid(val message: String) : Parsed
}

/** Accepts «.» or «,» as decimal separator; units must be whole numbers, meters may carry decimals. Blank counts as 0. */
fun parseQuantity(text: String, unit: ArticleUnit): Parsed {
    val clean = text.trim().replace(',', '.')
    if (clean.isEmpty()) return Parsed.Valid(BigDecimal.ZERO)
    val value = clean.toBigDecimalOrNull() ?: return Parsed.Invalid(INVALID_NUMBER_ERROR)
    if (value.signum() < 0) return Parsed.Invalid(INVALID_NUMBER_ERROR)
    if (unit != ArticleUnit.METER && value.stripTrailingZeros().scale() > 0) return Parsed.Invalid(WHOLE_NUMBER_ERROR)
    return Parsed.Valid(value)
}

/** «Pedir equipos»: prefilled from the plan's suggestion; the technician adjusts and sends it to the secretary. */
class NewIssueViewModel(
    private val orderId: Int,
    private val inventory: InventoryRepository,
    private val field: FieldGateway,
    private val mainImmediate: CoroutineDispatcher,
) : ViewModel() {
    private val state = MutableStateFlow(NewIssueUiState())
    val uiState: StateFlow<NewIssueUiState> = state

    fun load() {
        val current = state.value
        if (!current.loaded && !current.loading) reload()
    }

    fun reload() {
        if (state.value.loading) return
        state.update { it.copy(loading = true, loadError = null, moduleOff = false) }
        viewModelScope.launch(mainImmediate) {
            val next = try {
                fetch()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.value.copy(loading = false, loadError = NEW_ISSUE_LOAD_ERROR)
            }
            state.value = next
        }
    }

    private suspend fun fetch(): NewIssueUiState = coroutineScope {
        val suggestion = async { inventory.getSuggestion(orderId) }
        val articles = async { inventory.getArticles() }
        val header = async { loadHeader() }
        val suggested = suggestion.await()
        val catalogResult = articles.await()
        val current = state.value
        when {
            suggested is InventoryResult.ModuleOff || catalogResult is InventoryResult.ModuleOff -> current.copy(loading = false, moduleOff = true)
            suggested is InventoryResult.Failure -> current.copy(loading = false, loadError = suggested.message)
            catalogResult is InventoryResult.Failure -> current.copy(loading = false, loadError = catalogResult.message)
            suggested is InventoryResult.Success && catalogResult is InventoryResult.Success -> {
                val catalog = catalogResult.data
                val byId = catalog.filter { it.active }.associateBy { it.id }
                // A suggested article that is gone from the active catalog would make the whole request fail: leave it out.
                val lines = suggested.data.mapNotNull { line -> byId[line.articleId]?.let { requestLine(it, line) } }
                current.copy(loading = false, loaded = true, loadError = null, header = header.await(), catalog = catalog, lines = lines)
            }
            else -> current.copy(loading = false, loadError = NEW_ISSUE_LOAD_ERROR)
        }
    }

    /** The header is decoration: if the order list cannot be read, the screen still works with the code alone. */
    private suspend fun loadHeader(): OrderHeader {
        val fallback = OrderHeader("OI-$orderId", "", "")
        val userId = field.currentUser()?.id ?: return fallback
        return try {
            val order = field.technicianOrders(userId).firstOrNull { it.id == orderId } ?: return fallback
            OrderHeader(
                code = "OI-$orderId",
                customer = "${order.customerFirstName} ${order.customerLastName}".titleCase(),
                detail = order.customerAddress.trim(),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            fallback
        }
    }

    private fun requestLine(article: Article, suggestion: SuggestedLine) = RequestLine(
        articleId = article.id,
        name = article.name,
        unit = article.unit,
        tracking = article.tracking,
        section = sectionOf(article),
        hint = if (suggestion.quantity.signum() > 0) HINT_SUGGESTED else HINT_OPTIONAL,
        text = suggestion.quantity.stripTrailingZeros().toPlainString(),
    )

    private fun sectionOf(article: Article) =
        if (article.category in EQUIPMENT_CATEGORIES || (article.category == null && article.tracking == Tracking.SERIAL)) LineSection.EQUIPMENT else LineSection.MATERIAL

    fun onQuantityChange(articleId: Long, raw: String) {
        val text = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(MAX_INPUT_LENGTH)
        updateLine(articleId) { it.copy(text = text) }
    }

    /** The − and + buttons: one unit or one meter at a time, never below zero. */
    fun step(articleId: Long, delta: Int) {
        updateLine(articleId) { line ->
            val next = ((line.quantity ?: BigDecimal.ZERO) + BigDecimal(delta)).max(BigDecimal.ZERO)
            line.copy(text = next.stripTrailingZeros().toPlainString())
        }
    }

    /** Adds an article the plan did not suggest, starting at 1; one already in the form just goes up by one. */
    fun addArticle(articleId: Long) {
        val current = state.value
        if (current.lines.any { it.articleId == articleId }) return step(articleId, +1)
        val article = current.catalog.firstOrNull { it.id == articleId && it.active } ?: return
        val line = requestLine(article, SuggestedLine(articleId, BigDecimal.ONE)).copy(hint = HINT_ADDED)
        state.update { it.copy(lines = it.lines + line, sendError = null) }
    }

    private fun updateLine(articleId: Long, change: (RequestLine) -> RequestLine) = state.update { current ->
        current.copy(lines = current.lines.map { if (it.articleId == articleId) change(it) else it }, sendError = null)
    }

    /** Sends the request; also the «Reintentar» action. Ignored while a send is running, so a double tap sends once. */
    fun send() {
        val current = state.value
        if (!current.canSend) return
        val request = NewIssue(
            installationOrderId = orderId,
            lines = current.lines.mapNotNull { line -> line.quantity?.takeIf { it.signum() > 0 }?.let { SuggestedLine(line.articleId, it) } },
        )
        state.update { it.copy(sending = true, sendError = null, sendBlocked = false) }
        viewModelScope.launch(mainImmediate) {
            when (val result = inventory.requestIssue(request)) {
                // `sending` stays true on success: the screen is about to leave and a late tap must not send again.
                is InventoryResult.Success -> state.update { it.copy(navigation = NewIssueNavigation.Sent) }
                InventoryResult.ModuleOff -> state.update { it.copy(sending = false, moduleOff = true) }
                is InventoryResult.Failure -> handleFailure(result)
            }
        }
    }

    private suspend fun handleFailure(failure: InventoryResult.Failure) {
        val conflict = failure.code == HTTP_CONFLICT
        val existing = if (conflict) findOpenIssue() else null
        state.update {
            when {
                existing != null -> it.copy(sending = false, existing = ExistingIssue(failure.message, existing))
                else -> it.copy(sending = false, sendError = failure.message, sendBlocked = conflict)
            }
        }
    }

    /** The Core's 409 carries only the issue code in its text, so ask for the order's issues and take the live one. */
    private suspend fun findOpenIssue(): Long? {
        val result = inventory.getIssues(installationOrderId = orderId) as? InventoryResult.Success ?: return null
        return result.data.filter { it.status in OPEN_STATUSES }.maxByOrNull { it.id }?.id
    }

    fun openExisting() {
        val issueId = state.value.existing?.issueId ?: return
        state.update { it.copy(existing = null, navigation = NewIssueNavigation.OpenIssue(issueId)) }
    }

    fun dismissExisting() = state.update { it.copy(existing = null) }

    fun navigationHandled() = state.update { it.copy(navigation = null) }

    private companion object {
        const val HTTP_CONFLICT = 409
        val OPEN_STATUSES = setOf(IssueStatus.REQUESTED, IssueStatus.DELIVERED, IssueStatus.REPORTED)
    }
}
