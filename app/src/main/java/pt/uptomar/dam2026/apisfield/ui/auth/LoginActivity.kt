package pt.uptomar.dam2026.apisfield.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ActivityLoginBinding
import pt.uptomar.dam2026.apisfield.ui.common.enableEdgeToEdgeWithVisibleIcons

/**
 * Ecrã de arranque: login com email e palavra-passe.
 *
 * Se já houver sessão guardada, salta logo para a MainActivity sem mostrar o formulário.
 * A lógica (validação, pedido, erros) está no [LoginViewModel]; aqui só se liga o formulário ao estado.
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding

    /** O ViewModel recebe o repositório do AppContainer (injeção de dependências manual). */
    private val vm: LoginViewModel by viewModels {
        viewModelFactory { initializer { LoginViewModel((application as ApisFieldApp).container.authRepository) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ((application as ApisFieldApp).container.session.user.value != null) {
            openMainScreen()
            finish()
            return
        }

        enableEdgeToEdgeWithVisibleIcons(darkToolbar = false)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        binding.btnLogin.setOnClickListener { login() }
        // "Concluído" no teclado, no campo da palavra-passe, faz o mesmo que o botão.
        binding.etPassword.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) login()
            action == EditorInfo.IME_ACTION_DONE
        }
        binding.btnCreateAccount.setOnClickListener { startActivity(Intent(this, RegisterActivity::class.java)) }
        clearErrorOnTyping(binding.etEmail, Field.EMAIL)
        clearErrorOnTyping(binding.etPassword, Field.PASSWORD)

        observeState()
    }

    private fun login() = vm.login(binding.etEmail.text.toString(), binding.etPassword.text.toString())

    /**
     * Quando o utilizador volta a escrever num campo com erro, o erro desaparece.
     * Só conta se o campo tiver o foco: ao rodar o ecrã, o Android repõe o texto sozinho e isso
     * não deve apagar os erros.
     */
    private fun clearErrorOnTyping(input: TextInputEditText, field: Field) {
        input.doAfterTextChanged { if (input.hasFocus()) vm.clearError(field) }
    }

    /** Desenha cada novo estado enquanto o ecrã está visível (STARTED). */
    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { vm.unsentVisits.collect(::showUnsentVisits) }
                vm.state.collect { state ->
                    showState(
                        state,
                        mapOf(Field.EMAIL to binding.tilEmail, Field.PASSWORD to binding.tilPassword),
                        binding.tvMessage, binding.btnLogin, binding.progress,
                    )
                    if (state.isDone) {
                        openMainScreen()
                        finish()
                    }
                }
            }
        }
    }

    /** Avisa de que há visitas por enviar da conta anterior, antes de entrar com outra. */
    private fun showUnsentVisits(count: Int) {
        binding.tvUnsent.isVisible = count > 0
        binding.tvUnsent.text = resources.getQuantityString(R.plurals.login_unsent_visits, count, count)
    }

    /** Afasta o conteúdo das barras do sistema e do teclado (ecrã de ponta a ponta). */
    private fun applySystemInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val m = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.updatePadding(left = m.left, top = m.top, right = m.right, bottom = m.bottom)
            insets
        }
    }
}
