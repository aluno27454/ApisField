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

        hives.hive = ApiResult.Failure(ApiError.NoConnection)
        vm.refresh()
        assertTrue(vm.state.value.isRefreshing)
        advanceUntilIdle()

        assertEquals(UiState.Success(hive(7)), vm.state.value.content)
        assertEquals(R.string.error_no_connection, vm.state.value.notice)
        assertFalse(vm.state.value.isRefreshing)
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
}
