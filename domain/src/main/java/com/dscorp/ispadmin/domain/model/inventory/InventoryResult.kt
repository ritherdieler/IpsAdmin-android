package com.dscorp.ispadmin.domain.model.inventory

/** Outcome of a warehouse call: the module can be switched off from the back office at any time. */
sealed interface InventoryResult<out T> {
    data class Success<out T>(val data: T) : InventoryResult<T>

    /** The Core answered 503 with code MODULE_DISABLED. */
    data object ModuleOff : InventoryResult<Nothing>

    /** [message] is ready to show: the Core's own text for rule errors, a friendly one otherwise. [code] is the HTTP status when the Core answered. */
    data class Failure(val message: String, val code: Int? = null) : InventoryResult<Nothing>
}
