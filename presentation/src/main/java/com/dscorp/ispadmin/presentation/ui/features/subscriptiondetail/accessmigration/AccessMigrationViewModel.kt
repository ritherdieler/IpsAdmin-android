package com.dscorp.ispadmin.presentation.ui.features.subscriptiondetail.accessmigration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.domain.model.AccessMigrationProgress
import com.dscorp.ispadmin.domain.model.AccessMigrationStage
import com.dscorp.ispadmin.domain.model.AccessMode
import com.dscorp.ispadmin.domain.model.InstallationType
import com.dscorp.ispadmin.domain.repository.AccessMigrationRepository
import com.dscorp.ispadmin.domain.usecase.subscription.PollAccessMigrationUseCase
import com.dscorp.ispadmin.observability.ObsFlowRun
import com.dscorp.ispadmin.observability.ObservabilityClient
import com.dscorp.ispadmin.observability.WorkflowStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AccessMigrationViewModel(
    private val repository: AccessMigrationRepository,
    private val pollAccessMigrationUseCase: PollAccessMigrationUseCase,
    private val mainImmediate: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val observability: ObservabilityClient? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccessMigrationUiState())
    val uiState: StateFlow<AccessMigrationUiState> = _uiState.asStateFlow()

    private var migrateJob: Job? = null

    fun onIntent(intent: AccessMigrationIntent) {
        when (intent) {
            is AccessMigrationIntent.Bind -> bind(intent)
            AccessMigrationIntent.StartMigration -> startMigration()
            AccessMigrationIntent.ClearError -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun bind(intent: AccessMigrationIntent.Bind) {
        val stage = AccessMigrationStage.parse(intent.migrationStage)
        val (label, value) = resolveNetworkAccess(
            accessMode = intent.accessMode,
            ip = intent.ip,
            pppoeUsername = intent.pppoeUsername,
        )
        _uiState.value = AccessMigrationUiState(
            subscriptionId = intent.subscriptionId,
            accessLabel = label,
            accessValue = value,
            canMigrate = canMigrateAccess(
                accessMode = intent.accessMode,
                installationType = intent.installationType,
                stage = stage,
            ),
            stage = stage,
            stageMessage = stage?.toUserMessage(),
        )
    }

    private fun startMigration() {
        if (migrateJob?.isActive == true) return
        val subscriptionId = _uiState.value.subscriptionId ?: return
        migrateJob = viewModelScope.launch(mainImmediate) {
            _uiState.update { it.copy(isMigrating = true, errorMessage = null) }
            val flow = ObsFlowRun.start(observability, FLOW_MIGRATE, FLOW_CATEGORY, correlationId = subscriptionId.toString())
            val started = runCatching { flow.step(STEP_START) { repository.startMigration(subscriptionId) } }
            val initial = started.getOrElse { error ->
                endFailedFlow(flow, error)
                _uiState.update {
                    it.copy(
                        isMigrating = false,
                        errorMessage = error.message ?: "No se pudo iniciar la migración a PPPoE",
                    )
                }
                return@launch
            }
            applyProgress(initial, keepMigrating = true)
            if (initial.done || initial.stage?.isTerminal() == true) {
                endFlowAt(flow, initial)
                return@launch
            }
            val polled = flow.step(STEP_WAIT, isFailure = { it.isFailure }) {
                pollAccessMigrationUseCase(subscriptionId) { progress ->
                    applyProgress(progress, keepMigrating = true)
                }
            }
            polled.fold(
                onSuccess = { progress ->
                    endFlowAt(flow, progress)
                    applyProgress(progress, keepMigrating = false)
                },
                onFailure = { error ->
                    endFailedFlow(flow, error)
                    _uiState.update {
                        it.copy(
                            isMigrating = false,
                            errorMessage = error.message ?: "No se pudo completar la migración a PPPoE",
                        )
                    }
                },
            )
        }
    }

    /** Success when the Core finished (done, quarantine); failed with the stage when it reverted or stranded. */
    private fun endFlowAt(flow: ObsFlowRun, progress: AccessMigrationProgress) {
        val stage = progress.stage
        val data = stage?.let { mapOf("stage" to it.name) }.orEmpty()
        if (stage?.isFailure() == true) {
            flow.end(WorkflowStatus.FAILED, data = data, errorCode = stage.name.lowercase())
            if (stage == AccessMigrationStage.FAILED_STRANDED) reportStranded(progress)
        } else {
            flow.end(WorkflowStatus.SUCCESS, data = data)
        }
    }

    /** The customer is left without service: reported as an error so an issue opens and someone acts. */
    private fun reportStranded(progress: AccessMigrationProgress) {
        val subscriptionId = _uiState.value.subscriptionId ?: return
        runCatching {
            observability?.reportError(
                AccessMigrationStrandedException(),
                STRANDED_REPORT_MESSAGE,
                "error",
                mapOf("action" to FLOW_MIGRATE, "subscriptionId" to subscriptionId.toString(), "stage" to progress.stage?.name),
            )
        }
    }

    private fun endFailedFlow(flow: ObsFlowRun, error: Throwable) {
        if (error is CancellationException) {
            flow.end(WorkflowStatus.INTERRUPTED)
        } else {
            flow.end(WorkflowStatus.FAILED, errorCode = error::class.simpleName)
        }
    }

    private fun applyProgress(progress: AccessMigrationProgress, keepMigrating: Boolean) {
        val username = progress.pppoeUsername?.trim()?.takeIf { it.isNotEmpty() }
        val terminal = progress.done || progress.stage?.isTerminal() == true
        val switchedToPppoe = progress.stage == AccessMigrationStage.DONE || username != null
        val error = when (progress.stage) {
            AccessMigrationStage.FAILED_STRANDED ->
                progress.failureReason?.takeIf { it.isNotBlank() }
                    ?: STRANDED_FALLBACK
            AccessMigrationStage.FAILED_REVERTED ->
                progress.failureReason?.takeIf { it.isNotBlank() }
                    ?: REVERTED_FALLBACK
            else -> null
        }
        _uiState.update { current ->
            current.copy(
                isMigrating = keepMigrating && !terminal,
                stage = progress.stage ?: current.stage,
                stageMessage = progress.message?.takeIf { it.isNotBlank() }
                    ?: progress.stage?.toUserMessage()
                    ?: current.stageMessage,
                failureReason = progress.failureReason,
                quarantineUntil = progress.quarantineUntil,
                errorMessage = error,
                canMigrate = canMigrateAccess(
                    accessMode = if (switchedToPppoe) AccessMode.PPPOE_DYNAMIC.name else AccessMode.STATIC_IP.name,
                    installationType = InstallationType.FIBER,
                    stage = progress.stage ?: current.stage,
                ),
                accessLabel = if (switchedToPppoe) {
                    AccessMigrationUiState.PPPOE_LABEL
                } else {
                    current.accessLabel
                },
                accessValue = username ?: current.accessValue,
            )
        }
    }

    companion object {
        private const val FLOW_MIGRATE = "acceso.migrar_pppoe"
        private const val STRANDED_REPORT_MESSAGE = "Access migration left the customer without service"
        private const val FLOW_CATEGORY = "access_migration"
        private const val STEP_START = "iniciar_migracion"
        private const val STEP_WAIT = "esperar_migracion"
        const val STRANDED_FALLBACK = "La migración falló y el CPE no responde"
        const val REVERTED_FALLBACK = "La migración falló y se revirtió"
    }
}

internal fun resolveNetworkAccess(
    accessMode: String?,
    ip: String?,
    pppoeUsername: String?,
): Pair<String, String?> {
    val mode = AccessMode.parse(accessMode)
    if (mode?.usesPppoe() == true) {
        val user = pppoeUsername?.trim()?.takeIf { it.isNotEmpty() }
            ?: AccessMigrationUiState.PPPOE_UNASSIGNED
        return AccessMigrationUiState.PPPOE_LABEL to user
    }
    return AccessMigrationUiState.IP_LABEL to ip?.trim()?.takeIf { it.isNotEmpty() }
}

internal fun canMigrateAccess(
    accessMode: String?,
    installationType: InstallationType?,
    stage: AccessMigrationStage?,
): Boolean {
    if (installationType != InstallationType.FIBER) return false
    if (AccessMode.parse(accessMode)?.usesPppoe() == true) return false
    return stage == null ||
        stage == AccessMigrationStage.ELIGIBLE ||
        stage == AccessMigrationStage.FAILED_REVERTED
}

internal fun AccessMigrationStage.toUserMessage(): String = when (this) {
    AccessMigrationStage.ELIGIBLE -> "Elegible para migrar a PPPoE"
    AccessMigrationStage.OLT_READY -> "Service-port VLAN 100 verificado"
    AccessMigrationStage.SECRET_READY -> "Secret PPPoE creado"
    AccessMigrationStage.CPE_APPLIED -> "WAN PPPoE aplicada en el CPE"
    AccessMigrationStage.VERIFIED -> "Sesión PPPoE verificada"
    AccessMigrationStage.QUEUE_CLEARED -> "Cola por IP eliminada"
    AccessMigrationStage.QUARANTINE -> "En cuarentena"
    AccessMigrationStage.DONE -> "Migración completada"
    AccessMigrationStage.FAILED_REVERTED -> "Falló y se revirtió"
    AccessMigrationStage.FAILED_STRANDED -> "Falló y el CPE no responde"
}

/** Groups every migration that left a customer without service into one issue; carries no customer data. */
class AccessMigrationStrandedException : IllegalStateException("Access migration left the customer without service")
