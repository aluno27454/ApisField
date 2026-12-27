package pt.uptomar.dam2026.apisfield.ui.visits

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ActivityVisitFormBinding
import pt.uptomar.dam2026.apisfield.databinding.ItemPhotoThumbBinding
import pt.uptomar.dam2026.apisfield.domain.PhotoLimits
import pt.uptomar.dam2026.apisfield.domain.model.BroodLevel
import pt.uptomar.dam2026.apisfield.domain.model.Temperament
import pt.uptomar.dam2026.apisfield.domain.model.VisitPhoto
import pt.uptomar.dam2026.apisfield.ui.common.LocationAccess
import pt.uptomar.dam2026.apisfield.ui.common.LocationPermission
import pt.uptomar.dam2026.apisfield.ui.common.UiText
import pt.uptomar.dam2026.apisfield.ui.common.dateOnly
import pt.uptomar.dam2026.apisfield.ui.common.resolve
import pt.uptomar.dam2026.apisfield.ui.common.timeOnly
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.roundToInt

/**
 * Formulário para registar uma visita ([newVisit]) ou editar uma que já existe ([edit]).
 *
 * A lógica está no [VisitFormViewModel]; aqui desenha-se o estado e abrem-se as escolhas (apiário,
 * colmeia, dia e hora) e a câmara. Ao gravar, fecha e diz se a visita foi enviada ou ficou no telemóvel. Se
 * houver alterações por gravar, ou se a API tiver recusado a visita, sair pede confirmação.
 */
class VisitFormActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVisitFormBinding

    private val appContainer get() = (application as ApisFieldApp).container

    private val localId: Long? get() = intent.getLongExtra(EXTRA_LOCAL_ID, NO_LOCAL_ID).takeIf { it != NO_LOCAL_ID }

    private val vm: VisitFormViewModel by viewModels {
        viewModelFactory {
            initializer {
                val hiveId = intent.getIntExtra(EXTRA_HIVE_ID, NO_HIVE_ID).takeIf { it != NO_HIVE_ID }
                VisitFormViewModel(
                    localId,
                    hiveId,
                    appContainer.visitRepository,
                    appContainer.hiveRepository,
                    appContainer.apiaryRepository,
                    appContainer.locationProvider,
                    appContainer.photoStore,
                    createSavedStateHandle(),
                )
            }
        }
    }

    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** Só com a localização aproximada também se tenta: o ViewModel vê se a precisão chega. */
    private val permission = LocationPermission(this) {
        if (it == LocationAccess.DENIED) vm.locationDenied() else vm.locate()
    }

    /** Abre a app da câmara do telemóvel. Diz se a fotografia foi tirada; o ficheiro é o que se lhe deu. */
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { vm.photoTaken(it) }

    /** Fotografias que estão desenhadas, para só as desenhar outra vez quando mudam. */
    private var shownPhotos: List<VisitPhoto>? = null

    /**
     * Enquanto se põem os botões e o interruptor iguais ao estado, os listeners não avisam o
     * ViewModel: não foi o utilizador que os mudou.
     */
    private var isShowing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityVisitFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setTitle(if (localId == null) R.string.visit_form_new_title else R.string.visit_form_edit_title)

        binding.btnLocate.setOnClickListener { permission.ask() }
        binding.btnApiary.setOnClickListener { chooseApiary() }
        binding.btnHive.setOnClickListener { chooseHive() }
        binding.btnDate.setOnClickListener { pickDate() }
        binding.btnTime.setOnClickListener { pickTime() }
        binding.groupBrood.addOnButtonCheckedListener { _, id, checked ->
            if (checked && !isShowing) broodOf(id)?.let(vm::selectBrood)
        }
        binding.groupTemperament.addOnButtonCheckedListener { _, id, checked ->
            if (checked && !isShowing) temperamentOf(id)?.let(vm::selectTemperament)
        }
        binding.switchQueen.setOnCheckedChangeListener { _, checked -> if (!isShowing) vm.queenSeenChanged(checked) }
        clearErrorOnTyping(binding.etTreatment, VisitField.TREATMENT)
        clearErrorOnTyping(binding.etNotes, VisitField.NOTES)
        binding.btnPhoto.setOnClickListener { openCamera() }
        binding.btnSave.setOnClickListener {
            vm.save(binding.etTreatment.text.toString(), binding.etNotes.text.toString())
            scrollToFirstError()
        }
        onBackPressedDispatcher.addCallback(this) { leave() }

        // Ao rodar o ecrã, o seletor de dia ou de hora volta sozinho, mas sem o que fazer ao escolher.
        (supportFragmentManager.findFragmentByTag(DATE_PICKER) as? MaterialDatePicker<*>)?.let(::onDatePicked)
        (supportFragmentManager.findFragmentByTag(TIME_PICKER) as? MaterialTimePicker)?.let(::onTimePicked)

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

    private fun show(state: VisitFormUiState) {
        isShowing = true
        binding.loadProgress.isVisible = state.isLoading
        binding.scroll.isVisible = !state.isLoading && !state.notFound
        binding.message.root.isVisible = state.notFound
        if (state.notFound) {
            binding.message.tvMessageTitle.setText(R.string.visit_form_not_found_title)
            binding.message.tvMessageText.setText(R.string.visit_form_not_found_text)
            binding.message.btnRetry.isVisible = false
        }

        state.fill?.let {
            binding.etTreatment.setText(it.treatment)
            binding.etNotes.setText(it.notes)
            vm.fillDone()
        }

        showPlace(state)
        showWhere(state)
        binding.btnDate.text = dateOnly(state.date, zone)
        binding.btnDate.contentDescription = getString(R.string.visit_form_date_description, binding.btnDate.text)
        binding.btnTime.text = timeOnly(state.date, zone)
        binding.btnTime.contentDescription = getString(R.string.visit_form_time_description, binding.btnTime.text)

        check(binding.groupBrood, state.broodLevel?.let(::idOf))
        check(binding.groupTemperament, state.temperament?.let(::idOf))
        binding.switchQueen.isChecked = state.queenSeen

        showError(binding.tvApiaryError, state.errors[VisitField.APIARY])
        showError(binding.tvHiveError, state.errors[VisitField.HIVE])
        showError(binding.tvDateError, state.errors[VisitField.DATE])
        showError(binding.tvBroodError, state.errors[VisitField.BROOD])
        showError(binding.tvTemperamentError, state.errors[VisitField.TEMPERAMENT])
        binding.tilTreatment.error = state.errors[VisitField.TREATMENT]?.resolve(this)
        binding.tilNotes.error = state.errors[VisitField.NOTES]?.resolve(this)
        showPhotos(state)
        showError(binding.tvMessage, state.message)

        binding.btnSave.isEnabled = !state.isSubmitting && !state.isAddingPhoto
        binding.submitProgress.isVisible = state.isSubmitting
        isShowing = false

        state.done?.let {
            Toast.makeText(this, it.message, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    /** Onde o apicultor está. O botão para pedir a localização só aparece se ainda não se souber. */
    private fun showPlace(state: VisitFormUiState) {
        val place = state.place
        val text = when (place) {
            null, VisitPlace.NoPermission -> null
            VisitPlace.Locating -> getString(R.string.location_locating)
            is VisitPlace.Found -> {
                val message = when {
                    place.isHere -> R.string.visit_form_here
                    state.apiary == null -> R.string.visit_form_far_choose
                    else -> R.string.visit_form_far
                }
                getString(message, distance(place.meters), place.name)
            }
            is VisitPlace.Imprecise ->
                if (place.accuracyMeters == null) getString(R.string.visit_form_gps_unknown_accuracy)
                else getString(R.string.visit_form_gps_imprecise, place.accuracyMeters)
            is VisitPlace.Failed -> getString(place.message)
        }
        binding.tvPlace.isVisible = text != null
        binding.tvPlace.text = text
        binding.placeProgress.isVisible = place == VisitPlace.Locating
        binding.btnLocate.isVisible =
            place != null && place != VisitPlace.Locating && !(place is VisitPlace.Found && place.isHere)
        binding.btnLocate.isEnabled = !state.isSubmitting
    }

    /** "23 m" ou, a partir de 1 km, "1,2 km". Nunca é 0 m, que daria a ideia de que o GPS é exato. */
    private fun distance(meters: Double): String {
        val rounded = meters.roundToInt().coerceAtLeast(1)
        return if (rounded < 1000) getString(R.string.distance_meters, rounded)
        else getString(R.string.distance_kilometers, meters / 1000)
    }

    /** Apiário e colmeia. Numa visita a editar não se mudam, e o texto por baixo explica porquê. */
    private fun showWhere(state: VisitFormUiState) {
        val canChoose = !state.isEditing && !state.noHives
        val apiary = state.apiary?.name ?: getString(R.string.visit_form_choose_apiary)
        val hive = state.hive?.name ?: getString(R.string.visit_form_choose_hive)
        binding.btnApiary.text = apiary
        binding.btnHive.text = hive
        binding.btnApiary.contentDescription = getString(R.string.filter_description, getString(R.string.filter_apiary), apiary)
        binding.btnHive.contentDescription = getString(R.string.filter_description, getString(R.string.filter_hive), hive)
        binding.btnApiary.isEnabled = canChoose
        binding.btnHive.isEnabled = canChoose
        // Ao editar, a colmeia pode já não estar no telemóvel: nesse caso, nem se sabe o apiário.
        binding.btnApiary.isVisible = !state.isEditing || state.apiary != null

        val note = when {
            state.isEditing -> R.string.visit_form_hive_fixed
            state.noHives -> R.string.visit_form_no_hives
            else -> null
        }
        binding.tvHiveNote.isVisible = note != null
        note?.let(binding.tvHiveNote::setText)
    }

    /** Miniaturas das fotografias, com o botão de remover, e quantas ainda se podem tirar. */
    private fun showPhotos(state: VisitFormUiState) {
        binding.btnPhoto.isEnabled = state.canAddPhoto
        binding.photoProgress.isVisible = state.isAddingPhoto
        binding.tvPhotoCount.text = getString(R.string.visit_form_photo_count, state.photos.size, PhotoLimits.MAX_PER_VISIT)
        showError(binding.tvPhotoError, state.errors[VisitField.PHOTOS])
        binding.scrollPhotos.isVisible = state.photos.isNotEmpty()

        if (state.photos == shownPhotos) return
        shownPhotos = state.photos
        binding.photos.removeAllViews()
        state.photos.forEachIndexed { index, photo ->
            val item = ItemPhotoThumbBinding.inflate(layoutInflater, binding.photos, true)
            item.ivPhoto.showPhoto(photo)
            item.ivPhoto.contentDescription = getString(R.string.visit_photo_description, index + 1, state.photos.size)
            item.btnRemove.contentDescription = getString(R.string.visit_form_photo_remove, index + 1)
            item.btnRemove.setOnClickListener { confirmRemove(photo) }
        }
    }

    private fun confirmRemove(photo: VisitPhoto) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.visit_form_photo_remove_title)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.visit_form_photo_remove_confirm) { _, _ -> vm.removePhoto(photo) }
            .show()
    }

    /**
     * Abre a câmara para uma fotografia nova. Não há permissão para pedir: quem usa a câmara é a app
     * dela, que recebe acesso só ao ficheiro onde escreve.
     */
    private fun openCamera() {
        val file = vm.newPhoto() ?: return
        try {
            takePhoto.launch(FileProvider.getUriForFile(this, "$packageName.fotos", file))
        } catch (e: ActivityNotFoundException) {
            vm.photoTaken(false)
            Snackbar.make(binding.root, R.string.visit_form_no_camera, Snackbar.LENGTH_LONG).show()
        }
    }

    /**
     * O botão de gravar fica no fim: se houver erros, o ecrã desliza até ao primeiro, para não
     * ficar escondido lá em cima.
     */
    private fun scrollToFirstError() {
        val errors = vm.state.value.errors
        val first = VisitField.entries.firstOrNull { it in errors } ?: return
        val anchor = when (first) {
            VisitField.APIARY -> binding.btnApiary
            VisitField.HIVE -> binding.btnHive
            VisitField.DATE -> binding.btnDate
            VisitField.BROOD -> binding.groupBrood
            VisitField.TEMPERAMENT -> binding.groupTemperament
            VisitField.TREATMENT -> binding.tilTreatment
            VisitField.NOTES -> binding.tilNotes
            VisitField.PHOTOS -> binding.btnPhoto
        }
        // O botão da data está dentro de uma linha: conta-se a posição dessa linha.
        val top = if (first == VisitField.DATE) (anchor.parent as View).top else anchor.top
        // Deixa à vista, por cima, o título da secção (cerca de 48 dp).
        val margin = (48 * resources.displayMetrics.density).toInt()
        binding.scroll.smoothScrollTo(0, (top - margin).coerceAtLeast(0))
    }

    private fun showError(view: TextView, error: UiText?) {
        view.isVisible = error != null
        view.text = error?.resolve(this)
    }

    /** Marca o botão [id] do grupo, ou nenhum. */
    private fun check(group: MaterialButtonToggleGroup, id: Int?) {
        if (group.checkedButtonId == (id ?: View.NO_ID)) return
        if (id == null) group.clearChecked() else group.check(id)
    }

    private fun clearErrorOnTyping(input: TextInputEditText, field: VisitField) {
        input.doAfterTextChanged { if (input.hasFocus()) vm.clearError(field) }
    }

    private fun chooseApiary() {
        val state = vm.state.value
        choose(R.string.filter_apiary, state.apiaries, state.apiary, vm::selectApiary)
    }

    /** Sem apiário escolhido, escolhe-se primeiro o apiário. */
    private fun chooseHive() {
        val state = vm.state.value
        if (state.apiary == null) chooseApiary()
        else choose(R.string.filter_hive, state.hives, state.hive, vm::selectHive)
    }

    /** Diálogo para escolher uma das [options]. */
    private fun choose(@StringRes title: Int, options: List<FilterOption>, selected: FilterOption?, onChosen: (FilterOption) -> Unit) {
        val checked = options.indexOfFirst { it.id == selected?.id }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setSingleChoiceItems(options.map { it.name }.toTypedArray(), checked) { dialog, which ->
                onChosen(options[which])
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Calendário, só com dias até hoje. O MaterialDatePicker trabalha com a meia-noite UTC do dia. */
    private fun pickDate() {
        if (supportFragmentManager.findFragmentByTag(DATE_PICKER) != null) return
        val day = vm.state.value.date.atZone(zone).toLocalDate()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.visit_form_pick_date)
            .setSelection(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            .setCalendarConstraints(CalendarConstraints.Builder().setValidator(DateValidatorPointBackward.now()).build())
            .build()
        onDatePicked(picker)
        picker.show(supportFragmentManager, DATE_PICKER)
    }

    private fun onDatePicked(picker: MaterialDatePicker<*>) {
        picker.addOnPositiveButtonClickListener { selection ->
            val millis = selection as? Long ?: return@addOnPositiveButtonClickListener
            vm.dateChosen(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
        }
    }

    private fun pickTime() {
        if (supportFragmentManager.findFragmentByTag(TIME_PICKER) != null) return
        val time = vm.state.value.date.atZone(zone)
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(time.hour)
            .setMinute(time.minute)
            .setTitleText(R.string.visit_form_pick_time)
            .build()
        onTimePicked(picker)
        picker.show(supportFragmentManager, TIME_PICKER)
    }

    private fun onTimePicked(picker: MaterialTimePicker) {
        picker.addOnPositiveButtonClickListener { vm.timeChosen(picker.hour, picker.minute) }
    }

    /**
     * Sair: se houver alterações por gravar, pergunta primeiro. Se a API recusou a visita, pergunta
     * sempre e diz que ela ficou no telemóvel com erro.
     */
    private fun leave() {
        val state = vm.state.value
        val text = binding.etTreatment.text.toString() to binding.etNotes.text.toString()
        val shouldAsk = vm.wasRejected || vm.hasChanges(text.first, text.second)
        if (state.isLoading || state.notFound || state.isSubmitting || !shouldAsk) {
            finish()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(if (vm.wasRejected) R.string.visit_form_rejected_title else R.string.visit_form_discard_title)
            .setMessage(if (vm.wasRejected) R.string.visit_form_rejected_message else R.string.visit_form_discard_message)
            .setNegativeButton(R.string.visit_form_keep_editing, null)
            .setPositiveButton(R.string.visit_form_discard) { _, _ -> finish() }
            .show()
    }

    /** A seta da toolbar sai como o botão "voltar". */
    override fun onSupportNavigateUp(): Boolean {
        leave()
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

    private fun idOf(level: BroodLevel) = when (level) {
        BroodLevel.FRACA -> R.id.btnBroodWeak
        BroodLevel.MEDIA -> R.id.btnBroodMedium
        BroodLevel.FORTE -> R.id.btnBroodStrong
    }

    private fun broodOf(id: Int) = BroodLevel.entries.find { idOf(it) == id }

    private fun idOf(temperament: Temperament) = when (temperament) {
        Temperament.CALMA -> R.id.btnCalm
        Temperament.NERVOSA -> R.id.btnNervous
        Temperament.AGRESSIVA -> R.id.btnAggressive
    }

    private fun temperamentOf(id: Int) = Temperament.entries.find { idOf(it) == id }

    companion object {
        private const val EXTRA_LOCAL_ID = "localId"
        private const val EXTRA_HIVE_ID = "hiveId"
        private const val NO_LOCAL_ID = -1L
        private const val NO_HIVE_ID = -1
        private const val DATE_PICKER = "datePicker"
        private const val TIME_PICKER = "timePicker"

        /** Intent para registar uma visita nova, já com a colmeia [hiveId] escolhida, se houver. */
        fun newVisit(context: Context, hiveId: Int? = null): Intent =
            Intent(context, VisitFormActivity::class.java).apply {
                if (hiveId != null) putExtra(EXTRA_HIVE_ID, hiveId)
            }

        /** Intent para editar a visita com o id [localId] no telemóvel. */
        fun edit(context: Context, localId: Long): Intent =
            Intent(context, VisitFormActivity::class.java).putExtra(EXTRA_LOCAL_ID, localId)
    }
}
