package pt.uptomar.dam2026.apisfield.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.AuthRepository
import pt.uptomar.dam2026.apisfield.domain.Validators
import pt.uptomar.dam2026.apisfield.ui.common.UiText
import pt.uptomar.dam2026.apisfield.ui.common.text

/**
 * Estado e lógica do ecrã de login.
 *
 * O ViewModel sobrevive à rotação do ecrã: um pedido a meio não se perde e os erros continuam visíveis.
 * A Activity só desenha o [state] e chama [login].
 */
class LoginViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(FormUiState())
    val state: StateFlow<FormUiState> = _state.asStateFlow()

    private val _unsentVisits = MutableStateFlow(0)

    /** Visitas por enviar que ficaram de quem tinha a sessão que expirou. Perdem-se se entrar outra conta. */
    val unsentVisits: StateFlow<Int> = _unsentVisits.asStateFlow()

    init {
        viewModelScope.launch { _unsentVisits.value = auth.unsentVisitCount() }
    }

    /** Valida os campos e, se estiverem bem, inicia sessão. */
    fun login(email: String, password: String) {
        // Ignora toques repetidos no botão enquanto o pedido está a decorrer.
        if (_state.value.isSubmitting) return

        val errors = buildMap {
            Validators.email(email)?.let { put(Field.EMAIL, it.text()) }
            Validators.loginPassword(password)?.let { put(Field.PASSWORD, it.text()) }
        }
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, message = null) }
            return
        }

        _state.update { it.copy(errors = emptyMap(), message = null, isSubmitting = true) }
        viewModelScope.launch {
            when (val r = auth.login(email, password)) {
                is ApiResult.Success -> _state.update { it.copy(isSubmitting = false, isDone = true) }
                is ApiResult.Failure -> _state.update { it.withError(r.error) }
            }
        }
    }

    /** Apaga o erro de um campo quando o utilizador volta a escrever nele. */
    fun clearError(field: Field) = _state.update { it.copy(errors = it.errors - field) }

    private fun FormUiState.withError(error: ApiError) = when (error) {
        // No login, o 401 significa email ou palavra-passe errados (não sessão expirada).
        ApiError.Unauthorized -> copy(isSubmitting = false, message = UiText.Resource(R.string.login_error_credentials))
        is ApiError.Validation -> copy(isSubmitting = false, errors = error.byField(), message = UiText.Resource(error.message()))
        else -> copy(isSubmitting = false, message = UiText.Resource(error.message()))
    }
}
