package com.dscorp.ispadmin.observability

import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class ObservabilityEventSenderTest {

    private val server = MockWebServer()
    private val gson = Gson()
    private lateinit var api: ObservabilityApi
    private val queue = InMemoryEventStore()
    private val discards = RecordingDiscardCounter()

    @Before
    fun setUp() {
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(ObservabilityApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `un 400 descarta el lote y no detiene los envios siguientes`() = runTest {
        enqueueEvents("a", "b", "c")
        server.enqueue(MockResponse().setResponseCode(400))
        server.enqueue(accepted())
        server.enqueue(accepted())

        val outcome = flush(batchSize = 1)

        assertThat(outcome).isEqualTo(ObsFlushOutcome.Delivered)
        assertThat(queue.readAll()).isEmpty()
        assertThat(server.requestCount).isEqualTo(3)
        assertThat(discards.counts).containsExactly(ObsDiscardReason.SERVER_REJECTED, 1)
    }

    @Test
    fun `413 y 422 tambien se descartan`() = runTest {
        enqueueEvents("a", "b", "c")
        server.enqueue(MockResponse().setResponseCode(413))
        server.enqueue(MockResponse().setResponseCode(422))
        server.enqueue(accepted())

        val outcome = flush(batchSize = 1)

        assertThat(outcome).isEqualTo(ObsFlushOutcome.Delivered)
        assertThat(queue.readAll()).isEmpty()
        assertThat(discards.counts).containsExactly(ObsDiscardReason.SERVER_REJECTED, 2)
    }

    @Test
    fun `un 503 deja el lote en la cola para reintentar`() = runTest {
        enqueueEvents("a", "b")
        server.enqueue(MockResponse().setResponseCode(503))

        val outcome = flush(batchSize = 1)

        assertThat(outcome).isEqualTo(ObsFlushOutcome.Retry(retryAfterMs = null))
        assertThat(queue.readAll()).hasSize(2)
        assertThat(discards.counts).isEmpty()
    }

    @Test
    fun `un 401 no descarta eventos porque afecta a todos los lotes`() = runTest {
        enqueueEvents("a")
        server.enqueue(MockResponse().setResponseCode(401))

        val outcome = flush()

        assertThat(outcome).isInstanceOf(ObsFlushOutcome.Retry::class.java)
        assertThat(queue.readAll()).hasSize(1)
        assertThat(discards.counts).isEmpty()
    }

    @Test
    fun `un 408 se reintenta`() = runTest {
        enqueueEvents("a")
        server.enqueue(MockResponse().setResponseCode(408))

        assertThat(flush()).isInstanceOf(ObsFlushOutcome.Retry::class.java)
        assertThat(queue.readAll()).hasSize(1)
    }

    @Test
    fun `un 429 respeta Retry-After en segundos`() = runTest {
        enqueueEvents("a")
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "120"))

        assertThat(flush()).isEqualTo(ObsFlushOutcome.Retry(retryAfterMs = 120_000L))
        assertThat(queue.readAll()).hasSize(1)
    }

    @Test
    fun `un 429 sin Retry-After espera 60 s`() = runTest {
        enqueueEvents("a")
        server.enqueue(MockResponse().setResponseCode(429))

        assertThat(flush()).isEqualTo(ObsFlushOutcome.Retry(retryAfterMs = 60_000L))
    }

    @Test
    fun `flush booleano sigue devolviendo false ante un fallo reintentable`() = runTest {
        enqueueEvents("a")
        server.enqueue(MockResponse().setResponseCode(500))

        val delivered = ObservabilityEventSender.flush(api, queue, gson, apiKey = "key")

        assertThat(delivered).isFalse()
        assertThat(queue.readAll()).hasSize(1)
    }

    private suspend fun flush(batchSize: Int = 100): ObsFlushOutcome =
        ObservabilityEventSender.flushWithOutcome(
            api = api,
            queue = queue,
            gson = gson,
            apiKey = "key",
            batchSize = batchSize,
            discards = discards
        )

    private fun enqueueEvents(vararg messages: String) {
        messages.forEach { queue.append("""{"eventType":"log","message":"$it"}""") }
    }

    private fun accepted() = MockResponse()
        .setResponseCode(202)
        .setBody("""{"accepted":1,"rejected":0}""")
}

class RecordingDiscardCounter : ObservabilityDiscardCounter {
    val counts = linkedMapOf<String, Int>()

    override fun add(reason: String, count: Int) {
        counts[reason] = (counts[reason] ?: 0) + count
    }
}
