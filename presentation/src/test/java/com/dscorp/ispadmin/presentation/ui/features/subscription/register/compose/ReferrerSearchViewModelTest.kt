package com.dscorp.ispadmin.presentation.ui.features.subscription.register.compose

import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ReferrerOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReferrerSearchViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val rosa = ReferrerOption(40, "Rosa Quispe", "DNI ···3388 · La Villa · Activa")

    private class FakeGateway(var answer: () -> List<ReferrerOption>) : AcquisitionChannelGateway {
        val queries = mutableListOf<String>()
        override suspend fun channels() = emptyList<com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ChannelOption>()
        override suspend fun searchReferrers(query: String): List<ReferrerOption> {
            queries += query
            return answer()
        }
    }

    @Test
    fun `searches after a pause from 3 letters`() = runTest(dispatcher) {
        val gateway = FakeGateway { listOf(rosa) }
        val viewModel = ReferrerSearchViewModel(gateway, dispatcher)

        viewModel.onQueryChanged("qu")
        advanceUntilIdle()
        assertEquals(ReferrerSearchState.Idle, viewModel.uiState.value.search)
        assertEquals(emptyList<String>(), gateway.queries)

        viewModel.onQueryChanged("qui")
        viewModel.onQueryChanged("quis")
        advanceTimeBy(100)
        assertEquals(emptyList<String>(), gateway.queries)
        advanceUntilIdle()

        assertEquals(listOf("quis"), gateway.queries)
        assertEquals(ReferrerSearchState.Results(listOf(rosa)), viewModel.uiState.value.search)
        assertEquals("quis", viewModel.uiState.value.query)
    }

    @Test
    fun `says when nobody matches`() = runTest(dispatcher) {
        val viewModel = ReferrerSearchViewModel(FakeGateway { emptyList() }, dispatcher)
        viewModel.onQueryChanged("xyz")
        advanceUntilIdle()
        assertEquals(ReferrerSearchState.Empty, viewModel.uiState.value.search)
    }

    @Test
    fun `a failed search can be retried`() = runTest(dispatcher) {
        var fail = true
        val gateway = FakeGateway { if (fail) error("timeout") else listOf(rosa) }
        val viewModel = ReferrerSearchViewModel(gateway, dispatcher)
        viewModel.onQueryChanged("qui")
        advanceUntilIdle()
        assertEquals(ReferrerSearchState.Error, viewModel.uiState.value.search)

        fail = false
        viewModel.retry()
        advanceUntilIdle()
        assertEquals(ReferrerSearchState.Results(listOf(rosa)), viewModel.uiState.value.search)
    }

    @Test
    fun `reset clears the query for a new search`() = runTest(dispatcher) {
        val viewModel = ReferrerSearchViewModel(FakeGateway { listOf(rosa) }, dispatcher)
        viewModel.onQueryChanged("qui")
        advanceUntilIdle()
        viewModel.reset()
        assertEquals(ReferrerSearchUiState(), viewModel.uiState.value)
    }
}
