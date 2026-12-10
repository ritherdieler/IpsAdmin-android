package com.dscorp.ispadmin.observability

data class ObservabilityReplayConfig(
    val enableReplay: Boolean = true,
    val replayFps: Int = 2,
    val replayWindowMs: Long = 10000L,
    val maxReplaysPerSession: Int = 10,
    val replayMinIntervalMs: Long = 10_000L,
    val replayMaxBytes: Long = 15L * 1024 * 1024,
    val replayWidthPx: Int = 400,
    /**
     * Total size of replays kept on disk while they cannot be uploaded. 20 MB holds the
     * replays of a long offline shift (a 10 s replay is usually well under 1 MB) and fits
     * at least one replay of the largest allowed size; the oldest are dropped first.
     */
    val pendingReplaysMaxBytes: Long = 20L * 1024 * 1024
) {
    val captureIntervalMs: Long
        get() = if (replayFps <= 0) 1000L else (1000L / replayFps).coerceAtLeast(1L)
}
