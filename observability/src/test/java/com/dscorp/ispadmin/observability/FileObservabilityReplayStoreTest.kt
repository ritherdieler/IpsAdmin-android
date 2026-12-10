package com.dscorp.ispadmin.observability

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileObservabilityReplayStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `guarda y lee los replays pendientes en orden de llegada`() {
        val store = FileObservabilityReplayStore(folder.root, maxTotalBytes = 1_000)

        store.save(replay("s1", "wf-1", size = 10))
        store.save(replay("s2", null, size = 20))

        val pending = store.list()
        assertThat(pending.map { it.sessionId }).containsExactly("s1", "s2").inOrder()
        assertThat(pending[0].workflowId).isEqualTo("wf-1")
        assertThat(pending[1].workflowId).isNull()
        assertThat(pending[1].payload).hasLength(20)
        assertThat(pending[0].durationMs).isEqualTo(100L)
    }

    @Test
    fun `sobrevive a una nueva instancia del almacen`() {
        FileObservabilityReplayStore(folder.root, maxTotalBytes = 1_000).save(replay("s1", null, 10))

        val reopened = FileObservabilityReplayStore(folder.root, maxTotalBytes = 1_000)

        assertThat(reopened.list().map { it.sessionId }).containsExactly("s1")
    }

    @Test
    fun `al pasar el tope total borra los replays mas viejos`() {
        val store = FileObservabilityReplayStore(folder.root, maxTotalBytes = 50)

        store.save(replay("s1", null, size = 20))
        store.save(replay("s2", null, size = 20))
        store.save(replay("s3", null, size = 20))

        assertThat(store.list().map { it.sessionId }).containsExactly("s2", "s3").inOrder()
    }

    @Test
    fun `no guarda un replay mas grande que el tope`() {
        val store = FileObservabilityReplayStore(folder.root, maxTotalBytes = 50)
        store.save(replay("s1", null, size = 20))

        store.save(replay("big", null, size = 60))

        assertThat(store.list().map { it.sessionId }).containsExactly("s1")
    }

    @Test
    fun `remove borra solo el replay indicado`() {
        val store = FileObservabilityReplayStore(folder.root, maxTotalBytes = 1_000)
        store.save(replay("s1", null, 10))
        store.save(replay("s2", null, 10))

        store.remove(store.list().first().id)

        assertThat(store.list().map { it.sessionId }).containsExactly("s2")
    }

    private fun replay(sessionId: String, workflowId: String?, size: Int) = ObsPendingReplay(
        sessionId = sessionId,
        workflowId = workflowId,
        durationMs = 100L,
        payload = ByteArray(size) { it.toByte() }
    )
}
