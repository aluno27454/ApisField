package pt.uptomar.dam2026.apisfield.ui.apiario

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
import pt.uptomar.dam2026.apisfield.ColmeiasFalsas
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.colmeia
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/** Testes do [ApiarioViewModel]: as colmeias de um apiário, com um repositório falso. */
@OptIn(ExperimentalCoroutinesApi::class)
class ApiarioViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val lista = listOf(colmeia(5, apiario = 3), colmeia(6, apiario = 3))

    @Before
    fun preparar() = Dispatchers.setMain(dispatcher)

    @After
    fun terminar() = Dispatchers.resetMain()

    @Test
    fun pedeAsColmeiasDoApiarioAoAbrir() = runTest(dispatcher) {
        val colmeias = ColmeiasFalsas(ApiResult.Sucesso(lista))
        val vm = ApiarioViewModel(3, colmeias)
        assertEquals(UiState.Loading, vm.estado.value.conteudo)

        advanceUntilIdle()

        assertEquals(listOf(3), colmeias.apiariosPedidos)
        assertEquals(UiState.Success(lista), vm.estado.value.conteudo)
    }

    @Test
    fun umApiarioSemColmeiasMostraOEstadoVazio() = runTest(dispatcher) {
        val vm = ApiarioViewModel(3, ColmeiasFalsas(ApiResult.Sucesso(emptyList())))
        advanceUntilIdle()

        assertEquals(UiState.Empty, vm.estado.value.conteudo)
    }

    @Test
    fun seOPedidoFalharMostraOErro() = runTest(dispatcher) {
        val vm = ApiarioViewModel(3, ColmeiasFalsas(ApiResult.Falha(ApiError.SemLigacao)))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.estado.value.conteudo)
    }

    @Test
    fun seAAtualizacaoFalharMantemAListaEAvisa() = runTest(dispatcher) {
        val colmeias = ColmeiasFalsas(ApiResult.Sucesso(lista))
        val vm = ApiarioViewModel(3, colmeias)
        advanceUntilIdle()

        colmeias.lista = ApiResult.Falha(ApiError.SemLigacao)
        vm.atualizar()
        advanceUntilIdle()

        assertEquals(UiState.Success(lista), vm.estado.value.conteudo)
        assertEquals(R.string.error_no_connection, vm.estado.value.aviso)
    }
}
