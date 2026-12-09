package pt.uptomar.dam2026.apisfield.ui.apiario

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.mensagem
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.ui.common.EcraUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Carrega as colmeias do apiário [apiaryId]. O primeiro carregamento é feito ao criar o ViewModel.
 */
class ApiarioViewModel(private val apiaryId: Int, private val colmeias: HiveRepository) : ViewModel() {

    private val _estado = MutableStateFlow(EcraUiState<List<Hive>>())
    val estado: StateFlow<EcraUiState<List<Hive>>> = _estado.asStateFlow()

    init {
        atualizar()
    }

    /** Volta a pedir as colmeias. Se já houver uma lista no ecrã, ela continua visível durante o pedido. */
    fun atualizar() {
        if (_estado.value.aAtualizar) return

        _estado.update { it.aCarregar() }
        viewModelScope.launch {
            val resultado = colmeias.colmeiasDoApiario(apiaryId)
            _estado.update {
                when (resultado) {
                    is ApiResult.Sucesso ->
                        it.comConteudo(if (resultado.dados.isEmpty()) UiState.Empty else UiState.Success(resultado.dados))
                    is ApiResult.Falha -> it.comFalha(resultado.erro.mensagem())
                }
            }
        }
    }

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun avisoMostrado() = _estado.update { it.copy(aviso = null) }
}
