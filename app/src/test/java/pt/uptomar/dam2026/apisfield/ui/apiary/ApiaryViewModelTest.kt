package pt.uptomar.dam2026.apisfield.ui.apiary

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
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.hive
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/** Testes do [ApiaryViewModel]: as colmeias de um apiário, com um repositório falso. */
@OptIn(ExperimentalCoroutinesApi::class)
class ApiaryViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val list = listOf(hive(5, apiary = 3), hive(6, apiary = 3))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun requestsTheHivesOfTheApiaryOnOpen() = runTest(dispatcher) {
        val hives = FakeHives(ApiResult.Success(list))
        val vm = ApiaryViewModel(3, hives)
        assertEquals(UiState.Loading, vm.state.value.content)

        advanceUntilIdle()

        assertEquals(listOf(3), hives.requestedApiaries)
        assertEquals(UiState.Success(list), vm.state.value.content)
    }

    @Test
    fun apiaryWithoutHivesShowsTheEmptyState() = runTest(dispatcher) {
        val vm = ApiaryViewModel(3, FakeHives(ApiResult.Success(emptyList())))
        advanceUntilIdle()

        assertEquals(UiState.Empty, vm.state.value.content)
    }

    @Test
    fun showsTheErrorWhenTheRequestFails() = runTest(dispatcher) {
        val vm = ApiaryViewModel(3, FakeHives(ApiResult.Failure(ApiError.NoConnection)))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.state.value.content)
    }

    @Test
    fun keepsTheListAndShowsNoticeWhenRefreshFails() = runTest(dispatcher) {
        val hives = FakeHives(ApiResult.Success(list))
        val vm = ApiaryViewModel(3, hives)
        advanceUntilIdle()

        hives.list = ApiResult.Failure(ApiError.Server(500))
        vm.refresh()
        advanceUntilIdle()

        assertEquals(UiState.Success(list), vm.state.value.content)
        assertEquals(R.string.error_server, vm.state.value.notice)
    }

    // ---- Sem rede ----

    /** Sem rede, com as colmeias de dois apiários guardadas no telemóvel. */
    private fun offline() = FakeHives(ApiResult.Failure(ApiError.NoConnection)).apply {
        cachedHives.value = this@ApiaryViewModelTest.list + hive(9, apiary = 4)
    }

    @Test
    fun withoutConnectionShowsTheSavedHivesOfThisApiary() = runTest(dispatcher) {
        val vm = ApiaryViewModel(3, offline())
        advanceUntilIdle()

        assertEquals(UiState.Success(list), vm.state.value.content)
        assertTrue(vm.state.value.isOffline)
        assertNull(vm.state.value.notice)
    }

    @Test
    fun withoutConnectionAnApiaryWithNoSavedHivesIsEmpty() = runTest(dispatcher) {
        // A lista guardada está completa: se não tem colmeias deste apiário, é porque ele não as tem.
        val vm = ApiaryViewModel(5, offline())
        advanceUntilIdle()

        assertEquals(UiState.Empty, vm.state.value.content)
        assertTrue(vm.state.value.isOffline)
    }

    @Test
    fun withoutConnectionAndNothingSavedShowsTheError() = runTest(dispatcher) {
        val vm = ApiaryViewModel(3, FakeHives(ApiResult.Failure(ApiError.NoConnection)))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.state.value.content)
        assertFalse(vm.state.value.isOffline)
    }

    @Test
    fun refreshWithoutConnectionKeepsTheListAndShowsTheOfflineBanner() = runTest(dispatcher) {
        val hives = FakeHives(ApiResult.Success(list))
        val vm = ApiaryViewModel(3, hives)
        advanceUntilIdle()

        hives.list = ApiResult.Failure(ApiError.NoConnection)
        vm.refresh()
        advanceUntilIdle()

        assertEquals(UiState.Success(list), vm.state.value.content)
        assertTrue(vm.state.value.isOffline)
        assertNull(vm.state.value.notice)
    }

    @Test
    fun returningToTheScreenRequestsAgainOnlyWithTheOfflineBanner() = runTest(dispatcher) {
        val hives = FakeHives(ApiResult.Success(list))
        val vm = ApiaryViewModel(3, hives)
        advanceUntilIdle()

        vm.screenHidden()

        vm.screenShown()
        advanceUntilIdle()
        assertEquals(listOf(3), hives.requestedApiaries)

        hives.list = ApiResult.Failure(ApiError.NoConnection)
        hives.cachedHives.value = list
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.state.value.isOffline)

        hives.list = ApiResult.Success(list)
        vm.screenHidden()
        vm.screenShown()
        advanceUntilIdle()

        assertEquals(listOf(3, 3, 3), hives.requestedApiaries)
        assertFalse(vm.state.value.isOffline)
    }

    /** Ao rodar o ecrã, a Activity é recriada e mostra-se outra vez sem ter saído dele. */
    @Test
    fun showingTheScreenWithoutHavingLeftItDoesNotRequestAgain() = runTest(dispatcher) {
        val hives = offline()
        val vm = ApiaryViewModel(3, hives)
        advanceUntilIdle()

        hives.list = ApiResult.Success(list)
        vm.screenShown()
        advanceUntilIdle()

        assertEquals(listOf(3), hives.requestedApiaries)
        assertTrue(vm.state.value.isOffline)
    }
}
