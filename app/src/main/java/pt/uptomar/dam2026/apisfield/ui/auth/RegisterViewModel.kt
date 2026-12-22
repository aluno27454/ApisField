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

/** Estado e lógica do ecrã de criação de conta. Funciona como o [LoginViewModel], com mais dois campos. */
class RegisterViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(FormUiState())
    val state: StateFlow<FormUiState> = _state.asStateFlow()

    /** Valida os quatro campos e, se estiverem bem, cria a conta (que já fica com a sessão iniciada). */
    fun register(name: String, email: String, password: String, confirmation: String) {
        if (_state.value.isSubmitting) return

        val errors = buildMap {
            Validators.name(name)?.let { put(Field.NAME, it.text()) }
            Validators.email(email)?.let { put(Field.EMAIL, it.text()) }
            Validators.newPassword(password)?.let { put(Field.PASSWORD, it.text()) }
            Validators.confirmation(password, confirmation)?.let { put(Field.CONFIRMATION, it.text()) }
        }
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, message = null) }
            return
        }

        _state.update { it.copy(errors = emptyMap(), message = null, isSubmitting = true) }
        viewModelScope.launch {
            when (val r = auth.register(name, email, password)) {
                is ApiResult.Success -> _state.update { it.copy(isSubmitting = false, isDone = true) }
                is ApiResult.Failure -> _state.update { it.withError(r.error) }
            }
        }
    }

    fun clearError(field: Field) = _state.update { it.copy(errors = it.errors - field) }

    private fun FormUiState.withError(error: ApiError) = when (error) {
        // 409: o email já tem conta. O erro aparece no próprio campo do email.
        ApiError.Conflict -> copy(isSubmitting = false, errors = mapOf(Field.EMAIL to UiText.Resource(R.string.register_error_email_in_use)))
        is ApiError.Validation -> copy(isSubmitting = false, errors = error.byField(), message = UiText.Resource(error.message()))
        else -> copy(isSubmitting = false, message = UiText.Resource(error.message()))
    }
}
