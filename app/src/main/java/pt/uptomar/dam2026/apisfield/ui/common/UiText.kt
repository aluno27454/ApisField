package pt.uptomar.dam2026.apisfield.ui.common

import android.content.Context
import androidx.annotation.StringRes

/**
 * Texto a mostrar na UI, que pode vir de `strings.xml` ou já pronto (ex.: uma mensagem da API).
 *
 * Os ViewModels não guardam o Context (perderiam-no ao rodar o ecrã), por isso não resolvem as
 * strings: guardam o id ou o texto, e é a Activity que o converte com [resolve].
 */
sealed interface UiText {
    data class Resource(@StringRes val id: Int) : UiText
    data class Literal(val value: String) : UiText
}

fun UiText.resolve(context: Context): String = when (this) {
    is UiText.Resource -> context.getString(id)
    is UiText.Literal -> value
}
