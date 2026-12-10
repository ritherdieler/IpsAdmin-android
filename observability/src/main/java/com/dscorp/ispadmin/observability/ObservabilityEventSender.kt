package com.dscorp.ispadmin.observability

import com.google.gson.Gson
import java.util.UUID

sealed interface ObsFlushOutcome {
    data object Delivered : ObsFlushOutcome
    data class Retry(val retryAfterMs: Long?) : ObsFlushOutcome
}

object ObservabilityEventSender {

    suspend fun flush(
        api: ObservabilityApi,
        queue: ObservabilityEventStore,
        gson: Gson,
        apiKey: String,
        batchSize: Int = 100,
        discards: ObservabilityDiscardCounter = ObservabilityDiscardCounter.None
    ): Boolean = flushWithOutcome(api, queue, gson, apiKey, batchSize, discards) ==
        ObsFlushOutcome.Delivered

    suspend fun flushWithOutcome(
        api: ObservabilityApi,
        queue: ObservabilityEventStore,
        gson: Gson,
        apiKey: String,
        batchSize: Int = 100,
        discards: ObservabilityDiscardCounter = ObservabilityDiscardCounter.None
    ): ObsFlushOutcome {
        if (apiKey.isBlank()) return ObsFlushOutcome.Delivered
        while (true) {
            val lines = queue.readAll()
            if (lines.isEmpty()) return ObsFlushOutcome.Delivered
            val consumed = lines.take(batchSize)
            val events = consumed.mapNotNull {
                runCatching { gson.fromJson(it, ObsEventDto::class.java) }.getOrNull()
            }
            if (events.isEmpty()) {
                queue.removeFirst(consumed.size)
                continue
            }
            val correlationId = UUID.randomUUID().toString()
            val response = runCatching {
                api.sendEvents(apiKey, correlationId, ObsBatchRequest(events))
            }.getOrNull() ?: return ObsFlushOutcome.Retry(retryAfterMs = null)
            when (ObsHttpDisposition.of(response.code())) {
                ObsHttpDisposition.DELIVERED -> queue.removeFirst(consumed.size)
                ObsHttpDisposition.DISCARD -> {
                    queue.removeFirst(consumed.size)
                    discards.add(ObsDiscardReason.SERVER_REJECTED, consumed.size)
                }
                ObsHttpDisposition.RETRY -> return ObsFlushOutcome.Retry(
                    ObsRetryAfter.delayMs(response.code(), response.headers()["Retry-After"])
                )
            }
            if (consumed.size >= lines.size) return ObsFlushOutcome.Delivered
        }
    }
}
