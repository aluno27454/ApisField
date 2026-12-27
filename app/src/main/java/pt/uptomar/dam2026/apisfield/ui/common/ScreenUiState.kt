package pt.uptomar.dam2026.apisfield.ui.common

import androidx.annotation.StringRes
import pt.uptomar.dam2026.apisfield.R

/**
 * Estado de um ecrã que carrega dados e os pode atualizar (painel, detalhe da colmeia...).
 *
 * @property content o que ocupa o ecrã.
 * @property isRefreshing há um pedido a decorrer.
 * @property notice mensagem a mostrar uma vez, quando a atualização falha mas há dados antigos no ecrã.
 * @property isOffline não houve ligação à API: o ecrã mostra os últimos dados conhecidos, com uma
 * faixa a dizê-lo, até um pedido correr bem.
 */
data class ScreenUiState<T>(
    val content: UiState<T> = UiState.Loading,
    val isRefreshing: Boolean = false,
    @param:StringRes val notice: Int? = null,
    val isOffline: Boolean = false,
) {
    /**
     * Começou um pedido. Os dados que já estiverem no ecrã continuam visíveis, e a faixa de sem
     * ligação também, até se saber se a ligação voltou.
     */
    fun loading() = ScreenUiState<T>(
        content = if (content is UiState.Success || isOffline) content else UiState.Loading,
        isRefreshing = true,
        isOffline = isOffline,
    )

    /** O pedido correu bem. */
    fun withContent(newContent: UiState<T>) = ScreenUiState<T>(content = newContent)

    /**
     * O pedido falhou por não haver ligação. Os dados que estiverem no ecrã ficam; se não houver,
     * mostram-se os guardados no telemóvel ([saved]). Em ambos os casos aparece a faixa de sem
     * ligação, e não a Snackbar. Sem nada guardado (null), é um erro como os outros.
     */
    fun withoutConnection(saved: UiState<T>?): ScreenUiState<T> = when {
        content is UiState.Success -> ScreenUiState(content = content, isOffline = true)
        saved != null -> ScreenUiState(content = saved, isOffline = true)
        else -> ScreenUiState(content = UiState.Error(R.string.error_no_connection))
    }

    /** O pedido falhou. Com dados no ecrã, o erro é só um aviso; sem eles, ocupa o ecrã. */
    fun withFailure(@StringRes message: Int): ScreenUiState<T> =
        if (content is UiState.Success) ScreenUiState(content = content, notice = message)
        else ScreenUiState(content = UiState.Error(message))
}
