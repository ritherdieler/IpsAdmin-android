package com.dscorp.ispadmin.observability

/**
 * How a client reacts to an obs-hub response, following `docs/contrato-clientes.md` §10.
 *
 * Only rejections tied to the payload itself (400, 413, 422) are dropped: retrying the same
 * body would fail forever and block the queue. Everything else (401, 403, 404, 408, 429, 5xx,
 * network errors) affects every batch alike, so the data is kept and retried later.
 */
internal enum class ObsHttpDisposition {
    DELIVERED,
    DISCARD,
    RETRY;

    companion object {
        private val PAYLOAD_REJECTIONS = setOf(400, 413, 422)

        fun of(code: Int): ObsHttpDisposition = when {
            code in 200..299 -> DELIVERED
            code in PAYLOAD_REJECTIONS -> DISCARD
            else -> RETRY
        }
    }
}

internal object ObsRetryAfter {
    const val TOO_MANY_REQUESTS = 429
    const val DEFAULT_429_DELAY_MS = 60_000L

    /** Parses `Retry-After` in seconds; a 429 without a usable header waits 60 s. */
    fun delayMs(code: Int, header: String?): Long? {
        val seconds = header?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
        return when {
            seconds != null -> seconds * 1_000L
            code == TOO_MANY_REQUESTS -> DEFAULT_429_DELAY_MS
            else -> null
        }
    }
}
