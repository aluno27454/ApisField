package pt.uptomar.dam2026.apisfield.ui.hive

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
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.hive
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.domain.model.HiveHistory
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus
import pt.uptomar.dam2026.apisfield.domain.model.SensorReading
import pt.uptomar.dam2026.apisfield.ui.common.UiState
import java.time.LocalDate

/** Testes do [HiveDetailViewModel] com um repositório falso, sem rede. */
@OptIn(ExperimentalCoroutinesApi::class)
class HiveDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadsTheRequestedHive() = runTest(dispatcher) {
        val hives = FakeHives(hive = ApiResult.Success(hive(7)))
        val vm = HiveDetailViewModel(7, hives)
        assertEquals(UiState.Loading, vm.state.value.content)

        advanceUntilIdle()

        assertEquals(UiState.Success(hive(7)), vm.state.value.content)
        assertEquals(listOf(7), hives.requestedIds)
    }

    @Test
    fun deletedHiveShowsTheError() = runTest(dispatcher) {
        val vm = HiveDetailViewModel(7, FakeHives(hive = ApiResult.Failure(ApiError.NotFound)))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_not_found), vm.state.value.content)
    }

    @Test
    fun keepsTheReadingsAndShowsNoticeWhenRefreshFails() = runTest(dispatcher) {
        val hives = FakeHives(hive = ApiResult.Success(hive(7)))
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()

        hives.hive = ApiResult.Failure(ApiError.Server(500))
        vm.refresh()
        assertTrue(vm.state.value.isRefreshing)
        advanceUntilIdle()

        assertEquals(UiState.Success(hive(7)), vm.state.value.content)
        assertEquals(R.string.error_server, vm.state.value.notice)
        assertFalse(vm.state.value.isRefreshing)
    }

    // ---- Sem rede ----

    @Test
    fun withoutConnectionShowsTheSavedHiveWithTheOfflineBanner() = runTest(dispatcher) {
        val hives = FakeHives(hive = ApiResult.Failure(ApiError.NoConnection))
        hives.cachedHives.value = listOf(hive(6), hive(7, HiveStatus.WARNING))
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()

        assertEquals(UiState.Success(hive(7, HiveStatus.WARNING)), vm.state.value.content)
        assertTrue(vm.state.value.isOffline)
        assertNull(vm.state.value.notice)
    }

    @Test
    fun withoutConnectionAndHiveNotSavedShowsTheError() = runTest(dispatcher) {
        val hives = FakeHives(hive = ApiResult.Failure(ApiError.NoConnection))
        hives.cachedHives.value = listOf(hive(6))
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.state.value.content)
        assertFalse(vm.state.value.isOffline)
    }

    @Test
    fun refreshWithoutConnectionKeepsTheReadingsAndShowsTheOfflineBanner() = runTest(dispatcher) {
        val hives = FakeHives(hive = ApiResult.Success(hive(7)))
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()

        hives.hive = ApiResult.Failure(ApiError.NoConnection)
        vm.refresh()
        advanceUntilIdle()

        assertEquals(UiState.Success(hive(7)), vm.state.value.content)
        assertTrue(vm.state.value.isOffline)
        assertNull(vm.state.value.notice)
    }

    @Test
    fun refreshBringsNewReadings() = runTest(dispatcher) {
        val hives = FakeHives(hive = ApiResult.Success(hive(7)))
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()

        hives.hive = ApiResult.Success(hive(7, HiveStatus.DANGER))
        vm.refresh()
        advanceUntilIdle()

        assertEquals(HiveStatus.DANGER, (vm.state.value.content as UiState.Success).data.status)
    }

    // ---- Histórico ----

    private fun series(vararg values: Double?) =
        values.mapIndexed { i, v -> SensorReading("D$i", LocalDate.of(2026, 11, 19).plusDays(i.toLong()), v) }

    private val history = HiveHistory(series(34.0, null, 35.0), series(40.0, 41.0, 41.5), emptyList())

    @Test
    fun loadsTheHistory() = runTest(dispatcher) {
        val vm = HiveDetailViewModel(
            7, FakeHives(hive = ApiResult.Success(hive(7)), history = ApiResult.Success(history)),
        )
        assertEquals(UiState.Loading, vm.history.value)

        advanceUntilIdle()

        assertEquals(UiState.Success(history), vm.history.value)
    }

    @Test
    fun retryingTheHistoryRequestsOnlyTheHistory() = runTest(dispatcher) {
        val hives = FakeHives(hive = ApiResult.Success(hive(7)), history = ApiResult.Failure(ApiError.NoConnection))
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()
        assertEquals(UiState.Error(R.string.error_no_connection), vm.history.value)

        hives.history = ApiResult.Success(history)
        vm.retryHistory()
        assertEquals(UiState.Loading, vm.history.value)
        advanceUntilIdle()

        assertEquals(UiState.Success(history), vm.history.value)
        // As leituras já estão no ecrã: não se volta a pedir a colmeia.
        assertEquals(listOf(7), hives.requestedIds)
    }

    @Test
    fun historyWithoutValuesIsEmpty() = runTest(dispatcher) {
        val empty = HiveHistory(series(null, null), series(null, null), emptyList())
        val vm = HiveDetailViewModel(
            7, FakeHives(hive = ApiResult.Success(hive(7)), history = ApiResult.Success(empty)),
        )
        advanceUntilIdle()

        assertEquals(UiState.Empty, vm.history.value)
    }

    @Test
    fun readingsStillShowWhenOnlyTheHistoryFails() = runTest(dispatcher) {
        val vm = HiveDetailViewModel(
            7, FakeHives(hive = ApiResult.Success(hive(7)), history = ApiResult.Failure(ApiError.Server(500))),
        )
        advanceUntilIdle()

        assertEquals(UiState.Success(hive(7)), vm.state.value.content)
        assertEquals(UiState.Error(R.string.error_server), vm.history.value)
    }

    @Test
    fun keepsThePreviousChartWhenHistoryRefreshFails() = runTest(dispatcher) {
        val hives = FakeHives(hive = ApiResult.Success(hive(7)), history = ApiResult.Success(history))
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()

        hives.history = ApiResult.Failure(ApiError.NoConnection)
        vm.refresh()
        advanceUntilIdle()

        assertEquals(UiState.Success(history), vm.history.value)
    }

    // ---- Faixa "Sem ligação" ----

    /** Colmeia guardada no telemóvel, aberta sem rede: as leituras guardadas e o histórico com erro. */
    private fun offline(): FakeHives {
        val hives = FakeHives(hive = ApiResult.Failure(ApiError.NoConnection), history = ApiResult.Failure(ApiError.NoConnection))
        hives.cachedHives.value = listOf(hive(7))
        return hives
    }

    @Test
    fun retryingTheHistoryWithTheOfflineBannerAlsoUpdatesTheReadings() = runTest(dispatcher) {
        val hives = offline()
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()
        assertTrue(vm.state.value.isOffline)

        hives.hive = ApiResult.Success(hive(7, HiveStatus.DANGER))
        hives.history = ApiResult.Success(history)
        vm.retryHistory()
        advanceUntilIdle()

        // As leituras no ecrã eram as guardadas: com a ligação de volta, vêm também as novas.
        assertEquals(HiveStatus.DANGER, (vm.state.value.content as UiState.Success).data.status)
        assertEquals(UiState.Success(history), vm.history.value)
        assertFalse(vm.state.value.isOffline)
    }

    @Test
    fun returningToTheScreenRequestsAgainOnlyWithTheOfflineBanner() = runTest(dispatcher) {
        val hives = FakeHives(hive = ApiResult.Success(hive(7)), history = ApiResult.Success(history))
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()

        vm.screenHidden()

        vm.screenShown()
        advanceUntilIdle()
        assertEquals(listOf(7), hives.requestedIds)

        hives.hive = ApiResult.Failure(ApiError.NoConnection)
        vm.refresh()
        advanceUntilIdle()
        hives.hive = ApiResult.Success(hive(7))
        vm.screenHidden()
        vm.screenShown()
        advanceUntilIdle()

        assertEquals(listOf(7, 7, 7), hives.requestedIds)
        assertFalse(vm.state.value.isOffline)
    }

    /** Ao rodar o ecrã, a Activity é recriada e mostra-se outra vez sem ter saído dele. */
    @Test
    fun showingTheScreenWithoutHavingLeftItDoesNotRequestAgain() = runTest(dispatcher) {
        val hives = offline()
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()

        hives.hive = ApiResult.Success(hive(7))
        vm.screenShown()
        advanceUntilIdle()

        assertEquals(listOf(7), hives.requestedIds)
        assertTrue(vm.state.value.isOffline)
    }

    /** Sair para outro ecrã, rodar lá o telemóvel e voltar: este ecrã é recriado, mas o ViewModel lembra-se. */
    @Test
    fun leavingSurvivesTheScreenBeingRecreated() = runTest(dispatcher) {
        val hives = offline()
        val vm = HiveDetailViewModel(7, hives)
        advanceUntilIdle()

        vm.screenHidden()
        hives.hive = ApiResult.Success(hive(7))
        vm.screenShown() // a Activity nova
        advanceUntilIdle()

        assertFalse(vm.state.value.isOffline)
    }
}
