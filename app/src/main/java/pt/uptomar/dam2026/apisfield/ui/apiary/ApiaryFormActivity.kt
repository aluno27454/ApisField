package pt.uptomar.dam2026.apisfield.ui.apiary

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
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
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ActivityApiaryFormBinding
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.ui.common.resolve

/**
 * Formulário para criar ou editar um apiário: nome, local e localização, dada pelo GPS ou escrita
 * à mão. Ao editar, a toolbar tem a ação de apagar.
 *
 * Abre-se com [intent] e devolve o resultado ao ecrã que o abriu: [Activity.RESULT_OK] com o nome e
 * o local gravados ([savedName], [savedLabel]), ou [RESULT_DELETED]. A lógica está no
 * [ApiaryFormViewModel]; aqui só se desenha o estado e se pede a permissão de localização.
 */
class ApiaryFormActivity : AppCompatActivity() {

    private lateinit var binding: ActivityApiaryFormBinding

    private val appContainer get() = (application as ApisFieldApp).container

    private val apiaryId: Int? get() = intent.getIntExtra(EXTRA_ID, NO_ID).takeIf { it != NO_ID }

    private val vm: ApiaryFormViewModel by viewModels {
        viewModelFactory {
            initializer { ApiaryFormViewModel(apiaryId, appContainer.apiaryRepository, appContainer.locationProvider) }
        }
    }

    /**
     * Resposta ao pedido de permissão. Só com a aproximada, a posição chega na mesma, com um aviso
     * que explica como dar a exata.
     */
    private val requestPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        when {
            hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) -> vm.locate()
            hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION) -> vm.locate(approximateOnly = true)
            else -> vm.permissionDenied()
        }
    }

    /** Diálogos que dependem do estado; guardam-se para não abrir dois iguais. */
    private var hasHivesDialog: AlertDialog? = null

    /** Enquanto se escreve o texto vindo do ViewModel, as alterações não contam como feitas à mão. */
    private var isFilling = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityApiaryFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setTitle(if (apiaryId == null) R.string.apiary_form_new_title else R.string.apiary_form_edit_title)

        binding.btnSave.setOnClickListener { save() }
        binding.etLongitude.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) save()
            action == EditorInfo.IME_ACTION_DONE
        }
        binding.btnLocate.setOnClickListener { locate() }
        binding.message.btnRetry.setOnClickListener { vm.retryLoad() }

        clearErrorOnTyping(binding.etName, ApiaryField.NAME)
        clearErrorOnTyping(binding.etLabel, ApiaryField.LABEL)
        clearErrorOnTyping(binding.etLatitude, ApiaryField.LATITUDE, isCoordinate = true)
        clearErrorOnTyping(binding.etLongitude, ApiaryField.LONGITUDE, isCoordinate = true)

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

    private fun save() = vm.save(
        binding.etName.text.toString(),
        binding.etLabel.text.toString(),
        binding.etLatitude.text.toString(),
        binding.etLongitude.text.toString(),
    )

    private fun clearErrorOnTyping(input: TextInputEditText, field: ApiaryField, isCoordinate: Boolean = false) {
        input.doAfterTextChanged {
            if (isFilling || !input.hasFocus()) return@doAfterTextChanged
            vm.clearError(field)
            if (isCoordinate) vm.coordinatesEdited()
        }
    }

    /**
     * Com a localização exata, pede logo a posição. Sem ela, explica primeiro para que serve e só
     * depois mostra o pedido do Android. Quem só deu a aproximada recebe outra vez o pedido, onde o
     * Android oferece a exata. Se o utilizador já recusou de vez, o Android responde logo, e o
     * formulário lembra que as coordenadas podem ser escritas à mão.
     */
    private fun locate() {
        if (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            vm.locate()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.apiary_form_permission_title)
            .setMessage(R.string.apiary_form_permission_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.apiary_form_permission_continue) { _, _ ->
                requestPermission.launch(LOCATION_PERMISSIONS)
            }
            .show()
    }

    private fun hasPermission(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun show(state: ApiaryFormUiState) {
        binding.loadProgress.isVisible = state.isLoading
        binding.scroll.isVisible = !state.isLoading && state.loadError == null
        binding.message.root.isVisible = state.loadError != null
        state.loadError?.let {
            binding.message.tvMessageTitle.setText(R.string.apiary_form_load_error_title)
            binding.message.tvMessageText.setText(it)
            binding.message.btnRetry.isVisible = true
        }

        state.fill?.let(::fill)

        binding.tilName.error = state.errors[ApiaryField.NAME]?.resolve(this)
        binding.tilLabel.error = state.errors[ApiaryField.LABEL]?.resolve(this)
        binding.tilLatitude.error = state.errors[ApiaryField.LATITUDE]?.resolve(this)
        binding.tilLongitude.error = state.errors[ApiaryField.LONGITUDE]?.resolve(this)

        binding.tvMessage.isVisible = state.message != null
        binding.tvMessage.text = state.message?.resolve(this)
        binding.btnSave.isEnabled = !state.isSubmitting
        binding.submitProgress.isVisible = state.isSubmitting

        showGps(state.gps)
        // Mostra ou esconde a ação de apagar (ver onPrepareOptionsMenu).
        invalidateOptionsMenu()

        if (state.showHasHives) showHasHives()

        when (val done = state.done) {
            is FormDone.Saved -> finishWith(Activity.RESULT_OK, done.apiary)
            FormDone.Deleted -> finishWith(RESULT_DELETED, null)
            null -> Unit
        }
    }

    /** Escreve nos campos o texto vindo do ViewModel (apiário carregado ou posição do GPS). */
    private fun fill(fill: ApiaryFill) {
        isFilling = true
        fill.name?.let(binding.etName::setText)
        fill.label?.let(binding.etLabel::setText)
        fill.latitude?.let(binding.etLatitude::setText)
        fill.longitude?.let(binding.etLongitude::setText)
        isFilling = false
        vm.fillDone()
    }

    private fun showGps(gps: GpsStatus) {
        val locating = gps == GpsStatus.Locating
        binding.btnLocate.isEnabled = !locating
        binding.gpsProgress.isVisible = locating

        val (text, isProblem) = when (gps) {
            GpsStatus.Idle -> null to false
            GpsStatus.Locating -> getString(R.string.apiary_form_locating) to false
            is GpsStatus.Found -> {
                val accuracy = gps.fix.roundedAccuracyMeters
                when {
                    gps.isApproximate && accuracy != null -> getString(R.string.apiary_form_accuracy_approximate, accuracy) to true
                    accuracy == null -> getString(R.string.apiary_form_accuracy_unknown) to true
                    gps.fix.isAccurate -> getString(R.string.apiary_form_accuracy, accuracy) to false
                    else -> getString(R.string.apiary_form_accuracy_weak, accuracy) to true
                }
            }
            is GpsStatus.Failed -> getString(gps.message) to true
        }
        binding.tvGps.isVisible = text != null
        binding.tvGps.text = text
        binding.tvGps.setTextColor(getColor(if (isProblem) R.color.status_danger else R.color.medium))
    }

    private fun showHasHives() {
        if (hasHivesDialog?.isShowing == true) return
        hasHivesDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.apiary_form_has_hives_title)
            .setMessage(R.string.apiary_form_has_hives_message)
            .setPositiveButton(R.string.ok, null)
            .setOnDismissListener { vm.hasHivesShown() }
            .show()
    }

    /** Pede confirmação, porque apagar não se pode desfazer. Com colmeias, explica logo porque não dá. */
    private fun confirmDelete() {
        if (vm.state.value.hasHives) {
            vm.delete()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.apiary_form_delete_title)
            .setMessage(R.string.apiary_form_delete_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.apiary_form_delete_confirm) { _, _ -> vm.delete() }
            .show()
    }

    private fun finishWith(resultCode: Int, apiary: Apiary?) {
        val data = apiary?.let {
            Intent().putExtra(EXTRA_SAVED_NAME, it.name).putExtra(EXTRA_SAVED_LABEL, it.label)
        }
        setResult(resultCode, data)
        finish()
    }

    /** Ao rodar o ecrã, fecha o diálogo sem o dar por visto: a Activity nova volta a mostrá-lo. */
    override fun onDestroy() {
        hasHivesDialog?.setOnDismissListener(null)
        hasHivesDialog?.dismiss()
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_apiary_form, menu)
        return true
    }

    /** Apagar só existe ao editar, depois de o apiário carregar. */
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
        private const val NO_ID = -1
        private const val EXTRA_SAVED_NAME = "saved_name"
        private const val EXTRA_SAVED_LABEL = "saved_label"

        /** O apiário foi apagado. */
        const val RESULT_DELETED = Activity.RESULT_FIRST_USER

        private val LOCATION_PERMISSIONS =
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

        /** Intent para criar um apiário novo ou, com [apiaryId], editar um que já existe. */
        fun intent(context: Context, apiaryId: Int? = null): Intent =
            Intent(context, ApiaryFormActivity::class.java).apply {
                if (apiaryId != null) putExtra(EXTRA_ID, apiaryId)
            }

        /** Nome gravado, no resultado [Activity.RESULT_OK]. */
        fun savedName(data: Intent?): String? = data?.getStringExtra(EXTRA_SAVED_NAME)

        /** Local gravado, no resultado [Activity.RESULT_OK]. */
        fun savedLabel(data: Intent?): String? = data?.getStringExtra(EXTRA_SAVED_LABEL)
    }
}
