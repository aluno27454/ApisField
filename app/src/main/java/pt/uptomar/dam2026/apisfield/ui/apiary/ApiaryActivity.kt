package pt.uptomar.dam2026.apisfield.ui.apiary

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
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
import pt.uptomar.dam2026.apisfield.ui.common.enableEdgeToEdgeWithVisibleIcons
import pt.uptomar.dam2026.apisfield.ui.dashboard.HivesAdapter
import pt.uptomar.dam2026.apisfield.ui.hive.HiveDetailActivity
import pt.uptomar.dam2026.apisfield.ui.hive.HiveFormActivity

/**
 * Colmeias de um apiário, com o mesmo cartão do painel. Tocar numa abre o detalhe.
 *
 * Abre-se com [intent]. O nome e o local do apiário vêm no intent, para a toolbar aparecer logo,
 * sem esperar pela API. A lógica está no [ApiaryViewModel].
 *
 * A ação Editar abre o [ApiaryFormActivity] e o botão Nova colmeia o [HiveFormActivity], já com
 * este apiário escolhido. Se o apiário ou as colmeias mudarem, devolve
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
                markChanged()
                showHeader(
                    ApiaryFormActivity.savedName(result.data) ?: name,
                    ApiaryFormActivity.savedLabel(result.data) ?: label,
                )
            }
            ApiaryFormActivity.RESULT_DELETED -> {
                markChanged()
                finish()
            }
        }
    }

    /** Nome e local mostrados na toolbar; mudam se o apiário for editado. */
    private var name = ""
    private var label = ""

    /**
     * O apiário foi editado aqui. Guarda-se ao rodar o ecrã porque o resultado da Activity não
     * sobrevive a isso, e sem ele o painel não se atualizava.
     */
    private var changed = false

    private val apiaryId get() = intent.getIntExtra(EXTRA_ID, 0)

    /**
     * Volta de uma colmeia (detalhe ou formulário): se mudou, foi criada ou apagada, a lista volta
     * a ser pedida e o painel também se atualiza.
     */
    private val openHive = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            markChanged()
            vm.refresh()
        }
    }

    private val hives = HivesAdapter { hive ->
        openHive.launch(HiveDetailActivity.intent(this, hive.id))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithVisibleIcons()
        binding = ActivityApiaryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        if (savedInstanceState?.getBoolean(STATE_CHANGED) == true) markChanged()
        showHeader(
            savedInstanceState?.getString(STATE_NAME) ?: intent.getStringExtra(EXTRA_NAME).orEmpty(),
            savedInstanceState?.getString(STATE_LABEL) ?: intent.getStringExtra(EXTRA_LABEL).orEmpty(),
        )

        binding.list.adapter = hives
        binding.message.btnRetry.setOnClickListener { vm.refresh() }
        binding.fabNewHive.setOnClickListener { openHive.launch(HiveFormActivity.newIntent(this, apiaryId)) }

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
        // Sem ligação, o ecrã pode estar vazio e mesmo assim a atualizar: mostra-se a barra na mesma.
        binding.refreshProgress.isVisible = state.isRefreshing && (content is UiState.Success || state.isOffline)
        binding.offlineBanner.root.isVisible = state.isOffline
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

    private fun showHeader(name: String, label: String) {
        this.name = name
        this.label = label
        title = name
        supportActionBar?.subtitle = label.takeIf { it.isNotBlank() }
    }

    /** O painel, por baixo, tem de voltar a pedir a lista. */
    private fun markChanged() {
        changed = true
        setResult(RESULT_OK)
    }

    /** Se a ligação voltou noutro ecrã, a faixa "Sem ligação" sai sem tocar em Atualizar (ver [onStop]). */
    override fun onStart() {
        super.onStart()
        vm.screenShown()
    }

    /** Rodar o telemóvel também passa por aqui, mas aí o ecrã não sai de vista. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) vm.screenHidden()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_CHANGED, changed)
        outState.putString(STATE_NAME, name)
        outState.putString(STATE_LABEL, label)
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
        val fabMargin = (binding.fabNewHive.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val m = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.toolbar.updatePadding(left = m.left, top = m.top, right = m.right)
            binding.body.updatePadding(left = m.left, right = m.right)
            binding.list.updatePadding(bottom = listPadding + m.bottom)
            binding.fabNewHive.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = fabMargin + m.bottom }
            insets
        }
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_LABEL = "label"
        private const val STATE_CHANGED = "changed"
        private const val STATE_NAME = "name"
        private const val STATE_LABEL = "label"

        /** Intent para abrir as colmeias do [apiary]. */
        fun intent(context: Context, apiary: Apiary): Intent =
            Intent(context, ApiaryActivity::class.java)
                .putExtra(EXTRA_ID, apiary.id)
                .putExtra(EXTRA_NAME, apiary.name)
                .putExtra(EXTRA_LABEL, apiary.label)
    }
}
