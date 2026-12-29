package pt.uptomar.dam2026.apisfield.ui.dashboard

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
import pt.uptomar.dam2026.apisfield.FakeApiaries
import pt.uptomar.dam2026.apisfield.FakeHives
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.apiary
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.domain.ApiaryState
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus
import pt.uptomar.dam2026.apisfield.hive
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/** Testes do [DashboardViewModel] com repositórios falsos, sem rede. */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val list = listOf(hive(1), hive(2, HiveStatus.DANGER, apiary = 2))
    private val apiaries = listOf(apiary(1, hives = 1), apiary(2, hives = 1, status = HiveStatus.DANGER))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun dashboard(
        hives: FakeHives = FakeHives(ApiResult.Success(list)),
        apiaries: FakeApiaries = FakeApiaries(ApiResult.Success(this.apiaries)),
    ) = DashboardViewModel(hives, apiaries)

    @Test
    fun loadsApiariesAndTheSummaryOfAllHives() = runTest(dispatcher) {
        val vm = dashboard()
        assertEquals(UiState.Loading, vm.state.value.content)

        advanceUntilIdle()

        val data = (vm.state.value.content as UiState.Success).data
        assertEquals(apiaries, data.apiaries)
        assertEquals(2, data.summary.total)
        assertEquals(ApiaryState.Danger(1), data.summary.state)
        assertFalse(vm.state.value.isRefreshing)
    }

    @Test
    fun noApiariesShowsTheEmptyState() = runTest(dispatcher) {
        val vm = dashboard(FakeHives(ApiResult.Success(emptyList())), FakeApiaries(ApiResult.Success(emptyList())))
        advanceUntilIdle()

        assertEquals(UiState.Empty, vm.state.value.content)
    }

    @Test
    fun apiaryWithoutHivesStillAppearsInTheList() = runTest(dispatcher) {
        val empty = apiary(3, hives = 0, status = null)
        val vm = dashboard(FakeHives(ApiResult.Success(emptyList())), FakeApiaries(ApiResult.Success(listOf(empty))))
        advanceUntilIdle()

        val data = (vm.state.value.content as UiState.Success).data
        assertEquals(listOf(empty), data.apiaries)
        assertEquals(0, data.summary.total)
    }

    @Test
    fun showsTheErrorWhenApiariesFail() = runTest(dispatcher) {
        val vm = dashboard(apiaries = FakeApiaries(ApiResult.Failure(ApiError.NoConnection)))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.state.value.content)
        assertNull(vm.state.value.notice)
        assertFalse(vm.state.value.isOffline)
    }

    @Test
    fun showsTheErrorWhenHivesFail() = runTest(dispatcher) {
        val vm = dashboard(hives = FakeHives(ApiResult.Failure(ApiError.Server(500))))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_server), vm.state.value.content)
    }

    @Test
    fun retryingAfterAnErrorShowsLoading() = runTest(dispatcher) {
        val fake = FakeApiaries(ApiResult.Failure(ApiError.NoConnection))
        val vm = dashboard(apiaries = fake)
        advanceUntilIdle()

        fake.list = ApiResult.Success(apiaries)
        vm.refresh()
        assertEquals(UiState.Loading, vm.state.value.content)

        advanceUntilIdle()
        assertTrue(vm.state.value.content is UiState.Success)
    }

    @Test
    fun listStaysVisibleWhileRefreshing() = runTest(dispatcher) {
        val hives = FakeHives(ApiResult.Success(list))
        val vm = dashboard(hives)
        advanceUntilIdle()

        hives.list = ApiResult.Success(list + hive(3))
        vm.refresh()
        assertTrue(vm.state.value.isRefreshing)
        assertTrue(vm.state.value.content is UiState.Success)

        advanceUntilIdle()
        assertFalse(vm.state.value.isRefreshing)
        assertEquals(3, (vm.state.value.content as UiState.Success).data.summary.total)
    }

    @Test
    fun keepsTheListAndShowsNoticeOnceWhenRefreshFails() = runTest(dispatcher) {
        val fake = FakeApiaries(ApiResult.Success(apiaries))
        val vm = dashboard(apiaries = fake)
        advanceUntilIdle()

        fake.list = ApiResult.Failure(ApiError.Server(500))
        vm.refresh()
        advanceUntilIdle()

        assertEquals(apiaries, (vm.state.value.content as UiState.Success).data.apiaries)
        assertEquals(R.string.error_server, vm.state.value.notice)
        assertFalse(vm.state.value.isOffline)
        assertFalse(vm.state.value.isRefreshing)

        vm.noticeShown()
        assertNull(vm.state.value.notice)
    }

    // ---- Sem rede ----

    /** Repositórios que já guardaram uma lista e agora estão sem rede. */
    private fun offline(): Pair<FakeHives, FakeApiaries> {
        val hives = FakeHives(ApiResult.Failure(ApiError.NoConnection))
        val apiaries = FakeApiaries(ApiResult.Failure(ApiError.NoConnection))
        hives.cachedHives.value = list
        apiaries.cachedApiaries.value = this.apiaries
        return hives to apiaries
    }

    @Test
    fun withoutConnectionShowsTheSavedDataWithTheOfflineBanner() = runTest(dispatcher) {
        val (hives, apiaries) = offline()
        val vm = dashboard(hives, apiaries)
        advanceUntilIdle()

        val data = (vm.state.value.content as UiState.Success).data
        assertEquals(this@DashboardViewModelTest.apiaries, data.apiaries)
        assertEquals(2, data.summary.total)
        assertTrue(vm.state.value.isOffline)
        // A faixa já diz o que se passa: não aparece também a Snackbar.
        assertNull(vm.state.value.notice)
    }

    @Test
    fun withoutConnectionAndApiariesSavedButNoHivesStillShowsTheApiaries() = runTest(dispatcher) {
        val (hives, apiaries) = offline()
        hives.cachedHives.value = emptyList()
        val vm = dashboard(hives, apiaries)
        advanceUntilIdle()

        val data = (vm.state.value.content as UiState.Success).data
        assertEquals(this@DashboardViewModelTest.apiaries, data.apiaries)
        assertEquals(0, data.summary.total)
        assertTrue(vm.state.value.isOffline)
    }

    @Test
    fun otherErrorsDoNotFallBackToTheSavedData() = runTest(dispatcher) {
        val (hives, apiaries) = offline()
        apiaries.list = ApiResult.Failure(ApiError.Server(500))
        val vm = dashboard(hives, apiaries)
        advanceUntilIdle()

        // "Sem ligação" seria mentira: a API respondeu, com um erro.
        assertEquals(UiState.Error(R.string.error_server), vm.state.value.content)
        assertFalse(vm.state.value.isOffline)
    }

    @Test
    fun refreshWithoutConnectionKeepsTheListAndShowsTheOfflineBanner() = runTest(dispatcher) {
        val fake = FakeApiaries(ApiResult.Success(apiaries))
        val vm = dashboard(apiaries = fake)
        advanceUntilIdle()

        fake.list = ApiResult.Failure(ApiError.NoConnection)
        vm.refresh()
        advanceUntilIdle()

        assertEquals(apiaries, (vm.state.value.content as UiState.Success).data.apiaries)
        assertTrue(vm.state.value.isOffline)
        assertNull(vm.state.value.notice)
    }

    @Test
    fun offlineBannerStaysWhileRetryingAndLeavesWhenTheConnectionReturns() = runTest(dispatcher) {
        val (hives, apiaries) = offline()
        val vm = dashboard(hives, apiaries)
        advanceUntilIdle()

        hives.list = ApiResult.Success(list)
        apiaries.list = ApiResult.Success(this@DashboardViewModelTest.apiaries)
        vm.refresh()
        assertTrue(vm.state.value.isRefreshing)
        assertTrue(vm.state.value.isOffline)

        advanceUntilIdle()
        assertFalse(vm.state.value.isOffline)
        assertTrue(vm.state.value.content is UiState.Success)
    }

    @Test
    fun repeatedRefreshTapsSendOnlyOneRequestOfEach() = runTest(dispatcher) {
        val hives = FakeHives(ApiResult.Success(list))
        val apiaries = FakeApiaries(ApiResult.Success(this@DashboardViewModelTest.apiaries))
        val vm = dashboard(hives, apiaries)

        vm.refresh() // o primeiro carregamento ainda está a decorrer
        vm.refresh()
        advanceUntilIdle()

        assertEquals(1, hives.calls)
        assertEquals(1, apiaries.calls)
    }

    @Test
    fun returningToTheScreenRequestsAgainOnlyWithTheOfflineBanner() = runTest(dispatcher) {
        val hives = FakeHives(ApiResult.Success(list))
        val vm = dashboard(hives = hives)
        advanceUntilIdle()

        vm.screenHidden()

        vm.screenShown()
        advanceUntilIdle()
        assertEquals(1, hives.calls)

        val (offlineHives, offlineApiaries) = offline()
        val offlineVm = dashboard(offlineHives, offlineApiaries)
        advanceUntilIdle()
        assertTrue(offlineVm.state.value.isOffline)

        offlineHives.list = ApiResult.Success(list)
        offlineApiaries.list = ApiResult.Success(apiaries)
        offlineVm.screenHidden()
        offlineVm.screenShown()
        advanceUntilIdle()

        assertEquals(2, offlineHives.calls)
        assertFalse(offlineVm.state.value.isOffline)
    }

    /** Ao rodar o ecrã, o painel é recriado e mostra-se outra vez sem ter saído dele. */
    @Test
    fun showingTheScreenWithoutHavingLeftItDoesNotRequestAgain() = runTest(dispatcher) {
        val (hives, apiaries) = offline()
        val vm = dashboard(hives, apiaries)
        advanceUntilIdle()

        hives.list = ApiResult.Success(list)
        apiaries.list = ApiResult.Success(this@DashboardViewModelTest.apiaries)
        vm.screenShown()
        advanceUntilIdle()

        assertEquals(1, hives.calls)
        assertTrue(vm.state.value.isOffline)
    }
}
