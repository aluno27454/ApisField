package pt.uptomar.dam2026.apisfield.ui.hive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.HiveHistory
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Carrega uma colmeia pelo [id] e o seu histórico. O primeiro carregamento é feito ao criar o ViewModel.
 *
 * O histórico tem um estado à parte: se só ele falhar, as leituras atuais aparecem na mesma.
 *
 * Sem rede, mostra a colmeia guardada no telemóvel, com as últimas leituras conhecidas. O histórico
 * não se guarda: fica o erro dele, com "Tentar outra vez".
 */
class HiveDetailViewModel(private val id: Int, private val hives: HiveRepository) : ViewModel() {

    private val _state = MutableStateFlow(ScreenUiState<Hive>())
    val state: StateFlow<ScreenUiState<Hive>> = _state.asStateFlow()

    private val _history = MutableStateFlow<UiState<HiveHistory>>(UiState.Loading)
    val history: StateFlow<UiState<HiveHistory>> = _history.asStateFlow()

    /** Os dois pedidos a decorrer, para não os repetir a cada toque em Atualizar. */
    private var requests: Job? = null

    /** O pedido do histórico pedido em [retryHistory], para não o repetir a cada toque. */
    private var historyRetry: Job? = null

    init {
        refresh()
    }

    /** Volta a pedir a colmeia e o histórico. O que já estiver no ecrã continua visível durante os pedidos. */
    fun refresh() {
        if (requests?.isActive == true) return

        _state.update { it.loading() }
        if (_history.value !is UiState.Success) _history.value = UiState.Loading
        // Em paralelo: o ecrã aparece assim que a colmeia chega, sem esperar pelo histórico.
        requests = viewModelScope.launch {
            launch { loadHive() }
            launch { loadHistory() }
        }
    }

    /**
     * Pede outra vez só o histórico, depois de ter falhado. As leituras no ecrã ficam como estão.
     * Com a faixa "Sem ligação", as leituras são as guardadas: pede-se tudo outra vez ([refresh]),
     * para a faixa sair se a ligação tiver voltado.
     */
    fun retryHistory() {
        if (_state.value.isOffline) return refresh()
        if (requests?.isActive == true || historyRetry?.isActive == true) return
        _history.value = UiState.Loading
        historyRetry = viewModelScope.launch { loadHistory() }
    }

    /** O ecrã saiu de vista para outro ecrã (ver [screenShown]). Fica aqui porque o ViewModel sobrevive a rodar o telemóvel. */
    private var wasHidden = false

    /** O ecrã deixou de estar à vista. Não se chama ao rodar o telemóvel, porque o ecrã não sai. */
    fun screenHidden() {
        wasHidden = true
    }

    /**
     * O ecrã voltou a estar à vista. Se tinha saído e estava sem ligação, tenta outra vez, para a
     * faixa não ficar a dizer "Sem ligação" quando a ligação já voltou noutro ecrã. Ao abrir o ecrã
     * ou ao rodar o telemóvel não faz nada.
     */
    fun screenShown() {
        if (!wasHidden) return
        wasHidden = false
        if (_state.value.isOffline) refresh()
    }

    private suspend fun loadHive() {
        val result = hives.hive(id)
        if (result is ApiResult.Failure && result.error == ApiError.NoConnection) {
            val saved = hives.cachedHives.first().find { it.id == id }?.let { UiState.Success(it) }
            _state.update { it.withoutConnection(saved) }
            return
        }
        _state.update {
            when (result) {
                is ApiResult.Success -> it.withContent(UiState.Success(result.data))
                is ApiResult.Failure -> it.withFailure(result.error.message())
            }
        }
    }

    private suspend fun loadHistory() {
        when (val result = hives.history(id)) {
            is ApiResult.Success ->
                _history.value = if (result.data.hasValues()) UiState.Success(result.data) else UiState.Empty
            // Se já houver gráficos no ecrã, ficam os anteriores.
            is ApiResult.Failure -> if (_history.value !is UiState.Success) {
                _history.value = UiState.Error(result.error.message())
            }
        }
    }

    private fun HiveHistory.hasValues() = (temperature + weight + co2).any { it.value != null }

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun noticeShown() = _state.update { it.copy(notice = null) }
}
