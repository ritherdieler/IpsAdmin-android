package com.dscorp.ispadmin.presentation.ui.features.main

import android.content.Context
import android.content.Intent
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
