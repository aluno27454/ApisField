package pt.uptomar.dam2026.apisfield.ui.alerts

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
import pt.uptomar.dam2026.apisfield.FakeAlerts
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.alert
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.ui.common.UiState
import java.time.Instant

/** Testes do [AlertsViewModel] com um repositório falso, sem rede. */
@OptIn(ExperimentalCoroutinesApi::class)
class AlertsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val older = alert(1, timestamp = Instant.parse("2026-12-13T08:00:00Z"))
    private val newer = alert(2, timestamp = Instant.parse("2026-12-14T10:00:00Z"), hive = 3)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun AlertsViewModel.list(): List<Alert> = (state.value.content as UiState.Success).data

    @Test
    fun loadsOnOpenFromNewestToOldest() = runTest(dispatcher) {
        val vm = AlertsViewModel(FakeAlerts(ApiResult.Success(listOf(older, newer))))
        assertEquals(UiState.Loading, vm.state.value.content)

        advanceUntilIdle()

        assertEquals(listOf(newer, older), vm.list())
        assertFalse(vm.state.value.isRefreshing)
    }

    @Test
    fun noAlertsShowsTheEmptyState() = runTest(dispatcher) {
        val vm = AlertsViewModel(FakeAlerts(ApiResult.Success(emptyList())))
        advanceUntilIdle()

        assertEquals(UiState.Empty, vm.state.value.content)
    }

    @Test
    fun showsTheErrorWhenTheFirstLoadFails() = runTest(dispatcher) {
        val vm = AlertsViewModel(FakeAlerts(ApiResult.Failure(ApiError.NoConnection)))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.state.value.content)
        assertNull(vm.state.value.notice)
    }

    @Test
    fun keepsTheListAndShowsNoticeWhenRefreshFails() = runTest(dispatcher) {
        val fake = FakeAlerts(ApiResult.Success(listOf(newer)))
        val vm = AlertsViewModel(fake)
        advanceUntilIdle()

        fake.list = ApiResult.Failure(ApiError.NoConnection)
        vm.refresh()
        advanceUntilIdle()

        assertEquals(listOf(newer), vm.list())
        assertEquals(R.string.error_no_connection, vm.state.value.notice)
    }

    @Test
    fun repeatedRefreshTapsSendOnlyOneRequest() = runTest(dispatcher) {
        val fake = FakeAlerts(ApiResult.Success(listOf(newer)))
        val vm = AlertsViewModel(fake)

        vm.refresh() // o primeiro carregamento ainda está a decorrer
        advanceUntilIdle()

        assertEquals(1, fake.calls)
    }

    @Test
    fun tappingAnUnreadAlertMarksItAsReadOnScreenImmediately() = runTest(dispatcher) {
        val fake = FakeAlerts(ApiResult.Success(listOf(newer, older)))
        val vm = AlertsViewModel(fake)
        advanceUntilIdle()

        vm.markAsRead(newer)

        // Aparece lido antes de a API responder: o detalhe da colmeia abre logo por cima.
        assertTrue(vm.list().first().read)
        assertFalse(vm.list().last().read)
        advanceUntilIdle()
        assertEquals(listOf(2), fake.markedIds)
        assertTrue(vm.list().first().read)
    }

    @Test
    fun tappingAReadAlertSendsNoRequest() = runTest(dispatcher) {
        val read = newer.copy(read = true)
        val fake = FakeAlerts(ApiResult.Success(listOf(read)))
        val vm = AlertsViewModel(fake)
        advanceUntilIdle()

        vm.markAsRead(read)
        advanceUntilIdle()

        assertTrue(fake.markedIds.isEmpty())
    }

    @Test
    fun goesBackToUnreadAndShowsNoticeWhenMarkAsReadFails() = runTest(dispatcher) {
        val fake = FakeAlerts(ApiResult.Success(listOf(newer)), markResult = ApiResult.Failure(ApiError.NoConnection))
        val vm = AlertsViewModel(fake)
        advanceUntilIdle()

        vm.markAsRead(newer)
        advanceUntilIdle()

        assertFalse(vm.list().single().read)
        assertEquals(R.string.error_no_connection, vm.state.value.notice)
    }
}
