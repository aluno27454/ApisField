package pt.uptomar.dam2026.apisfield.ui.apiary

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ActivityApiaryBinding
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState
import pt.uptomar.dam2026.apisfield.ui.dashboard.HivesAdapter
import pt.uptomar.dam2026.apisfield.ui.hive.HiveDetailActivity

/**
 * Colmeias de um apiário, com o mesmo cartão do painel. Tocar numa abre o detalhe.
 *
 * Abre-se com [intent]. O nome e o local do apiário vêm no intent, para a toolbar aparecer logo,
 * sem esperar pela API. A lógica está no [ApiaryViewModel].
 *
 * A ação Editar abre o [ApiaryFormActivity]. Se o apiário mudar ou for apagado, devolve
 * [android.app.Activity.RESULT_OK], para o painel atualizar a lista.
 */
class ApiaryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityApiaryBinding

    private val appContainer get() = (application as ApisFieldApp).container

    private val vm: ApiaryViewModel by viewModels {
        viewModelFactory {
            initializer { ApiaryViewModel(apiaryId, appContainer.hiveRepository) }
        }
    }

    /** Volta do formulário: atualiza a toolbar, ou fecha se o apiário foi apagado. */
    private val editApiary = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        when (result.resultCode) {
            RESULT_OK -> {
                setResult(RESULT_OK)
                ApiaryFormActivity.savedName(result.data)?.let { title = it }
                supportActionBar?.subtitle = ApiaryFormActivity.savedLabel(result.data)?.takeIf { it.isNotBlank() }
            }
            ApiaryFormActivity.RESULT_DELETED -> {
                setResult(RESULT_OK)
                finish()
            }
        }
    }

    private val apiaryId get() = intent.getIntExtra(EXTRA_ID, 0)

    private val hives = HivesAdapter { hive ->
        startActivity(HiveDetailActivity.intent(this, hive.id))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityApiaryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = intent.getStringExtra(EXTRA_NAME).orEmpty()
        supportActionBar?.subtitle = intent.getStringExtra(EXTRA_LABEL)?.takeIf { it.isNotBlank() }

        binding.list.adapter = hives
        binding.message.btnRetry.setOnClickListener { vm.refresh() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { vm.state.collect(::show) }
                // Se a sessão expirar aqui (401), fecha: a MainActivity, por baixo, volta ao login.
                launch {
                    appContainer.session.user.first { it == null }
                    finish()
                }
            }
        }
    }

    private fun show(state: ScreenUiState<List<Hive>>) {
        val content = state.content
        binding.list.isVisible = content is UiState.Success
        binding.progress.isVisible = content is UiState.Loading
        binding.refreshProgress.isVisible = state.isRefreshing && content is UiState.Success
        binding.message.root.isVisible = content is UiState.Empty || content is UiState.Error

        when (content) {
            is UiState.Loading -> Unit
            is UiState.Success -> hives.submitList(content.data)
            is UiState.Empty -> {
                binding.message.tvMessageTitle.setText(R.string.apiary_empty_title)
                binding.message.tvMessageText.setText(R.string.apiary_empty_text)
                binding.message.btnRetry.isVisible = false
            }
            is UiState.Error -> {
                binding.message.tvMessageTitle.setText(R.string.apiary_error_title)
                binding.message.tvMessageText.setText(content.message)
                binding.message.btnRetry.isVisible = true
            }
        }

        state.notice?.let {
            Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show()
            vm.noticeShown()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_apiary, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.actionEdit -> {
            editApiary.launch(ApiaryFormActivity.intent(this, apiaryId))
            true
        }
        R.id.actionRefresh -> {
            vm.refresh()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    /** A seta da toolbar volta ao painel. */
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /** Afasta a toolbar da barra de estado e o fim da lista da barra de gestos (ecrã de ponta a ponta). */
    private fun applySystemInsets() {
        val listPadding = binding.list.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val m = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.toolbar.updatePadding(left = m.left, top = m.top, right = m.right)
            binding.body.updatePadding(left = m.left, right = m.right)
            binding.list.updatePadding(bottom = listPadding + m.bottom)
            insets
        }
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_LABEL = "label"

        /** Intent para abrir as colmeias do [apiary]. */
        fun intent(context: Context, apiary: Apiary): Intent =
            Intent(context, ApiaryActivity::class.java)
                .putExtra(EXTRA_ID, apiary.id)
                .putExtra(EXTRA_NAME, apiary.name)
                .putExtra(EXTRA_LABEL, apiary.label)
    }
}
