package com.dscorp.ispadmin.observability

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.gson.Gson
import kotlinx.coroutines.delay
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class ObservabilityFlushWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {

    private val api: ObservabilityApi by inject()
    private val queue: ObservabilityQueue by inject()
    private val gson: Gson by inject(ObservabilityQualifiers.gson)
    private val config: ObservabilityConfig by inject()
    private val discards: ObservabilityDiscardCounter by inject()
    private val replaySender: ObservabilityReplaySender by inject()

    override suspend fun doWork(): Result {
        val outcome = runCatching {
            ObservabilityEventSender.flushWithOutcome(
                api = api,
                queue = queue,
                gson = gson,
                apiKey = config.apiKey,
                discards = discards
            )
        }.getOrDefault(ObsFlushOutcome.Retry(retryAfterMs = null))
        return when (outcome) {
            ObsFlushOutcome.Delivered -> {
                val replaysDone = runCatching { replaySender.retryPending() }.getOrDefault(false)
                if (replaysDone) Result.success() else Result.retry()
            }
            is ObsFlushOutcome.Retry -> {
                // WorkManager backoff starts at 30 s; waiting here first keeps the next
                // attempt after the server's Retry-After.
                outcome.retryAfterMs?.let { delay(it.coerceAtMost(MAX_RETRY_AFTER_WAIT_MS)) }
                Result.retry()
            }
        }
    }

    private companion object {
        // Workers are stopped after 10 minutes, so the in-worker wait stays well below that.
        const val MAX_RETRY_AFTER_WAIT_MS = 5L * 60 * 1000
    }
}
