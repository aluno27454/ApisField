package pt.uptomar.dam2026.apisfield.ui.painel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.mensagem
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepository
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.domain.DashboardSummary
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.ui.common.EcraUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Dados do painel já prontos a desenhar.
 *
 * @property resumo contagens de todas as colmeias do utilizador (de todos os apiários).
 * @property apiarios a lista do ecrã; as colmeias de cada um abrem-se noutro ecrã.
 */
data class PainelDados(val resumo: DashboardSummary, val apiarios: List<Apiary>)

/**
 * Carrega os apiários e as colmeias e calcula o resumo. O primeiro carregamento é feito ao criar
 * o ViewModel.
 *
 * As colmeias só servem para o resumo do topo: a lista do ecrã é a dos apiários.
 */
class PainelViewModel(
    private val colmeias: HiveRepository,
    private val apiarios: ApiaryRepository,
) : ViewModel() {

    private val _estado = MutableStateFlow(EcraUiState<PainelDados>())
    val estado: StateFlow<EcraUiState<PainelDados>> = _estado.asStateFlow()

    init {
        atualizar()
    }

    /** Volta a pedir os dados. Se já houver uma lista no ecrã, ela continua visível durante os pedidos. */
    fun atualizar() {
        if (_estado.value.aAtualizar) return

        _estado.update { it.aCarregar() }
        viewModelScope.launch {
            // Os dois pedidos em paralelo: o ecrã espera pelo mais lento, e não pela soma dos dois.
            val pedidoApiarios = async { apiarios.apiarios() }
            val pedidoColmeias = async { colmeias.colmeias() }
            val listaApiarios = pedidoApiarios.await()
            val listaColmeias = pedidoColmeias.await()

            _estado.update {
                when {
                    listaApiarios is ApiResult.Falha -> it.comFalha(listaApiarios.erro.mensagem())
                    listaColmeias is ApiResult.Falha -> it.comFalha(listaColmeias.erro.mensagem())
                    else -> it.comConteudo(
                        conteudoDe(
                            (listaApiarios as ApiResult.Sucesso).dados,
                            (listaColmeias as ApiResult.Sucesso).dados,
                        )
                    )
                }
            }
        }
    }

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun avisoMostrado() = _estado.update { it.copy(aviso = null) }

    /** Sem apiários não há nada para mostrar. Um apiário sem colmeias aparece na mesma. */
    private fun conteudoDe(apiarios: List<Apiary>, colmeias: List<Hive>): UiState<PainelDados> =
        if (apiarios.isEmpty()) UiState.Empty
        else UiState.Success(PainelDados(DashboardSummary.de(colmeias), apiarios))
}
