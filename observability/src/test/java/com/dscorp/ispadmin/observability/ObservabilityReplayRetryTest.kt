package com.dscorp.ispadmin.observability

import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class ObservabilityReplayRetryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private lateinit var api: ObservabilityApi
    private lateinit var store: FileObservabilityReplayStore
    private val recorder = mockk<ObservabilityScreenRecorder>()

    @Before
    fun setUp() {
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create(Gson()))
            .build()
            .create(ObservabilityApi::class.java)
        store = FileObservabilityReplayStore(folder.root, maxTotalBytes = 1_000_000)
        every { recorder.snapshot() } returns ObsReplaySnapshot(
            width = 10,
            height = 20,
            durationMs = 100L,
            frames = listOf(ObsReplayFrame(t = 1L, img = "abc"))
        )
        every { recorder.clear() } returns Unit
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `un replay que no se pudo subir se guarda en disco`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))

        val id = sender().captureAndUpload("sess-1", workflowId = "wf-1")

        assertThat(id).isNull()
        val pending = store.list()
        assertThat(pending.map { it.sessionId }).containsExactly("sess-1")
        assertThat(pending.single().workflowId).isEqualTo("wf-1")
        verify { recorder.clear() }
    }

    @Test
    fun `un replay rechazado con 400 no se guarda`() = runTest {
        server.enqueue(MockResponse().setResponseCode(400))

        sender().captureAndUpload("sess-1")

        assertThat(store.list()).isEmpty()
    }

    @Test
    fun `retryPending sube los guardados y los borra al confirmarse`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        val sender = sender()
        sender.captureAndUpload("sess-1", workflowId = "wf-1")
        server.takeRequest()
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":7}"""))

        val done = sender.retryPending()

        assertThat(done).isTrue()
        assertThat(store.list()).isEmpty()
        val request = server.takeRequest()
        assertThat(request.requestUrl?.queryParameter("sessionId")).isEqualTo("sess-1")
        assertThat(request.requestUrl?.queryParameter("workflowId")).isEqualTo("wf-1")
        assertThat(request.getHeader("Content-Encoding")).isEqualTo("gzip")
    }

    @Test
    fun `retryPending se detiene ante un fallo reintentable y conserva el replay`() = runTest {
        store.save(ObsPendingReplay("s1", null, 100L, byteArrayOf(1)))
        store.save(ObsPendingReplay("s2", null, 100L, byteArrayOf(2)))
        server.enqueue(MockResponse().setResponseCode(500))

        val done = sender().retryPending()

        assertThat(done).isFalse()
        assertThat(store.list().map { it.sessionId }).containsExactly("s1", "s2").inOrder()
        assertThat(server.requestCount).isEqualTo(1)
    }

    @Test
    fun `retryPending descarta un replay rechazado con 4xx no reintentable y sigue`() = runTest {
        store.save(ObsPendingReplay("s1", null, 100L, byteArrayOf(1)))
        store.save(ObsPendingReplay("s2", null, 100L, byteArrayOf(2)))
        server.enqueue(MockResponse().setResponseCode(413))
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":8}"""))

        val done = sender().retryPending()

        assertThat(done).isTrue()
        assertThat(store.list()).isEmpty()
    }

    private fun sender() = ObservabilityReplaySender(
        api = api,
        recorder = recorder,
        gson = Gson(),
        apiKey = "key",
        config = ObservabilityReplayConfig(enableReplay = true),
        pendingStore = store
    )
}
