package com.dscorp.ispadmin.observability

import android.content.Context

/** Reasons from `telemetry.discards` in `docs/contrato-clientes.md`. */
object ObsDiscardReason {
    const val SERVER_REJECTED = "server_rejected"
}

/** Counts events the client had to drop, by reason, so they can be reported later. */
fun interface ObservabilityDiscardCounter {
    fun add(reason: String, count: Int)

    companion object {
        val None = ObservabilityDiscardCounter { _, _ -> }
    }
}

class SharedPreferencesDiscardCounter(context: Context) : ObservabilityDiscardCounter {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    override fun add(reason: String, count: Int) {
        if (count <= 0) return
        prefs.edit().putLong(reason, prefs.getLong(reason, 0L) + count).apply()
    }

    @Synchronized
    fun count(reason: String): Long = prefs.getLong(reason, 0L)

    private companion object {
        const val PREFS_NAME = "observability_discards"
    }
}
