package pt.uptomar.dam2026.apisfield.ui.hive

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Filter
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ActivityHiveFormBinding
import pt.uptomar.dam2026.apisfield.domain.model.HiveModel
import pt.uptomar.dam2026.apisfield.ui.common.enableEdgeToEdgeWithVisibleIcons
import pt.uptomar.dam2026.apisfield.ui.common.resolve

/**
 * Formulário para criar ou editar uma colmeia: nome, modelo e apiário. Ao editar, a toolbar tem a
 * ação de apagar.
 *
 * Abre-se com [newIntent] ou [editIntent] e devolve o resultado ao ecrã que o abriu: [Activity.RESULT_OK] se a colmeia
 * foi gravada, ou [RESULT_DELETED]. A lógica está no [HiveFormViewModel]; aqui só se desenha o estado.
 */
class HiveFormActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHiveFormBinding

    private val appContainer get() = (application as ApisFieldApp).container

    private val hiveId: Int? get() = intent.getIntExtra(EXTRA_ID, NO_ID).takeIf { it != NO_ID }

    private val vm: HiveFormViewModel by viewModels {
        viewModelFactory {
            initializer {
                HiveFormViewModel(
                    hiveId,
                    intent.getIntExtra(EXTRA_APIARY_ID, NO_ID).takeIf { it != NO_ID },
                    appContainer.hiveRepository,
                    appContainer.apiaryRepository,
                )
            }
        }
    }

    /** Apiários mostrados na lista, pela mesma ordem; o toque devolve a posição. */
    private var shownApiaries: List<ApiaryOption> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithVisibleIcons()
        binding = ActivityHiveFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setTitle(if (hiveId == null) R.string.hive_form_new_title else R.string.hive_form_edit_title)

        binding.btnSave.setOnClickListener { save() }
        binding.etName.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) save()
            action == EditorInfo.IME_ACTION_DONE
        }
        binding.etName.doAfterTextChanged {
            if (binding.etName.hasFocus()) vm.clearError(HiveField.NAME)
        }
        binding.groupModel.addOnButtonCheckedListener { _, id, isChecked ->
            if (isChecked) vm.selectModel(if (id == R.id.btnPro) HiveModel.PRO else HiveModel.STARTER)
        }
        binding.acApiary.setOnItemClickListener { _, _, position, _ ->
            shownApiaries.getOrNull(position)?.let { vm.selectApiary(it.id) }
        }
        binding.message.btnRetry.setOnClickListener { vm.retryLoad() }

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

    private fun save() = vm.save(binding.etName.text.toString())

    private fun show(state: HiveFormUiState) {
        binding.loadProgress.isVisible = state.isLoading
        binding.scroll.isVisible = !state.isLoading && state.loadError == null
        binding.message.root.isVisible = state.loadError != null
        state.loadError?.let {
            binding.message.tvMessageTitle.setText(R.string.hive_form_load_error_title)
            binding.message.tvMessageText.setText(it)
            binding.message.btnRetry.isVisible = true
        }

        state.nameFill?.let {
            binding.etName.setText(it)
            vm.nameFilled()
        }

        val modelButton = if (state.model == HiveModel.PRO) R.id.btnPro else R.id.btnStarter
        if (binding.groupModel.checkedButtonId != modelButton) binding.groupModel.check(modelButton)

        showApiaries(state)

        binding.tilName.error = state.errors[HiveField.NAME]?.resolve(this)
        binding.tilApiary.error = state.errors[HiveField.APIARY]?.resolve(this)

        binding.tvMessage.isVisible = state.message != null
        binding.tvMessage.text = state.message?.resolve(this)
        binding.btnSave.isEnabled = !state.isSubmitting
        binding.submitProgress.isVisible = state.isSubmitting
        // Mostra ou esconde a ação de apagar (ver onPrepareOptionsMenu).
        invalidateOptionsMenu()

        when (state.done) {
            is HiveFormDone.Saved -> finishWith(Activity.RESULT_OK)
            HiveFormDone.Deleted -> finishWith(RESULT_DELETED)
            null -> Unit
        }
    }

    /** A lista dos apiários e o escolhido. Sem nenhum, explica que é preciso criar um primeiro. */
    private fun showApiaries(state: HiveFormUiState) {
        if (state.apiaries != shownApiaries) {
            shownApiaries = state.apiaries
            binding.acApiary.setAdapter(UnfilteredAdapter(this, state.apiaries.map { it.name }))
        }
        val chosen = state.apiaries.firstOrNull { it.id == state.apiaryId }?.name.orEmpty()
        // false: escrever o nome não volta a filtrar nem abrir a lista.
        if (binding.acApiary.text.toString() != chosen) binding.acApiary.setText(chosen, false)

        binding.tilApiary.helperText = when {
            !state.isLoading && state.apiaries.isEmpty() -> getString(R.string.hive_form_no_apiaries)
            state.isEditing -> getString(R.string.hive_form_apiary_move_help)
            else -> null
        }
    }

    /**
     * Lista que mostra sempre todos os apiários. O adaptador normal filtra as opções pelo texto do
     * campo; aqui o campo tem sempre o nome do apiário escolhido (por exemplo, o que o Android repõe
     * ao rodar o ecrã), e a lista podia ficar só com esse.
     */
    private class UnfilteredAdapter(context: Context, private val names: List<String>) :
        ArrayAdapter<String>(context, R.layout.item_dropdown, names) {

        override fun getFilter(): Filter = object : Filter() {
            override fun performFiltering(constraint: CharSequence?) =
                FilterResults().apply { values = names; count = names.size }

            override fun publishResults(constraint: CharSequence?, results: FilterResults?) = notifyDataSetChanged()
        }
    }

    /** Pede confirmação, porque apagar a colmeia apaga também as visitas e não se pode desfazer. */
    private fun confirmDelete() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.hive_form_delete_title)
            .setMessage(R.string.hive_form_delete_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.hive_form_delete_confirm) { _, _ -> vm.delete() }
            .show()
    }

    private fun finishWith(resultCode: Int) {
        setResult(resultCode)
        finish()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_hive_form, menu)
        return true
    }

    /** Apagar só existe ao editar, depois de a colmeia carregar. */
    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val state = vm.state.value
        menu.findItem(R.id.actionDelete)?.isVisible =
            state.isEditing && !state.isLoading && state.loadError == null && !state.isSubmitting
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != R.id.actionDelete) return super.onOptionsItemSelected(item)
        confirmDelete()
        return true
    }

    /** A seta da toolbar fecha o formulário sem gravar. */
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /** Afasta a toolbar da barra de estado e o fim do formulário da barra de gestos e do teclado. */
    private fun applySystemInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val m = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
            )
            binding.toolbar.updatePadding(left = m.left, top = m.top, right = m.right)
            binding.body.updatePadding(left = m.left, right = m.right)
            binding.scroll.updatePadding(bottom = m.bottom)
            insets
        }
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_APIARY_ID = "apiary_id"
        private const val NO_ID = -1

        /** A colmeia foi apagada. */
        const val RESULT_DELETED = Activity.RESULT_FIRST_USER

        /** Intent para criar uma colmeia nova, já no apiário [apiaryId] se for dado. */
        fun newIntent(context: Context, apiaryId: Int? = null): Intent =
            Intent(context, HiveFormActivity::class.java).apply {
                if (apiaryId != null) putExtra(EXTRA_APIARY_ID, apiaryId)
            }

        /** Intent para editar a colmeia [hiveId]. */
        fun editIntent(context: Context, hiveId: Int): Intent =
            Intent(context, HiveFormActivity::class.java).putExtra(EXTRA_ID, hiveId)
    }
}
