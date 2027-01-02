package pt.uptomar.dam2026.apisfield.ui.auth

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
import pt.uptomar.dam2026.apisfield.databinding.ActivityRegisterBinding
import pt.uptomar.dam2026.apisfield.ui.common.enableEdgeToEdgeWithVisibleIcons

/**
 * Ecrã de criação de conta, aberto a partir do login. Depois de criar a conta, a sessão fica
 * iniciada e abre-se o ecrã principal. Funciona como a [LoginActivity], com mais dois campos.
 */
class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding

    private val vm: RegisterViewModel by viewModels {
        viewModelFactory { initializer { RegisterViewModel((application as ApisFieldApp).container.authRepository) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithVisibleIcons()
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.btnCreate.setOnClickListener { register() }
        binding.etConfirmation.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) register()
            action == EditorInfo.IME_ACTION_DONE
        }
        clearErrorOnTyping(binding.etName, Field.NAME)
        clearErrorOnTyping(binding.etEmail, Field.EMAIL)
        clearErrorOnTyping(binding.etPassword, Field.PASSWORD)
        clearErrorOnTyping(binding.etConfirmation, Field.CONFIRMATION)

        observeState()
    }

    private fun register() = vm.register(
        binding.etName.text.toString(),
        binding.etEmail.text.toString(),
        binding.etPassword.text.toString(),
        binding.etConfirmation.text.toString(),
    )

    private fun clearErrorOnTyping(input: TextInputEditText, field: Field) {
        input.doAfterTextChanged { if (input.hasFocus()) vm.clearError(field) }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect { state ->
                    showState(
                        state,
                        mapOf(
                            Field.NAME to binding.tilName,
                            Field.EMAIL to binding.tilEmail,
                            Field.PASSWORD to binding.tilPassword,
                            Field.CONFIRMATION to binding.tilConfirmation,
                        ),
                        binding.tvMessage, binding.btnCreate, binding.progress,
                    )
                    if (state.isDone) {
                        openMainScreen()
                        finish()
                    }
                }
            }
        }
    }

    /** Seta de voltar da toolbar: regressa ao login. */
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun applySystemInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val m = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            binding.toolbar.updatePadding(left = m.left, top = m.top, right = m.right)
            binding.scrollRegister.updatePadding(left = m.left, right = m.right, bottom = m.bottom)
            insets
        }
    }
}
