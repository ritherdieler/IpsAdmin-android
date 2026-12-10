package com.dscorp.ispadmin.observability

/**
 * One run of a business flow (`<área>.<acción>`) in obs-hub: timed steps, then one end.
 * Closes only its own run, ends at most once, and does nothing but run the steps without a client.
 */
class ObsFlowRun private constructor(
    @PublishedApi internal val client: ObservabilityClient?,
    @PublishedApi internal val id: String?
) {
    private var ended = false

    inline fun <T> step(action: String, isFailure: (T) -> Boolean = { false }, block: () -> T): T {
        val runClient = client ?: return block()
        val runId = id ?: return block()
        return runClient.timedWorkflowStep(runId, action, isFailure, block)
    }

    fun end(
        status: WorkflowStatus,
        reason: String? = null,
        data: Map<String, Any?> = emptyMap(),
        errorCode: String? = null,
        correlationId: String? = null
    ) {
        if (ended) return
        ended = true
        val runId = id ?: return
        client?.endWorkflow(status, reason, data, runId, errorCode, correlationId)
    }

    companion object {
        fun start(
            client: ObservabilityClient?,
            name: String,
            category: String,
            context: Map<String, Any?> = emptyMap(),
            correlationId: String? = null
        ): ObsFlowRun {
            val id = client?.startWorkflow(
                name,
                category,
                mapOf("feature" to category) + context,
                null,
                correlationId
            )
            return ObsFlowRun(client, id)
        }
    }
}
