package pt.uptomar.dam2026.apisfield.ui.visits

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.data.photos.PhotoStore
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepository
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.data.repository.SaveResult
import pt.uptomar.dam2026.apisfield.data.repository.VisitRepository
import pt.uptomar.dam2026.apisfield.domain.Geo
import pt.uptomar.dam2026.apisfield.domain.GeoPoint
import pt.uptomar.dam2026.apisfield.domain.PhotoLimits
import pt.uptomar.dam2026.apisfield.domain.Validators
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.domain.model.BroodLevel
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.Temperament
import pt.uptomar.dam2026.apisfield.domain.model.VisitInput
import pt.uptomar.dam2026.apisfield.domain.model.VisitPhoto
import pt.uptomar.dam2026.apisfield.sensors.LocationOutcome
import pt.uptomar.dam2026.apisfield.sensors.LocationProvider
import pt.uptomar.dam2026.apisfield.ui.common.UiText
import pt.uptomar.dam2026.apisfield.ui.common.text
import java.io.File
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Campos do formulário da visita. */
enum class VisitField { APIARY, HIVE, DATE, BROOD, TEMPERAMENT, TREATMENT, NOTES, PHOTOS }

/**
 * Texto a escrever nos campos uma única vez, ao abrir uma visita para editar. Depois de escrever, a
 * Activity chama [VisitFormViewModel.fillDone]; ao rodar o ecrã, os campos guardam o texto sozinhos.
 */
data class VisitFill(val treatment: String, val notes: String)

/** A visita ficou gravada; a Activity fecha e mostra [message]. */
data class VisitFormDone(@param:StringRes val message: Int)

/** O que se sabe sobre onde o apicultor está, ao registar uma visita. */
sealed interface VisitPlace {
    /** Falta a permissão de localização, e ainda não se pediu: só aparece o botão. */
    data object NoPermission : VisitPlace
    data object Locating : VisitPlace

    /** Está a [meters] metros do apiário [name], o mais próximo. [isHere] diz se está mesmo nele. */
    data class Found(val apiaryId: Int, val name: String, val meters: Double, val isHere: Boolean) : VisitPlace

    /** A posição pode estar a mais de 100 m da verdadeira. [accuracyMeters] é null se não se souber. */
    data class Imprecise(val accuracyMeters: Int?) : VisitPlace

    /** Não deu: [message] explica porquê. O apiário escolhe-se à mão. */
    data class Failed(@param:StringRes val message: Int) : VisitPlace
}

/**
 * Estado do formulário da visita.
 *
 * O texto do tratamento e das notas não está aqui: fica nos próprios campos e só chega ao
 * ViewModel ao gravar. As escolhas (colmeia, data, criação...) estão aqui, para sobreviverem à
 * rotação do ecrã.
 *
 * @property isEditing a editar uma visita que já existe. A colmeia não se muda: a API não deixa.
 * @property notFound a visita a editar já não existe (foi apagada entretanto).
 * @property noHives não há colmeias guardadas no telemóvel, nem rede para as pedir.
 * @property apiaries apiários que têm colmeias; [hives] são as do [apiary] escolhido.
 * @property place onde o apicultor está; null ao editar, ou sem apiários para comparar.
 * @property date dia e hora da visita, ao minuto.
 * @property photos fotografias da visita, já gravadas ou acabadas de tirar.
 * @property isAddingPhoto está a reduzir a fotografia que se acabou de tirar.
 * @property message erro geral, mostrado por baixo do botão.
 */
data class VisitFormUiState(
    val isEditing: Boolean = false,
    val isLoading: Boolean = false,
    val notFound: Boolean = false,
    val noHives: Boolean = false,
    val apiaries: List<FilterOption> = emptyList(),
    val hives: List<FilterOption> = emptyList(),
    val apiary: FilterOption? = null,
    val hive: FilterOption? = null,
    val place: VisitPlace? = null,
    val date: Instant = Instant.EPOCH,
    val queenSeen: Boolean = false,
    val broodLevel: BroodLevel? = null,
    val temperament: Temperament? = null,
    val photos: List<VisitPhoto> = emptyList(),
    val isAddingPhoto: Boolean = false,
    val fill: VisitFill? = null,
    val errors: Map<VisitField, UiText> = emptyMap(),
    val isSubmitting: Boolean = false,
    val message: UiText? = null,
    val done: VisitFormDone? = null,
) {
    /** Dá para tirar outra fotografia? */
    val canAddPhoto get() = photos.size < PhotoLimits.MAX_PER_VISIT && !isAddingPhoto && !isSubmitting

    /** Mostrar "Usar a minha localização"? Só não faz falta quando já está escolhido o apiário onde está. */
    val canLocate get() = when (place) {
        null, VisitPlace.Locating -> false
        is VisitPlace.Found -> !place.isHere || place.apiaryId != apiary?.id
        else -> true
    }
}

/**
 * Registar uma visita nova ([localId] `null`) ou editar uma que já existe.
 *
 * Os apiários e as colmeias vêm dos que estão guardados no telemóvel, por isso o formulário funciona
 * sem rede. Ao abrir uma visita nova, pede-se a posição ao GPS: se houver um apiário a 100 m ou menos,
 * fica escolhido, e o apicultor só escolhe a colmeia ([locate]).
 *
 * Ao gravar, a visita fica primeiro no telemóvel e o repositório tenta enviá-la logo
 * ([VisitRepository.save]).
 *
 * Com a câmara aberta, o Android pode fechar a app para lhe dar memória. Por isso o que está no
 * formulário vai sendo guardado em [saved], e ao voltar está tudo como estava. (Os campos de texto
 * guardam-se sozinhos.)
 *
 * @param hiveId colmeia já escolhida numa visita nova (aberta a partir da colmeia ou da lista dela).
 * @param location GPS. Sem a permissão responde logo que não a tem; pedi-la é com a Activity.
 * @param photoStore ficheiros das fotografias.
 * @param now relógio; nos testes, uma hora fixa.
 * @param zone fuso horário em que se escolhem o dia e a hora.
 */
class VisitFormViewModel(
    private val localId: Long?,
    hiveId: Int?,
    private val visits: VisitRepository,
    private val hives: HiveRepository,
    private val apiaries: ApiaryRepository,
    private val location: LocationProvider,
    private val photoStore: PhotoStore,
    private val saved: SavedStateHandle,
    private val now: () -> Instant = Instant::now,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    private val _state = MutableStateFlow(
        VisitFormUiState(
            isEditing = localId != null,
            isLoading = localId != null,
            date = now().truncatedTo(ChronoUnit.MINUTES),
        ),
    )
    val state: StateFlow<VisitFormUiState> = _state.asStateFlow()

    /** Colmeias guardadas no telemóvel, de onde saem os apiários e as colmeias a escolher. */
    private var savedHives: List<Hive> = emptyList()

    /** Apiários guardados no telemóvel, para saber qual está mais perto. */
    private var savedApiaries: List<Apiary> = emptyList()

    /** Onde o telemóvel está, se o GPS o souber com precisão. Ver [visitLocation]. */
    private var here: GeoPoint? = null

    /** Falta escolher o apiário mais próximo de [here]? Só se faz uma vez por cada posição pedida. */
    private var chooseNearest = false

    /** Ao escolher o apiário mais próximo, trocar o que já estiver escolhido (ver [locate]). */
    private var replaceChoice = false

    /** Colmeia a escolher quando as colmeias chegarem (visita nova aberta a partir de uma colmeia). */
    private var pendingHiveId: Int? = hiveId

    /**
     * Id no telemóvel da visita depois de gravada pela primeira vez. Se a API a recusar, o
     * formulário fica aberto, e gravar outra vez altera essa mesma visita em vez de criar outra.
     */
    private var savedLocalId: Long? = localId

    /** O que estava no formulário ao abrir ou na última gravação, para saber se há alterações. */
    private var original = Snapshot(hiveId, _state.value.date, false, null, null, "", "", emptyList())

    /**
     * A última gravação foi recusada pela API: a visita está no telemóvel, marcada com erro. Ao sair
     * sem a corrigir, a Activity avisa disso, mesmo sem alterações por gravar.
     */
    var wasRejected = false
        private set

    init {
        val form = saved.get<SavedForm>(SAVED_FORM)
        if (form != null) {
            restore(form)
        } else {
            viewModelScope.launch { photoStore.deleteDrafts() }
            if (localId != null) viewModelScope.launch { load(localId) }
        }
        viewModelScope.launch { watchHives() }
        if (localId == null) {
            viewModelScope.launch { watchApiaries() }
            if (here == null) requestLocation(replace = false)
        }
        viewModelScope.launch { _state.collect(::remember) }
    }

    /** Guarda o que está no formulário, para o caso de o Android fechar a app (ver [SavedForm]). */
    private fun remember(state: VisitFormUiState) {
        if (state.isLoading || state.notFound) return
        saved[SAVED_FORM] = SavedForm(
            state.apiary,
            state.hive,
            state.date,
            state.queenSeen,
            state.broodLevel,
            state.temperament,
            state.photos,
            here,
            original,
            savedLocalId,
            wasRejected,
        )
    }

    /** Põe o formulário como estava quando o Android fechou a app. */
    private fun restore(form: SavedForm) {
        // Se a colmeia ainda estava por escolher (as colmeias não tinham chegado), escolhe-se agora.
        if (form.hive != null) pendingHiveId = null
        here = form.here
        original = form.original
        savedLocalId = form.localId
        wasRejected = form.wasRejected
        _state.update {
            it.copy(
                isLoading = false,
                apiary = form.apiary,
                hive = form.hive,
                date = form.date,
                queenSeen = form.queenSeen,
                broodLevel = form.broodLevel,
                temperament = form.temperament,
                photos = form.photos,
            )
        }
    }

    /**
     * Segue as colmeias guardadas. Se ainda não houver nenhuma (primeira vez na app, por exemplo),
     * pede-as à API uma vez.
     */
    private suspend fun watchHives() {
        if (hives.cachedHives.first().isEmpty()) {
            val result = hives.hives()
            if (result is ApiResult.Failure || (result as ApiResult.Success).data.isEmpty()) {
                _state.update { it.copy(noHives = !it.isEditing) }
            }
        }
        hives.cachedHives.collect { list ->
            savedHives = list
            if (list.isNotEmpty()) _state.update { it.copy(noHives = false) }
            showHives()
            showPlace()
        }
    }

    /** Segue os apiários guardados e, tal como as colmeias, pede-os à API se não houver nenhum. */
    private suspend fun watchApiaries() {
        if (apiaries.cachedApiaries.first().isEmpty()) apiaries.apiaries()
        apiaries.cachedApiaries.collect { list ->
            savedApiaries = list
            showPlace()
        }
    }

    /**
     * O utilizador tocou em "Usar a minha localização" (a Activity já tem a permissão): pede outra
     * vez a posição e escolhe o apiário onde está, mesmo que já houvesse outro escolhido.
     */
    fun locate() = requestLocation(replace = true)

    /** O utilizador recusou a permissão de localização. */
    fun locationDenied() = _state.update { it.copy(place = VisitPlace.Failed(R.string.visit_form_gps_denied)) }

    /**
     * Pede a posição ao GPS. Não se espera por ela: entretanto pode-se preencher e gravar a visita.
     *
     * @param replace trocar o apiário que já estiver escolhido. Ao abrir o formulário não se troca: a
     * escolha do utilizador vale mais do que o GPS.
     */
    private fun requestLocation(replace: Boolean) {
        if (_state.value.isEditing || _state.value.place == VisitPlace.Locating) return
        here = null
        _state.update { it.copy(place = VisitPlace.Locating) }
        viewModelScope.launch {
            val problem = when (val outcome = location.currentLocation()) {
                is LocationOutcome.Found -> {
                    val fix = outcome.fix
                    if (fix.accuracyMeters != null && fix.accuracyMeters <= Geo.MAX_HERE_METERS) {
                        here = GeoPoint(fix.latitude, fix.longitude)
                        null
                    } else {
                        VisitPlace.Imprecise(fix.roundedAccuracyMeters)
                    }
                }
                LocationOutcome.PermissionDenied -> VisitPlace.NoPermission
                LocationOutcome.LocationOff -> VisitPlace.Failed(R.string.visit_form_gps_off)
                LocationOutcome.Unavailable -> VisitPlace.Failed(R.string.visit_form_gps_unavailable)
            }
            chooseNearest = here != null
            replaceChoice = replace
            _state.update { it.copy(place = problem) }
            showPlace()
        }
    }

    /**
     * Mostra a que distância está o apiário mais próximo e, se o apicultor estiver nele, escolhe-o.
     * Só contam os que têm colmeias, porque sem colmeia não há visita. Se o GPS responder antes de os
     * apiários e as colmeias chegarem, fica para quando chegarem.
     */
    private fun showPlace() {
        val point = here ?: return
        val withHives = savedHives.map { it.apiaryId }.toSet()
        val nearest = Geo.nearestApiary(point, savedApiaries.filter { it.id in withHives }) ?: return

        if (chooseNearest) {
            chooseNearest = false
            val nothingChosen = _state.value.apiary == null && pendingHiveId == null
            if (nearest.isHere && (replaceChoice || nothingChosen)) {
                _state.value.apiaries.find { it.id == nearest.apiary.id }?.let(::selectApiary)
                // Se o apiário só tiver uma colmeia, ela fica escolhida sem o utilizador ter mexido em
                // nada: sair não deve perguntar pelas alterações.
                if (!replaceChoice) original = original.copy(hiveId = _state.value.hive?.id)
            }
        }
        _state.update { it.copy(place = VisitPlace.Found(nearest.apiary.id, nearest.apiary.name, nearest.distanceMeters, nearest.isHere)) }
    }

    private suspend fun load(localId: Long) {
        val visit = visits.visit(localId).first()
        if (visit == null) {
            _state.update { it.copy(isLoading = false, notFound = true) }
            return
        }
        pendingHiveId = visit.hiveId
        original = Snapshot(
            visit.hiveId,
            visit.date,
            visit.queenSeen,
            visit.broodLevel,
            visit.temperament,
            visit.treatment.orEmpty(),
            visit.notes.orEmpty(),
            visit.photos,
        )
        _state.update {
            it.copy(
                isLoading = false,
                hive = FilterOption(visit.hiveId, visit.hiveName),
                date = visit.date,
                queenSeen = visit.queenSeen,
                broodLevel = visit.broodLevel,
                temperament = visit.temperament,
                photos = visit.photos,
                fill = VisitFill(visit.treatment.orEmpty(), visit.notes.orEmpty()),
            )
        }
        showHives()
    }

    /** Atualiza os apiários e as colmeias a escolher, e escolhe a colmeia que estava pendente. */
    private fun showHives() {
        val apiaries = savedHives
            .distinctBy { it.apiaryId }
            .map { FilterOption(it.apiaryId, it.apiaryName) }
            .sortedBy { it.name }
        _state.update { it.copy(apiaries = apiaries) }

        val pending = pendingHiveId?.let { id -> savedHives.find { it.id == id } }
        if (pending != null && !_state.value.isLoading) {
            pendingHiveId = null
            _state.update {
                it.copy(
                    apiary = FilterOption(pending.apiaryId, pending.apiaryName),
                    hive = it.hive ?: FilterOption(pending.id, pending.name),
                )
            }
        }
        _state.update { it.copy(hives = hivesOf(it.apiary)) }
    }

    private fun hivesOf(apiary: FilterOption?): List<FilterOption> =
        if (apiary == null) emptyList()
        else savedHives.filter { it.apiaryId == apiary.id }.map { FilterOption(it.id, it.name) }

    /** Escolhe o apiário. A colmeia de outro apiário sai; se o apiário só tiver uma, fica escolhida. */
    fun selectApiary(apiary: FilterOption) {
        if (_state.value.isEditing) return
        val hives = hivesOf(apiary)
        _state.update {
            val hive = it.hive?.takeIf { h -> hives.any { o -> o.id == h.id } } ?: hives.singleOrNull()
            val errors = it.errors - VisitField.APIARY
            it.copy(
                apiary = apiary,
                hives = hives,
                hive = hive,
                errors = if (hive != null) errors - VisitField.HIVE else errors,
            )
        }
    }

    fun selectHive(hive: FilterOption) {
        if (_state.value.isEditing) return
        _state.update { it.copy(hive = hive, errors = it.errors - VisitField.HIVE) }
    }

    /** Muda o dia da visita, mantendo a hora. */
    fun dateChosen(day: LocalDate) = _state.update {
        val time = it.date.atZone(zone).toLocalTime()
        it.copy(date = day.atTime(time).atZone(zone).toInstant(), errors = it.errors - VisitField.DATE)
    }

    /** Muda a hora da visita, mantendo o dia. */
    fun timeChosen(hour: Int, minute: Int) = _state.update {
        val day = it.date.atZone(zone).toLocalDate()
        it.copy(date = day.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant(), errors = it.errors - VisitField.DATE)
    }

    fun queenSeenChanged(seen: Boolean) = _state.update { it.copy(queenSeen = seen) }

    fun selectBrood(level: BroodLevel) = _state.update { it.copy(broodLevel = level, errors = it.errors - VisitField.BROOD) }

    fun selectTemperament(temperament: Temperament) =
        _state.update { it.copy(temperament = temperament, errors = it.errors - VisitField.TEMPERAMENT) }

    // ---- Fotografias ----

    /**
     * Ficheiro onde a câmara vai escrever a próxima fotografia, ou null se já não cabe mais nenhuma.
     * Quando a câmara fechar, chama-se [photoTaken].
     */
    fun newPhoto(): File? {
        if (!_state.value.canAddPhoto) return null
        return photoStore.newDraft().also { saved[CAMERA_FILE] = it.path }
    }

    /** A câmara fechou. Com [taken] a true, a fotografia está no ficheiro que [newPhoto] deu. */
    fun photoTaken(taken: Boolean) {
        val file = saved.remove<String>(CAMERA_FILE)?.let(::File) ?: return
        if (!taken) {
            file.delete()
            return
        }
        _state.update { it.copy(isAddingPhoto = true, errors = it.errors - VisitField.PHOTOS) }
        viewModelScope.launch {
            val reduced = photoStore.reduceDraft(file)
            _state.update {
                if (reduced == null) {
                    val error = UiText.Resource(R.string.visit_form_photo_failed)
                    it.copy(isAddingPhoto = false, errors = it.errors + (VisitField.PHOTOS to error))
                } else {
                    it.copy(isAddingPhoto = false, photos = it.photos + VisitPhoto(null, reduced.path, null))
                }
            }
        }
    }

    /** Tira a fotografia da visita. Uma que já estava gravada só é apagada ao gravar o formulário. */
    fun removePhoto(photo: VisitPhoto) {
        if (_state.value.isSubmitting) return
        if (photo.id == null) photo.filePath?.let { File(it).delete() }
        _state.update { it.copy(photos = it.photos - photo, errors = it.errors - VisitField.PHOTOS) }
    }

    fun clearError(field: VisitField) = _state.update { it.copy(errors = it.errors - field) }

    /** Os campos de texto já foram escritos. */
    fun fillDone() = _state.update { it.copy(fill = null) }

    /** Há alguma coisa diferente do que estava ao abrir (ou do que já se gravou)? */
    fun hasChanges(treatment: String, notes: String): Boolean = snapshot(treatment, notes) != original

    /**
     * A posição a gravar com a visita: só se o apicultor estiver no apiário escolhido. Quem regista a
     * visita mais tarde, em casa, não deixa lá a posição de casa.
     */
    private fun visitLocation(chosen: FilterOption?): GeoPoint? {
        val apiary = savedApiaries.find { it.id == chosen?.id } ?: return null
        return here?.takeIf { Geo.isAt(it, apiary) }
    }

    /** Valida o formulário e, se estiver bem, grava a visita. */
    fun save(treatment: String, notes: String) {
        val state = _state.value
        if (state.isSubmitting || state.isAddingPhoto || state.isLoading || state.notFound) return

        val choose = UiText.Resource(R.string.visit_form_choose)
        val errors = buildMap {
            if (state.apiary == null && !state.isEditing) put(VisitField.APIARY, choose)
            if (state.hive == null) put(VisitField.HIVE, choose)
            Validators.visitDate(state.date, now())?.let { put(VisitField.DATE, it.text()) }
            if (state.broodLevel == null) put(VisitField.BROOD, choose)
            if (state.temperament == null) put(VisitField.TEMPERAMENT, choose)
            Validators.treatment(treatment)?.let { put(VisitField.TREATMENT, it.text()) }
            Validators.notes(notes)?.let { put(VisitField.NOTES, it.text()) }
        }
        if (errors.isNotEmpty() || state.hive == null || state.broodLevel == null || state.temperament == null) {
            _state.update { it.copy(errors = errors, message = null) }
            return
        }

        val input = VisitInput(
            hiveId = state.hive.id,
            hiveName = state.hive.name,
            date = state.date,
            queenSeen = state.queenSeen,
            broodLevel = state.broodLevel,
            temperament = state.temperament,
            treatment = treatment.trim().ifEmpty { null },
            notes = notes.trim().ifEmpty { null },
            location = visitLocation(state.apiary),
            photos = state.photos,
        )
        val saving = snapshot(treatment, notes)
        _state.update { it.copy(errors = emptyMap(), message = null, isSubmitting = true) }
        viewModelScope.launch {
            val result = visits.save(savedLocalId, input)
            savedLocalId = result.localId
            wasRejected = result is SaveResult.Rejected
            // Se o formulário ficar aberto, as fotografias já são as gravadas: gravar outra vez não as repete.
            val photos = visits.visit(result.localId).first()?.photos ?: state.photos
            original = saving.copy(photos = photos)
            _state.update { it.copy(isSubmitting = false, photos = photos).after(result) }
        }
    }

    private fun VisitFormUiState.after(result: SaveResult): VisitFormUiState = when (result) {
        is SaveResult.Sent -> copy(done = VisitFormDone(R.string.visit_form_sent))
        is SaveResult.Pending -> copy(done = VisitFormDone(R.string.visit_form_pending))
        is SaveResult.Rejected -> when (val error = result.error) {
            // A API diz o que está mal: o formulário fica aberto para corrigir.
            is ApiError.Validation -> copy(errors = error.byField(), message = UiText.Resource(error.message()))
            else -> copy(done = VisitFormDone(R.string.visit_form_rejected))
        }
    }

    /** Erros por campo de um 400 da API, com os nomes do contrato. Mostra-se a primeira mensagem de cada. */
    private fun ApiError.Validation.byField(): Map<VisitField, UiText> = buildMap {
        val fields = mapOf(
            "date" to VisitField.DATE,
            "broodLevel" to VisitField.BROOD,
            "temperament" to VisitField.TEMPERAMENT,
            "treatment" to VisitField.TREATMENT,
            "notes" to VisitField.NOTES,
            "photo" to VisitField.PHOTOS,
        )
        for ((apiName, messages) in errors) {
            val field = fields[apiName] ?: continue
            messages.firstOrNull()?.let { put(field, UiText.Literal(it)) }
        }
    }

    private fun snapshot(treatment: String, notes: String) = with(_state.value) {
        Snapshot(hive?.id, date, queenSeen, broodLevel, temperament, treatment.trim(), notes.trim(), photos)
    }

    /** Tudo o que o formulário grava, para comparar. */
    private data class Snapshot(
        val hiveId: Int?,
        val date: Instant,
        val queenSeen: Boolean,
        val broodLevel: BroodLevel?,
        val temperament: Temperament?,
        val treatment: String,
        val notes: String,
        val photos: List<VisitPhoto>,
    ) : Serializable

    /**
     * O formulário tal como está, exceto os textos, para o repor se o Android fechar a app. É
     * [Serializable] para o [SavedStateHandle] o conseguir guardar.
     */
    private data class SavedForm(
        val apiary: FilterOption?,
        val hive: FilterOption?,
        val date: Instant,
        val queenSeen: Boolean,
        val broodLevel: BroodLevel?,
        val temperament: Temperament?,
        val photos: List<VisitPhoto>,
        val here: GeoPoint?,
        val original: Snapshot,
        val localId: Long?,
        val wasRejected: Boolean,
    ) : Serializable

    private companion object {
        const val SAVED_FORM = "form"
        const val CAMERA_FILE = "cameraFile"
    }
}
