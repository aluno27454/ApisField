package pt.uptomar.dam2026.apisfield.ui.visits

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pt.uptomar.dam2026.apisfield.FakeHives
import pt.uptomar.dam2026.apisfield.FakeVisits
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.domain.model.SyncState
import pt.uptomar.dam2026.apisfield.hive
import pt.uptomar.dam2026.apisfield.ui.common.UiState
import pt.uptomar.dam2026.apisfield.visit

/** Testes do [VisitsViewModel] e do [VisitDetailViewModel] com repositórios falsos, sem rede. */
@OptIn(ExperimentalCoroutinesApi::class)
class VisitsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val offline = ApiResult.Failure(ApiError.NoConnection)
    private val hives = FakeHives(ApiResult.Success(listOf(hive(1, apiary = 1), hive(2, apiary = 2))))
    private val visits = listOf(visit(10, hive = 1), visit(11, hive = 2))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val VisitsViewModel.content get() = state.value.screen.content
    private fun VisitsViewModel.ids() = (content as UiState.Success).data.map { it.id }

    @Test
    fun loadsVisitsAndFilterOptionsOnOpen() = runTest(dispatcher) {
        val vm = VisitsViewModel(null, FakeVisits(fromApi = ApiResult.Success(visits)), hives)
        assertEquals(UiState.Loading, vm.content)

        advanceUntilIdle()

        assertEquals(listOf(10, 11), vm.ids())
        assertEquals(listOf("Apiário 1", "Apiário 2"), vm.state.value.apiaries.map { it.name })
        assertFalse(vm.state.value.screen.isRefreshing)
    }

    @Test
    fun opensFilteredWhenComingFromAHive() = runTest(dispatcher) {
        val vm = VisitsViewModel(FilterOption(2, "Colmeia 2"), FakeVisits(visits), hives)
        assertEquals("Colmeia 2", vm.state.value.filter.hive?.name)

        advanceUntilIdle()

        assertEquals(listOf(11), vm.ids())
    }

    @Test
    fun choosingAnApiaryFiltersTheListAndTheHiveOptions() = runTest(dispatcher) {
        val vm = VisitsViewModel(FilterOption(2, "Colmeia 2"), FakeVisits(visits), hives)
        advanceUntilIdle()

        vm.selectApiary(FilterOption(1, "Apiário 1"))
        advanceUntilIdle()

        // A colmeia 2 é do outro apiário, por isso deixa de estar escolhida.
        assertNull(vm.state.value.filter.hive)
        assertEquals(listOf(10), vm.ids())
        assertEquals(listOf(1), vm.state.value.hives.map { it.id })
    }

    @Test
    fun withoutConnectionShowsTheSavedVisitsAndANotice() = runTest(dispatcher) {
        val vm = VisitsViewModel(null, FakeVisits(visits, fromApi = offline), hives)
        advanceUntilIdle()

        assertEquals(listOf(10, 11), vm.ids())
        assertEquals(R.string.error_no_connection, vm.state.value.screen.notice)

        vm.noticeShown()
        advanceUntilIdle()
        assertNull(vm.state.value.screen.notice)
    }

    @Test
    fun withoutConnectionAndNothingSavedShowsTheError() = runTest(dispatcher) {
        val vm = VisitsViewModel(null, FakeVisits(fromApi = offline), hives)
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.content)
        assertNull(vm.state.value.screen.notice)
    }

    @Test
    fun filterWithoutVisitsIsEmptyAndNotAnError() = runTest(dispatcher) {
        val vm = VisitsViewModel(FilterOption(3, "Colmeia 3"), FakeVisits(visits, fromApi = offline), hives)
        advanceUntilIdle()

        assertEquals(UiState.Empty, vm.content)
    }

    @Test
    fun repeatedRefreshTapsSendOnlyOneRequest() = runTest(dispatcher) {
        val fake = FakeVisits(visits)
        val vm = VisitsViewModel(null, fake, hives)

        vm.refresh() // o primeiro carregamento ainda está a decorrer
        advanceUntilIdle()

        assertEquals(1, fake.calls)
    }

    @Test
    fun countsPendingAndRejectedVisitsEvenIfTheFilterHidesThem() = runTest(dispatcher) {
        val saved = visits + visit(null, localId = 20, hive = 1) + visit(12, hive = 1).copy(syncState = SyncState.ERRO)
        val vm = VisitsViewModel(FilterOption(2, "Colmeia 2"), FakeVisits(saved), hives)
        advanceUntilIdle()

        assertEquals(listOf(11), vm.ids())
        assertEquals(1, vm.state.value.pendingCount)
        assertEquals(1, vm.state.value.rejectedCount)
    }

    @Test
    fun syncNowSendsThePendingVisitsOnce() = runTest(dispatcher) {
        val fake = FakeVisits(visits + visit(null, localId = 20))
        val vm = VisitsViewModel(null, fake, hives)
        advanceUntilIdle()

        vm.syncNow()
        vm.syncNow() // um segundo toque não envia outra vez
        advanceUntilIdle()

        assertEquals(1, fake.syncs)
        assertEquals(0, vm.state.value.pendingCount)
        assertFalse(vm.state.value.isSyncing)
        assertNull(vm.state.value.screen.notice)
    }

    @Test
    fun syncNowWithoutConnectionShowsANoticeOnce() = runTest(dispatcher) {
        val vm = VisitsViewModel(null, FakeVisits(listOf(visit(null, localId = 20)), syncResult = offline), hives)
        advanceUntilIdle()

        vm.syncNow()
        advanceUntilIdle()
        assertEquals(R.string.error_no_connection, vm.state.value.screen.notice)
        assertEquals(1, vm.state.value.pendingCount)

        vm.noticeShown()
        advanceUntilIdle()
        assertNull(vm.state.value.screen.notice)
    }

    @Test
    fun deletingAVisitClosesTheDetail() = runTest(dispatcher) {
        val fake = FakeVisits(visits)
        val vm = VisitDetailViewModel(10, fake)
        advanceUntilIdle()
        assertEquals(10, vm.state.value.visit?.id)

        vm.delete()
        vm.delete() // um segundo toque não faz outro pedido
        advanceUntilIdle()

        assertEquals(listOf(10), fake.deleted.map { it.id })
        assertTrue(vm.state.value.isGone)
    }

    @Test
    fun staysOpenWithANoticeWhenDeletingFails() = runTest(dispatcher) {
        val vm = VisitDetailViewModel(10, FakeVisits(visits, deleteResult = offline))
        advanceUntilIdle()

        vm.delete()
        advanceUntilIdle()

        assertFalse(vm.state.value.isGone)
        assertFalse(vm.state.value.isDeleting)
        assertEquals(R.string.error_no_connection, vm.state.value.notice)
    }
}
