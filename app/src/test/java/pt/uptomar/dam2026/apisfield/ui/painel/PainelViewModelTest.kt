package pt.uptomar.dam2026.apisfield.ui.painel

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
import pt.uptomar.dam2026.apisfield.ApiariosFalsos
import pt.uptomar.dam2026.apisfield.ColmeiasFalsas
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.apiario
import pt.uptomar.dam2026.apisfield.colmeia
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.domain.EstadoApiario
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/** Testes do [PainelViewModel] com repositórios falsos, sem rede. */
@OptIn(ExperimentalCoroutinesApi::class)
class PainelViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val lista = listOf(colmeia(1), colmeia(2, HiveStatus.DANGER, apiario = 2))
    private val apiarios = listOf(apiario(1, colmeias = 1), apiario(2, colmeias = 1, estado = HiveStatus.DANGER))

    @Before
    fun preparar() = Dispatchers.setMain(dispatcher)

    @After
    fun terminar() = Dispatchers.resetMain()

    private fun painel(
        colmeias: ColmeiasFalsas = ColmeiasFalsas(ApiResult.Sucesso(lista)),
        apiarios: ApiariosFalsos = ApiariosFalsos(ApiResult.Sucesso(this.apiarios)),
    ) = PainelViewModel(colmeias, apiarios)

    @Test
    fun carregaOsApiariosEOResumoDeTodasAsColmeias() = runTest(dispatcher) {
        val vm = painel()
        assertEquals(UiState.Loading, vm.estado.value.conteudo)

        advanceUntilIdle()

        val dados = (vm.estado.value.conteudo as UiState.Success).data
        assertEquals(apiarios, dados.apiarios)
        assertEquals(2, dados.resumo.total)
        assertEquals(EstadoApiario.Perigo(1), dados.resumo.estado)
        assertFalse(vm.estado.value.aAtualizar)
    }

    @Test
    fun semApiariosMostraOEstadoVazio() = runTest(dispatcher) {
        val vm = painel(ColmeiasFalsas(ApiResult.Sucesso(emptyList())), ApiariosFalsos(ApiResult.Sucesso(emptyList())))
        advanceUntilIdle()

        assertEquals(UiState.Empty, vm.estado.value.conteudo)
    }

    @Test
    fun umApiarioSemColmeiasAindaApareceNaLista() = runTest(dispatcher) {
        val vazio = apiario(3, colmeias = 0, estado = null)
        val vm = painel(ColmeiasFalsas(ApiResult.Sucesso(emptyList())), ApiariosFalsos(ApiResult.Sucesso(listOf(vazio))))
        advanceUntilIdle()

        val dados = (vm.estado.value.conteudo as UiState.Success).data
        assertEquals(listOf(vazio), dados.apiarios)
        assertEquals(0, dados.resumo.total)
    }

    @Test
    fun seOsApiariosFalharemMostraOErro() = runTest(dispatcher) {
        val vm = painel(apiarios = ApiariosFalsos(ApiResult.Falha(ApiError.SemLigacao)))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.estado.value.conteudo)
        assertNull(vm.estado.value.aviso)
    }

    @Test
    fun seAsColmeiasFalharemMostraOErro() = runTest(dispatcher) {
        val vm = painel(colmeias = ColmeiasFalsas(ApiResult.Falha(ApiError.SemLigacao)))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.estado.value.conteudo)
    }

    @Test
    fun tentarOutraVezDepoisDeUmErroMostraOCarregamento() = runTest(dispatcher) {
        val falsos = ApiariosFalsos(ApiResult.Falha(ApiError.SemLigacao))
        val vm = painel(apiarios = falsos)
        advanceUntilIdle()

        falsos.lista = ApiResult.Sucesso(apiarios)
        vm.atualizar()
        assertEquals(UiState.Loading, vm.estado.value.conteudo)

        advanceUntilIdle()
        assertTrue(vm.estado.value.conteudo is UiState.Success)
    }

    @Test
    fun aoAtualizarAListaContinuaVisivel() = runTest(dispatcher) {
        val colmeias = ColmeiasFalsas(ApiResult.Sucesso(lista))
        val vm = painel(colmeias)
        advanceUntilIdle()

        colmeias.lista = ApiResult.Sucesso(lista + colmeia(3))
        vm.atualizar()
        assertTrue(vm.estado.value.aAtualizar)
        assertTrue(vm.estado.value.conteudo is UiState.Success)

        advanceUntilIdle()
        assertFalse(vm.estado.value.aAtualizar)
        assertEquals(3, (vm.estado.value.conteudo as UiState.Success).data.resumo.total)
    }

    @Test
    fun seAAtualizacaoFalharMantemAListaEAvisaUmaVez() = runTest(dispatcher) {
        val falsos = ApiariosFalsos(ApiResult.Sucesso(apiarios))
        val vm = painel(apiarios = falsos)
        advanceUntilIdle()

        falsos.lista = ApiResult.Falha(ApiError.SemLigacao)
        vm.atualizar()
        advanceUntilIdle()

        assertEquals(apiarios, (vm.estado.value.conteudo as UiState.Success).data.apiarios)
        assertEquals(R.string.error_no_connection, vm.estado.value.aviso)
        assertFalse(vm.estado.value.aAtualizar)

        vm.avisoMostrado()
        assertNull(vm.estado.value.aviso)
    }

    @Test
    fun toquesRepetidosEmAtualizarSoFazemUmPedidoDeCada() = runTest(dispatcher) {
        val colmeias = ColmeiasFalsas(ApiResult.Sucesso(lista))
        val apiarios = ApiariosFalsos(ApiResult.Sucesso(this@PainelViewModelTest.apiarios))
        val vm = painel(colmeias, apiarios)

        vm.atualizar() // o primeiro carregamento ainda está a decorrer
        vm.atualizar()
        advanceUntilIdle()

        assertEquals(1, colmeias.chamadas)
        assertEquals(1, apiarios.chamadas)
    }
}
