package pt.uptomar.dam2026.apisfield.ui.auth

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
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.repository.AuthRepository
import pt.uptomar.dam2026.apisfield.domain.model.Role
import pt.uptomar.dam2026.apisfield.domain.model.User
import pt.uptomar.dam2026.apisfield.ui.common.UiText

/**
 * Testes do [LoginViewModel] com um repositório falso, sem rede.
 *
 * O `viewModelScope` corre no dispatcher Main, que não existe nos testes unitários; por isso
 * substitui-se por um [StandardTestDispatcher], que só avança quando o teste manda
 * (`advanceUntilIdle`). Assim dá para ver o estado a meio do pedido.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    /** Repositório falso: devolve o [result] escolhido pelo teste e conta as chamadas. */
    private class FakeAuth(var result: ApiResult<User>, val unsent: Int = 0) : AuthRepository {
        var calls = 0
        override suspend fun login(email: String, password: String): ApiResult<User> {
            calls++
            return result
        }
        override suspend fun register(name: String, email: String, password: String) = result
        override suspend fun unsentVisitCount() = unsent
        override suspend fun logout() = Unit
    }

    private val dispatcher = StandardTestDispatcher()
    private val andre = User(1, "André", "andre@apisfield.pt", Role.USER)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun showsHowManyVisitsThePreviousAccountLeftUnsent() = runTest(dispatcher) {
        val vm = LoginViewModel(FakeAuth(ApiResult.Success(andre), unsent = 2))
        advanceUntilIdle()

        assertEquals(2, vm.unsentVisits.value)
    }

    @Test
    fun invalidFieldsDoNotSendTheRequest() = runTest(dispatcher) {
        val auth = FakeAuth(ApiResult.Success(andre))
        val vm = LoginViewModel(auth)

        vm.login("nao-e-email", "")
        advanceUntilIdle()

        assertEquals(0, auth.calls)
        assertEquals(setOf(Field.EMAIL, Field.PASSWORD), vm.state.value.errors.keys)
    }

    @Test
    fun isSubmittingDuringTheRequestAndThenDone() = runTest(dispatcher) {
        val vm = LoginViewModel(FakeAuth(ApiResult.Success(andre)))

        vm.login("andre@apisfield.pt", "Abelha2026!")
        assertTrue(vm.state.value.isSubmitting) // o pedido ainda não correu

        advanceUntilIdle()
        assertFalse(vm.state.value.isSubmitting)
        assertTrue(vm.state.value.isDone)
    }

    @Test
    fun repeatedButtonTapsSendOnlyOneRequest() = runTest(dispatcher) {
        val auth = FakeAuth(ApiResult.Success(andre))
        val vm = LoginViewModel(auth)

        vm.login("andre@apisfield.pt", "Abelha2026!")
        vm.login("andre@apisfield.pt", "Abelha2026!")
        advanceUntilIdle()

        assertEquals(1, auth.calls)
    }

    @Test
    fun wrongCredentialsShowTheLoginMessage() = runTest(dispatcher) {
        val vm = LoginViewModel(FakeAuth(ApiResult.Failure(ApiError.Unauthorized)))

        vm.login("andre@apisfield.pt", "errada")
        advanceUntilIdle()

        assertEquals(UiText.Resource(R.string.login_error_credentials), vm.state.value.message)
        assertFalse(vm.state.value.isDone)
    }

    @Test
    fun noNetworkShowsTheNoConnectionMessage() = runTest(dispatcher) {
        val vm = LoginViewModel(FakeAuth(ApiResult.Failure(ApiError.NoConnection)))

        vm.login("andre@apisfield.pt", "Abelha2026!")
        advanceUntilIdle()

        assertEquals(UiText.Resource(R.string.error_no_connection), vm.state.value.message)
    }

    @Test
    fun apiFieldErrorsAppearInTheRightField() = runTest(dispatcher) {
        val error = ApiError.Validation(mapOf("email" to listOf("O email não é válido.")))
        val vm = LoginViewModel(FakeAuth(ApiResult.Failure(error)))

        vm.login("andre@apisfield.pt", "Abelha2026!")
        advanceUntilIdle()

        assertEquals(UiText.Literal("O email não é válido."), vm.state.value.errors[Field.EMAIL])
    }

    @Test
    fun typingInTheFieldClearsTheError() = runTest(dispatcher) {
        val vm = LoginViewModel(FakeAuth(ApiResult.Success(andre)))
        vm.login("", "x")

        vm.clearError(Field.EMAIL)

        assertNull(vm.state.value.errors[Field.EMAIL])
    }
}
