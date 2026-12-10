package com.dscorp.ispadmin.observability

enum class WorkflowStatus(val wireValue: String) {
    SUCCESS("success"),
    FAILED("failed"),
    INTERRUPTED("interrupted")
}

data class ObsWorkflow(
    val id: String,
    val name: String,
    val category: String,
    val context: Map<String, Any?>,
    val startedAt: Long,
    /** Business id (subscription, payment, ticket) that joins related flows in obs-hub. */
    val correlationId: String? = null
)

object ObsWorkflowTags {
    const val ID = "workflowId"
    const val NAME = "workflowName"
    const val CATEGORY = "workflowCategory"
    const val STATUS = "workflowStatus"
    const val ACTION = "action"
    const val STEP_STATUS = "stepStatus"
    const val ERROR_CODE = "errorCode"

    fun active(workflow: ObsWorkflow): Map<String, Any?> = mapOf(
        ID to workflow.id,
        NAME to workflow.name,
        CATEGORY to workflow.category
    )

    fun closed(workflow: ObsWorkflow, status: WorkflowStatus): Map<String, Any?> =
        active(workflow) + (STATUS to status.wireValue)

    fun contextSnapshot(workflow: ObsWorkflow): Map<String, Any?> =
        linkedMapOf<String, Any?>(
            "id" to workflow.id,
            "name" to workflow.name,
            "category" to workflow.category,
            "startedAt" to workflow.startedAt
        ).apply { putAll(workflow.context) }
}

/**
 * Runs one step of [workflowId] (usually a backend call), timing it and sending it as a step.
 * A thrown error or a result matching [isFailure] counts as failed; a cancelled step is not sent.
 */
inline fun <T> ObservabilityClient.timedWorkflowStep(
    workflowId: String,
    action: String,
    isFailure: (T) -> Boolean = { false },
    block: () -> T
): T {
    val startedAt = System.currentTimeMillis()
    val result = try {
        block()
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        recordWorkflowStep(workflowId, action, System.currentTimeMillis() - startedAt, WorkflowStatus.FAILED)
        throw error
    }
    val status = if (isFailure(result)) WorkflowStatus.FAILED else WorkflowStatus.SUCCESS
    recordWorkflowStep(workflowId, action, System.currentTimeMillis() - startedAt, status)
    return result
}
