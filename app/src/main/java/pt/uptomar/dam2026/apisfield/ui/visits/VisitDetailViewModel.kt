package pt.uptomar.dam2026.apisfield.ui.visits

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.VisitRepository
import pt.uptomar.dam2026.apisfield.domain.model.Visit

/**
 * Estado do detalhe de uma visita.
 *
 * @property visit null enquanto não é lida do telemóvel.
 * @property isDeleting está a apagar.
 * @property isGone a visita já não existe: o ecrã fecha.
 * @property notice mensagem a mostrar uma vez, quando não dá para apagar.
 */
data class VisitDetailUiState(
    val visit: Visit? = null,
    val isDeleting: Boolean = false,
    val isGone: Boolean = false,
    @param:StringRes val notice: Int? = null,
)

/** Detalhe da visita com o id [localId] no telemóvel. Só precisa de rede para apagar. */
class VisitDetailViewModel(localId: Long, private val visits: VisitRepository) : ViewModel() {

    private val _state = MutableStateFlow(VisitDetailUiState())
    val state: StateFlow<VisitDetailUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            visits.visit(localId).collect { visit ->
                _state.update { if (visit == null) it.copy(isGone = true) else it.copy(visit = visit) }
            }
        }
    }

    /** Apaga a visita, depois de o utilizador confirmar. Quando ela desaparece, o estado passa a `isGone`. */
    fun delete() {
        val visit = _state.value.visit ?: return
        if (_state.value.isDeleting) return

        _state.update { it.copy(isDeleting = true) }
        viewModelScope.launch {
            val result = visits.delete(visit)
            if (result is ApiResult.Failure) {
                _state.update { it.copy(isDeleting = false, notice = result.error.message()) }
            }
        }
    }

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun noticeShown() = _state.update { it.copy(notice = null) }
}
