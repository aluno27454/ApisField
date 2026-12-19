package pt.uptomar.dam2026.apisfield.ui.auth

import android.app.Activity
import android.content.Intent
import android.view.View
import android.widget.TextView
import com.google.android.material.textfield.TextInputLayout
import pt.uptomar.dam2026.apisfield.MainActivity
import pt.uptomar.dam2026.apisfield.ui.common.resolve

/*
 * Código partilhado pelos ecrãs de login e de registo.
 */

/**
 * Desenha o [state] nos campos [fields], no texto de erro geral [message], no [button] e no [progress].
 * Durante o pedido, o botão fica desativado e aparece o indicador de progresso.
 */
fun Activity.showState(
    state: FormUiState,
    fields: Map<Field, TextInputLayout>,
    message: TextView,
    button: View,
    progress: View,
) {
    for ((field, layout) in fields) layout.error = state.errors[field]?.resolve(this)
    message.text = state.message?.resolve(this)
    message.visibility = if (state.message == null) View.GONE else View.VISIBLE
    button.isEnabled = !state.isSubmitting
    progress.visibility = if (state.isSubmitting) View.VISIBLE else View.GONE
}

/**
 * Abre o ecrã principal e fecha todos os ecrãs anteriores (login e registo), para o botão
 * "voltar" do Android não regressar ao login com a sessão já iniciada.
 */
fun Activity.openMainScreen() {
    startActivity(
        Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    )
}
