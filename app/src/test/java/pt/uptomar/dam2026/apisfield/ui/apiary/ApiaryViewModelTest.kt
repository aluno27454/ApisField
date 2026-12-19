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

        hives.list = ApiResult.Failure(ApiError.NoConnection)
        vm.refresh()
        advanceUntilIdle()

        assertEquals(UiState.Success(list), vm.state.value.content)
        assertEquals(R.string.error_no_connection, vm.state.value.notice)
    }
}
