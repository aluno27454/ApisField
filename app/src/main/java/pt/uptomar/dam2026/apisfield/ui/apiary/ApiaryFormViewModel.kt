package pt.uptomar.dam2026.apisfield.ui.apiary

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepository
import pt.uptomar.dam2026.apisfield.domain.Coordinates
import pt.uptomar.dam2026.apisfield.domain.Validators
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.domain.model.ApiaryInput
import pt.uptomar.dam2026.apisfield.sensors.GpsFix
import pt.uptomar.dam2026.apisfield.sensors.LocationOutcome
import pt.uptomar.dam2026.apisfield.sensors.LocationProvider
import pt.uptomar.dam2026.apisfield.ui.common.UiText
import pt.uptomar.dam2026.apisfield.ui.common.text

/** Campos do formulário do apiário. */
enum class ApiaryField { NAME, LABEL, LATITUDE, LONGITUDE }

/**
 * Texto a escrever nos campos, uma única vez: ao abrir para editar (todos) ou quando o GPS responde
 * (só as coordenadas). Os campos a `null` ficam como estão. Depois de escrever, a Activity chama
 * [ApiaryFormViewModel.fillDone]; ao rodar o ecrã, os campos guardam o texto sozinhos.
 */
data class ApiaryFill(
    val name: String? = null,
    val label: String? = null,
    val latitude: String? = null,
    val longitude: String? = null,
)

/** O que se passa com o botão "Usar a minha localização". */
sealed interface GpsStatus {
    data object Idle : GpsStatus
    data object Locating : GpsStatus

    /**
     * O GPS respondeu; mostra-se a precisão e, se for fraca, um aviso.
     *
     * @property isApproximate a app só tem a localização aproximada: a precisão fica perto dos 2 km
     * por muito que se tente, por isso o aviso explica como dar a exata.
     */
    data class Found(val fix: GpsFix, val isApproximate: Boolean = false) : GpsStatus

    /** Não deu: [message] explica porquê e lembra que as coordenadas podem ser escritas à mão. */
    data class Failed(@param:StringRes val message: Int) : GpsStatus
}

/** O formulário terminou: a Activity fecha e o ecrã anterior atualiza-se. */
sealed interface FormDone {
    data class Saved(val apiary: Apiary) : FormDone
    data object Deleted : FormDone
}

/**
 * Estado do formulário do apiário.
 *
 * @property isEditing a editar um apiário que já existe (senão, a criar um novo).
 * @property isLoading a pedir o apiário a editar.
 * @property loadError o apiário a editar não carregou; o formulário fica escondido até tentar outra vez.
 * @property errors mensagem de cada campo com erro.
 * @property isSubmitting a gravar ou a apagar: os botões ficam desativados.
 * @property message erro geral, mostrado uma vez.
 * @property hasHives o apiário a editar tem colmeias: apagar mostra logo a explicação, sem pedir confirmação.
 * @property showHasHives mostrar a explicação de que o apiário tem colmeias e não pode ser apagado.
 */
data class ApiaryFormUiState(
    val isEditing: Boolean = false,
    val isLoading: Boolean = false,
    @param:StringRes val loadError: Int? = null,
    val fill: ApiaryFill? = null,
    val errors: Map<ApiaryField, UiText> = emptyMap(),
    val isSubmitting: Boolean = false,
    val message: UiText? = null,
    val gps: GpsStatus = GpsStatus.Idle,
    val hasHives: Boolean = false,
    val showHasHives: Boolean = false,
    val done: FormDone? = null,
)

/**
 * Criar ([apiaryId] `null`) ou editar um apiário, com a localização dada pelo GPS ou escrita à mão.
 *
 * O ViewModel não pede a permissão de localização: isso precisa de uma Activity. A Activity pede-a
 * e, conforme a resposta, chama [locate] ou [permissionDenied].
 */
class ApiaryFormViewModel(
    private val apiaryId: Int?,
    private val apiaries: ApiaryRepository,
    private val location: LocationProvider,
) : ViewModel() {

    private val _state = MutableStateFlow(ApiaryFormUiState(isEditing = apiaryId != null))
    val state: StateFlow<ApiaryFormUiState> = _state.asStateFlow()

    /** O apiário como estava ao abrir; serve para saber se tem colmeias antes de o apagar. */
    private var original: Apiary? = null

    init {
        if (apiaryId != null) load(apiaryId)
    }

    /** Volta a pedir o apiário a editar, depois de um erro. */
    fun retryLoad() {
        if (apiaryId != null && !_state.value.isLoading) load(apiaryId)
    }

    private fun load(id: Int) {
        _state.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            when (val result = apiaries.apiary(id)) {
                is ApiResult.Success -> {
                    val apiary = result.data
                    original = apiary
                    _state.update {
                        it.copy(
                            isLoading = false,
                            hasHives = apiary.hiveCount > 0,
                            fill = ApiaryFill(
                                name = apiary.name,
                                label = apiary.label,
                                latitude = Coordinates.format(apiary.latitude),
                                longitude = Coordinates.format(apiary.longitude),
                            ),
                        )
                    }
                }
                is ApiResult.Failure -> _state.update { it.copy(isLoading = false, loadError = result.error.message()) }
            }
        }
    }

    /** Os campos já foram escritos. */
    fun fillDone() = _state.update { it.copy(fill = null) }

    /** Valida os campos e, se estiverem bem, cria ou altera o apiário. */
    fun save(name: String, label: String, latitude: String, longitude: String) {
        if (_state.value.isSubmitting) return

        val errors = buildMap {
            Validators.name(name)?.let { put(ApiaryField.NAME, it.text()) }
            Validators.label(label)?.let { put(ApiaryField.LABEL, it.text()) }
            Validators.latitude(latitude)?.let { put(ApiaryField.LATITUDE, it.text()) }
            Validators.longitude(longitude)?.let { put(ApiaryField.LONGITUDE, it.text()) }
        }
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, message = null) }
            return
        }

        // As validações garantem que as coordenadas são números.
        val input = ApiaryInput(
            name = name.trim(),
            label = label.trim(),
            latitude = Coordinates.parse(latitude)!!,
            longitude = Coordinates.parse(longitude)!!,
        )
        _state.update { it.copy(errors = emptyMap(), message = null, isSubmitting = true) }
        viewModelScope.launch {
            val result = if (apiaryId == null) apiaries.create(input) else apiaries.update(apiaryId, input)
            _state.update {
                when (result) {
                    is ApiResult.Success -> it.copy(isSubmitting = false, done = FormDone.Saved(result.data))
                    is ApiResult.Failure -> it.withError(result.error)
                }
            }
        }
    }

    fun clearError(field: ApiaryField) = _state.update { it.copy(errors = it.errors - field) }

    /** A mensagem geral já apareceu. */
    fun messageShown() = _state.update { it.copy(message = null) }

    /**
     * Apaga o apiário, depois de o utilizador confirmar. Se ele tiver colmeias, não chega a pedir:
     * explica que é preciso apagá-las ou mudá-las primeiro.
     */
    fun delete() {
        val id = apiaryId ?: return
        if (_state.value.isSubmitting) return
        if ((original?.hiveCount ?: 0) > 0) {
            _state.update { it.copy(showHasHives = true) }
            return
        }

        _state.update { it.copy(isSubmitting = true, message = null) }
        viewModelScope.launch {
            val result = apiaries.delete(id)
            _state.update {
                when (result) {
                    is ApiResult.Success -> it.copy(isSubmitting = false, done = FormDone.Deleted)
                    // 409: entretanto alguém pôs uma colmeia neste apiário.
                    is ApiResult.Failure ->
                        if (result.error == ApiError.Conflict) it.copy(isSubmitting = false, showHasHives = true)
                        else it.copy(isSubmitting = false, message = UiText.Resource(result.error.message()))
                }
            }
        }
    }

    /** A explicação das colmeias já foi fechada. */
    fun hasHivesShown() = _state.update { it.copy(showHasHives = false) }

    /**
     * Pede a posição ao GPS (a Activity já tem a permissão). Um segundo toque a meio é ignorado.
     *
     * @param approximateOnly o utilizador só deu a localização aproximada.
     */
    fun locate(approximateOnly: Boolean = false) {
        if (_state.value.gps == GpsStatus.Locating) return

        _state.update { it.copy(gps = GpsStatus.Locating) }
        viewModelScope.launch {
            val outcome = location.currentLocation()
            _state.update {
                when (outcome) {
                    is LocationOutcome.Found -> it.copy(
                        gps = GpsStatus.Found(outcome.fix, isApproximate = approximateOnly),
                        fill = ApiaryFill(
                            latitude = Coordinates.format(outcome.fix.latitude),
                            longitude = Coordinates.format(outcome.fix.longitude),
                        ),
                        errors = it.errors - ApiaryField.LATITUDE - ApiaryField.LONGITUDE,
                    )
                    LocationOutcome.PermissionDenied -> it.copy(gps = GpsStatus.Failed(R.string.apiary_form_gps_denied))
                    LocationOutcome.LocationOff -> it.copy(gps = GpsStatus.Failed(R.string.apiary_form_gps_off))
                    LocationOutcome.Unavailable -> it.copy(gps = GpsStatus.Failed(R.string.apiary_form_gps_unavailable))
                }
            }
        }
    }

    /** O utilizador recusou a permissão: as coordenadas podem ser escritas à mão. */
    fun permissionDenied() = _state.update { it.copy(gps = GpsStatus.Failed(R.string.apiary_form_gps_denied)) }

    /** O utilizador mudou as coordenadas à mão: a precisão do GPS já não se aplica a elas. */
    fun coordinatesEdited() {
        if (_state.value.gps is GpsStatus.Found) _state.update { it.copy(gps = GpsStatus.Idle) }
    }

    private fun ApiaryFormUiState.withError(error: ApiError) = when (error) {
        is ApiError.Validation -> copy(isSubmitting = false, errors = error.byField(), message = UiText.Resource(error.message()))
        else -> copy(isSubmitting = false, message = UiText.Resource(error.message()))
    }

    /** Erros por campo de um 400 da API, com os nomes do contrato. Mostra-se a primeira mensagem de cada. */
    private fun ApiError.Validation.byField(): Map<ApiaryField, UiText> = buildMap {
        val fields = mapOf(
            "name" to ApiaryField.NAME,
            "label" to ApiaryField.LABEL,
            "latitude" to ApiaryField.LATITUDE,
            "longitude" to ApiaryField.LONGITUDE,
        )
        for ((apiName, messages) in errors) {
            val field = fields[apiName] ?: continue
            messages.firstOrNull()?.let { put(field, UiText.Literal(it)) }
        }
    }
}
