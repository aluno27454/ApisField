package pt.uptomar.dam2026.apisfield.ui.alertas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.mensagem
import pt.uptomar.dam2026.apisfield.data.repository.AlertRepository
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.ui.common.EcraUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/** Carrega os alertas e marca-os como lidos. O primeiro carregamento é feito ao criar o ViewModel. */
class AlertasViewModel(private val alertas: AlertRepository) : ViewModel() {

    private val _estado = MutableStateFlow(EcraUiState<List<Alert>>())
    val estado: StateFlow<EcraUiState<List<Alert>>> = _estado.asStateFlow()

    init {
        atualizar()
    }

    /** Volta a pedir os alertas. Se já houver uma lista no ecrã, ela continua visível durante o pedido. */
    fun atualizar() {
        if (_estado.value.aAtualizar) return

        _estado.update { it.aCarregar() }
        viewModelScope.launch {
            val resultado = alertas.alertas()
            _estado.update {
                when (resultado) {
                    is ApiResult.Sucesso -> it.comConteudo(conteudoDe(resultado.dados))
                    is ApiResult.Falha -> it.comFalha(resultado.erro.mensagem())
                }
            }
        }
    }

    /**
     * Marca o [alerta] como lido, ao tocar nele. Aparece lido logo, sem esperar pela API, porque o
     * detalhe da colmeia abre por cima no mesmo instante. Se a API falhar, volta a ficar por ler
     * e aparece um aviso.
     */
    fun marcarComoLido(alerta: Alert) {
        if (alerta.read) return

        mudarLido(alerta.id, lido = true)
        viewModelScope.launch {
            val resultado = alertas.marcarComoLido(alerta.id)
            if (resultado is ApiResult.Falha) {
                mudarLido(alerta.id, lido = false)
                _estado.update { it.copy(aviso = resultado.erro.mensagem()) }
            }
        }
    }

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun avisoMostrado() = _estado.update { it.copy(aviso = null) }

    private fun mudarLido(id: Int, lido: Boolean) = _estado.update { estado ->
        val conteudo = estado.conteudo
        if (conteudo !is UiState.Success) return@update estado
        estado.copy(conteudo = UiState.Success(conteudo.data.map { if (it.id == id) it.copy(read = lido) else it }))
    }

    /** A API já os manda por ordem, mas a ordem do ecrã não deve depender disso. */
    private fun conteudoDe(lista: List<Alert>): UiState<List<Alert>> =
        if (lista.isEmpty()) UiState.Empty else UiState.Success(lista.sortedByDescending { it.timestamp })
}
