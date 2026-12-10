package com.dscorp.ispadmin.observability

import com.google.gson.Gson
import java.io.File
import java.util.UUID

/** A gzip replay payload that could not be uploaded yet. */
class ObsPendingReplay(
    val sessionId: String,
    val workflowId: String?,
    val durationMs: Long,
    val payload: ByteArray,
    val id: String = ""
)

interface ObservabilityReplayStore {
    fun save(replay: ObsPendingReplay)
    fun list(): List<ObsPendingReplay>
    fun remove(id: String)
}

/**
 * Keeps pending replays as files: `<id>.gz` holds the payload and `<id>.json` its metadata.
 * Ids start with a zero-padded sequence so file order is arrival order. When the payloads
 * exceed [maxTotalBytes], the oldest replays are deleted first.
 */
class FileObservabilityReplayStore(
    private val directory: File,
    private val maxTotalBytes: Long
) : ObservabilityReplayStore {

    private val gson = Gson()

    private data class Meta(val sessionId: String, val workflowId: String?, val durationMs: Long)

    @Synchronized
    override fun save(replay: ObsPendingReplay) {
        if (replay.payload.size > maxTotalBytes) return
        directory.mkdirs()
        val id = nextId()
        File(directory, "$id$PAYLOAD_SUFFIX").writeBytes(replay.payload)
        File(directory, "$id$META_SUFFIX").writeText(
            gson.toJson(Meta(replay.sessionId, replay.workflowId, replay.durationMs))
        )
        trimToLimit()
    }

    @Synchronized
    override fun list(): List<ObsPendingReplay> = ids().mapNotNull { read(it) }

    @Synchronized
    override fun remove(id: String) {
        File(directory, "$id$PAYLOAD_SUFFIX").delete()
        File(directory, "$id$META_SUFFIX").delete()
    }

    private fun read(id: String): ObsPendingReplay? = runCatching {
        val meta = gson.fromJson(File(directory, "$id$META_SUFFIX").readText(), Meta::class.java)
        ObsPendingReplay(
            sessionId = meta.sessionId,
            workflowId = meta.workflowId,
            durationMs = meta.durationMs,
            payload = File(directory, "$id$PAYLOAD_SUFFIX").readBytes(),
            id = id
        )
    }.getOrElse {
        remove(id)
        null
    }

    private fun ids(): List<String> = directory.listFiles()
        .orEmpty()
        .filter { it.name.endsWith(PAYLOAD_SUFFIX) }
        .map { it.name.removeSuffix(PAYLOAD_SUFFIX) }
        .sorted()

    private fun nextId(): String {
        val last = ids().lastOrNull()?.substringBefore('-')?.toLongOrNull() ?: 0L
        return "%019d-%s".format(last + 1, UUID.randomUUID().toString().take(8))
    }

    private fun trimToLimit() {
        val ids = ids().toMutableList()
        var total = ids.sumOf { File(directory, "$it$PAYLOAD_SUFFIX").length() }
        while (total > maxTotalBytes && ids.isNotEmpty()) {
            val oldest = ids.removeAt(0)
            total -= File(directory, "$oldest$PAYLOAD_SUFFIX").length()
            remove(oldest)
        }
    }

    private companion object {
        const val PAYLOAD_SUFFIX = ".gz"
        const val META_SUFFIX = ".json"
    }
}
