package com.dscorp.ispadmin.presentation.ui.features.main

import android.content.Context
import android.content.Intent
import com.dscorp.ispadmin.domain.model.User.UserType
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Where a warehouse notification asked the app to go; [scope] is null for the grouped notice. */
data class InventoryTarget(val action: String, val scope: ReminderScope?)

/**
 * Holds the destination of a tapped warehouse notification until the navigation graph consumes it.
 * With no session the value just stays here; nothing is lost between onCreate/onNewIntent and the graph.
 */
class PendingInventoryNavigation {
    private val _target = MutableStateFlow<InventoryTarget?>(null)
    val target: StateFlow<InventoryTarget?> = _target.asStateFlow()

    fun request(target: InventoryTarget) {
        _target.value = target
    }

    /** Reads the target from a notification tap; intents without one leave the holder untouched. */
    fun readFrom(intent: Intent?) {
        targetFrom(intent)?.let(::request)
    }

    /** Reads the tap target and strips it from [intent], so a recreated activity cannot replay it. */
    fun takeFrom(intent: Intent?) {
        readFrom(intent)
        intent?.removeExtra(EXTRA_ACTION)
        intent?.removeExtra(EXTRA_SCOPE)
    }

    fun consume() {
        _target.value = null
    }

    companion object {
        private const val EXTRA_ACTION = "inventory_action"
        private const val EXTRA_SCOPE = "inventory_scope"

        /** An open MainActivity receives onNewIntent instead of being recreated (keeps in-progress work). */
        const val TAP_FLAGS =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

        fun targetFrom(intent: Intent?): InventoryTarget? {
            val action = intent?.getStringExtra(EXTRA_ACTION)?.takeIf { it.isNotBlank() } ?: return null
            return InventoryTarget(action, ReminderScope.from(intent.getStringExtra(EXTRA_SCOPE)))
        }

        /** The intent a notification tap sends to [MainActivity]. */
        fun tapIntent(context: Context, target: InventoryTarget): Intent =
            Intent(context, MainActivity::class.java).apply {
                flags = TAP_FLAGS
                putExtra(EXTRA_ACTION, target.action)
                target.scope?.let { putExtra(EXTRA_SCOPE, it.name) }
            }
    }
}

/** The Core serves the pickup list to ADMIN, SECRETARY and TECHNICIAN only; other roles may hear the reminder but the tap just opens the app. */
fun canOpenPickups(role: UserType?): Boolean = role == UserType.ADMIN || role == UserType.SECRETARY || role == UserType.TECHNICIAN

enum class InventoryTapDecision { WAIT, NAVIGATE, DROP }

/** A tap waits while capabilities are unresolved; it navigates when the module is on and is dropped only when it is resolved off. */
fun decideInventoryTap(enabled: Boolean, resolved: Boolean): InventoryTapDecision = when {
    enabled -> InventoryTapDecision.NAVIGATE
    resolved -> InventoryTapDecision.DROP
    else -> InventoryTapDecision.WAIT
}

/** Serves the pending tap once capabilities say what to do; with a slow or failing network it simply keeps waiting (the next refresh unblocks it). */
suspend fun routeInventoryTap(
    pending: PendingInventoryNavigation,
    enabled: Flow<Boolean>,
    resolved: Flow<Boolean>,
    navigate: (InventoryTarget) -> Unit,
) {
    val target = pending.target.value ?: return
    val decision = combine(enabled, resolved, ::decideInventoryTap).first { it != InventoryTapDecision.WAIT }
    if (pending.target.value != target) return
    pending.consume()
    if (decision == InventoryTapDecision.NAVIGATE) navigate(target)
}
