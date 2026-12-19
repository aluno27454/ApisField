package pt.uptomar.dam2026.apisfield.ui.alertas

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
import pt.uptomar.dam2026.apisfield.AlertasFalsos
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.alerta
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.ui.common.UiState
import java.time.Instant

/** Testes do [AlertasViewModel] com um repositório falso, sem rede. */
@OptIn(ExperimentalCoroutinesApi::class)
class AlertasViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val antigo = alerta(1, quando = Instant.parse("2026-12-13T08:00:00Z"))
    private val recente = alerta(2, quando = Instant.parse("2026-12-14T10:00:00Z"), colmeia = 3)

    @Before
    fun preparar() = Dispatchers.setMain(dispatcher)

    @After
    fun terminar() = Dispatchers.resetMain()

    private fun AlertasViewModel.lista(): List<Alert> = (estado.value.conteudo as UiState.Success).data

    @Test
    fun carregaAoAbrirDoMaisRecenteParaOMaisAntigo() = runTest(dispatcher) {
        val vm = AlertasViewModel(AlertasFalsos(ApiResult.Sucesso(listOf(antigo, recente))))
        assertEquals(UiState.Loading, vm.estado.value.conteudo)

        advanceUntilIdle()

        assertEquals(listOf(recente, antigo), vm.lista())
        assertFalse(vm.estado.value.aAtualizar)
    }

    @Test
    fun semAlertasMostraOEstadoVazio() = runTest(dispatcher) {
        val vm = AlertasViewModel(AlertasFalsos(ApiResult.Sucesso(emptyList())))
        advanceUntilIdle()

        assertEquals(UiState.Empty, vm.estado.value.conteudo)
    }

    @Test
    fun seOPrimeiroCarregamentoFalharMostraOErro() = runTest(dispatcher) {
        val vm = AlertasViewModel(AlertasFalsos(ApiResult.Falha(ApiError.SemLigacao)))
        advanceUntilIdle()

        assertEquals(UiState.Error(R.string.error_no_connection), vm.estado.value.conteudo)
        assertNull(vm.estado.value.aviso)
    }

    @Test
    fun seAAtualizacaoFalharMantemAListaEAvisa() = runTest(dispatcher) {
        val falsos = AlertasFalsos(ApiResult.Sucesso(listOf(recente)))
        val vm = AlertasViewModel(falsos)
        advanceUntilIdle()

        falsos.lista = ApiResult.Falha(ApiError.SemLigacao)
        vm.atualizar()
        advanceUntilIdle()

        assertEquals(listOf(recente), vm.lista())
        assertEquals(R.string.error_no_connection, vm.estado.value.aviso)
    }

    @Test
    fun toquesRepetidosEmAtualizarSoFazemUmPedido() = runTest(dispatcher) {
        val falsos = AlertasFalsos(ApiResult.Sucesso(listOf(recente)))
        val vm = AlertasViewModel(falsos)

        vm.atualizar() // o primeiro carregamento ainda está a decorrer
        advanceUntilIdle()

        assertEquals(1, falsos.chamadas)
    }

    @Test
    fun tocarNumAlertaPorLerMarcaOComoLidoLogoNoEcra() = runTest(dispatcher) {
        val falsos = AlertasFalsos(ApiResult.Sucesso(listOf(recente, antigo)))
        val vm = AlertasViewModel(falsos)
        advanceUntilIdle()

        vm.marcarComoLido(recente)

        // Aparece lido antes de a API responder: o detalhe da colmeia abre logo por cima.
        assertTrue(vm.lista().first().read)
        assertFalse(vm.lista().last().read)
        advanceUntilIdle()
        assertEquals(listOf(2), falsos.marcados)
        assertTrue(vm.lista().first().read)
    }

    @Test
    fun tocarNumAlertaJaLidoNaoFazPedido() = runTest(dispatcher) {
        val lido = recente.copy(read = true)
        val falsos = AlertasFalsos(ApiResult.Sucesso(listOf(lido)))
        val vm = AlertasViewModel(falsos)
        advanceUntilIdle()

        vm.marcarComoLido(lido)
        advanceUntilIdle()

        assertTrue(falsos.marcados.isEmpty())
    }

    @Test
    fun seMarcarComoLidoFalharVoltaAFicarPorLerEAvisa() = runTest(dispatcher) {
        val falsos = AlertasFalsos(ApiResult.Sucesso(listOf(recente)), marcar = ApiResult.Falha(ApiError.SemLigacao))
        val vm = AlertasViewModel(falsos)
        advanceUntilIdle()

        vm.marcarComoLido(recente)
        advanceUntilIdle()

        assertFalse(vm.lista().single().read)
        assertEquals(R.string.error_no_connection, vm.estado.value.aviso)
    }
}
