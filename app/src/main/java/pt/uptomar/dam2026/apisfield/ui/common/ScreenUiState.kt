package pt.uptomar.dam2026.apisfield.ui.common

import androidx.annotation.StringRes

/**
 * Estado de um ecrã que carrega dados e os pode atualizar (painel, detalhe da colmeia...).
 *
 * @property content o que ocupa o ecrã.
 * @property isRefreshing há um pedido a decorrer.
 * @property notice mensagem a mostrar uma vez, quando a atualização falha mas há dados antigos no ecrã.
 */
data class ScreenUiState<T>(
    val content: UiState<T> = UiState.Loading,
    val isRefreshing: Boolean = false,
    @param:StringRes val notice: Int? = null,
) {
    /** Começou um pedido. Os dados que já estiverem no ecrã continuam visíveis. */
    fun loading() = ScreenUiState<T>(
        content = if (content is UiState.Success) content else UiState.Loading,
        isRefreshing = true,
    )

    /** O pedido correu bem. */
    fun withContent(newContent: UiState<T>) = ScreenUiState<T>(content = newContent)

    /** O pedido falhou. Com dados no ecrã, o erro é só um aviso; sem eles, ocupa o ecrã. */
    fun withFailure(@StringRes message: Int): ScreenUiState<T> =
        if (content is UiState.Success) ScreenUiState(content = content, notice = message)
        else ScreenUiState(content = UiState.Error(message))
}
