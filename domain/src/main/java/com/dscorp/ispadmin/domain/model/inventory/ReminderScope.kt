package com.dscorp.ispadmin.domain.model.inventory

/** Who a pickup reminder counts: only the receiver's own pickups, or every pickup. */
enum class ReminderScope {
    OWN, ALL;

    companion object {
        fun from(raw: String?): ReminderScope? = entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}
