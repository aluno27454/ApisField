package pt.uptomar.dam2026.apisfield.ui.hive

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepository
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.domain.FieldError
import pt.uptomar.dam2026.apisfield.domain.Validators
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.HiveInput
import pt.uptomar.dam2026.apisfield.domain.model.HiveModel
import pt.uptomar.dam2026.apisfield.ui.common.UiText
import pt.uptomar.dam2026.apisfield.ui.common.text

/** Campos do formulário da colmeia que podem ter erro. O modelo tem sempre um valor escolhido. */
enum class HiveField { NAME, APIARY }

/** Um apiário que se pode escolher na lista. */
data class ApiaryOption(val id: Int, val name: String)

/** O formulário terminou: a Activity fecha e o ecrã anterior atualiza-se. */
sealed interface HiveFormDone {
    data class Saved(val hive: Hive) : HiveFormDone
    data object Deleted : HiveFormDone
}

/**
 * Estado do formulário da colmeia.
 *
 * @property isEditing a editar uma colmeia que já existe (senão, a criar uma nova).
 * @property isLoading a pedir os apiários e, ao editar, a colmeia.
 * @property loadError o que era preciso não carregou; o formulário fica escondido até tentar outra vez.
 * @property nameFill nome a escrever no campo, uma única vez, ao abrir para editar. Depois a Activity
 * chama [HiveFormViewModel.nameFilled]; ao rodar o ecrã, o campo guarda o texto sozinho.
 * @property model modelo escolhido. Uma colmeia nova começa como Starter.
 * @property apiaries apiários que se podem escolher.
 * @property apiaryId apiário escolhido, ou null se ainda nenhum.
 * @property errors mensagem de cada campo com erro.
 * @property isSubmitting a gravar ou a apagar: os botões ficam desativados.
 * @property message erro geral, mostrado uma vez.
 */
data class HiveFormUiState(
    val isEditing: Boolean = false,
    val isLoading: Boolean = false,
    @param:StringRes val loadError: Int? = null,
    val nameFill: String? = null,
    val model: HiveModel = HiveModel.STARTER,
    val apiaries: List<ApiaryOption> = emptyList(),
    val apiaryId: Int? = null,
    val errors: Map<HiveField, UiText> = emptyMap(),
    val isSubmitting: Boolean = false,
    val message: UiText? = null,
    val done: HiveFormDone? = null,
)

/**
 * Criar ([hiveId] `null`) ou editar uma colmeia: nome, modelo e apiário. Não há GPS: a localização
 * da colmeia é a do apiário, por isso mudá-la de sítio (transumância) é só escolher outro apiário.
 *
 * @param initialApiaryId apiário já escolhido ao criar, quando se vem do ecrã dele.
 */
class HiveFormViewModel(
    private val hiveId: Int?,
    private val initialApiaryId: Int?,
    private val hives: HiveRepository,
    private val apiaries: ApiaryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HiveFormUiState(isEditing = hiveId != null))
    val state: StateFlow<HiveFormUiState> = _state.asStateFlow()

    init {
        load()
    }

    /** Volta a pedir o que falhou ao abrir. */
    fun retryLoad() {
        if (!_state.value.isLoading) load()
    }

    /** Pede os apiários e, ao editar, a colmeia, ao mesmo tempo. Sem os dois, não há formulário. */
    private fun load() {
        _state.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            val apiaryList = async { apiaries.apiaries() }
            val hive = hiveId?.let { id -> async { hives.hive(id) } }

            val apiaryResult = apiaryList.await()
            val hiveResult = hive?.await()
            val error = (apiaryResult as? ApiResult.Failure)?.error ?: (hiveResult as? ApiResult.Failure)?.error
            if (error != null) {
                _state.update { it.copy(isLoading = false, loadError = error.message()) }
                return@launch
            }

            val all = (apiaryResult as ApiResult.Success).data
            val editing = (hiveResult as? ApiResult.Success)?.data
            // O administrador vê os apiários de todos, mas a API só deixa mudar a colmeia para
            // outro apiário do mesmo dono.
            val options = all
                .filter { editing == null || it.ownerId == editing.ownerId }
                .map { ApiaryOption(it.id, it.name) }
            _state.update {
                if (editing != null) {
                    it.copy(
                        isLoading = false,
                        apiaries = options,
                        nameFill = editing.name,
                        model = editing.model,
                        apiaryId = editing.apiaryId,
                    )
                } else {
                    it.copy(
                        isLoading = false,
                        apiaries = options,
                        apiaryId = initialApiaryId?.takeIf { id -> options.any { o -> o.id == id } },
                    )
                }
            }
        }
    }

    /** O nome já foi escrito no campo. */
    fun nameFilled() = _state.update { it.copy(nameFill = null) }

    fun selectModel(model: HiveModel) = _state.update { it.copy(model = model) }

    fun selectApiary(id: Int) = _state.update { it.copy(apiaryId = id, errors = it.errors - HiveField.APIARY) }

    fun clearError(field: HiveField) = _state.update { it.copy(errors = it.errors - field) }

    /** A mensagem geral já apareceu. */
    fun messageShown() = _state.update { it.copy(message = null) }

    /** Valida o nome e o apiário e, se estiverem bem, cria ou altera a colmeia. */
    fun save(name: String) {
        val state = _state.value
        if (state.isSubmitting) return

        val errors = buildMap {
            Validators.name(name)?.let { put(HiveField.NAME, it.text()) }
            if (state.apiaryId == null) put(HiveField.APIARY, FieldError.REQUIRED.text())
        }
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, message = null) }
            return
        }

        val input = HiveInput(name.trim(), state.model, state.apiaryId!!)
        _state.update { it.copy(errors = emptyMap(), message = null, isSubmitting = true) }
        viewModelScope.launch {
            val result = if (hiveId == null) hives.create(input) else hives.update(hiveId, input)
            _state.update {
                when (result) {
                    is ApiResult.Success -> it.copy(isSubmitting = false, done = HiveFormDone.Saved(result.data))
                    is ApiResult.Failure -> it.withError(result.error)
                }
            }
        }
    }

    /** Apaga a colmeia, depois de o utilizador confirmar. */
    fun delete() {
        val id = hiveId ?: return
        if (_state.value.isSubmitting) return

        _state.update { it.copy(isSubmitting = true, message = null) }
        viewModelScope.launch {
            val result = hives.delete(id)
            _state.update {
                when {
                    // NotFound: já tinha sido apagada (por exemplo, noutro telemóvel); o resultado é o mesmo.
                    result is ApiResult.Success || (result as ApiResult.Failure).error == ApiError.NotFound ->
                        it.copy(isSubmitting = false, done = HiveFormDone.Deleted)
                    else -> it.copy(isSubmitting = false, message = UiText.Resource(result.error.message()))
                }
            }
        }
    }

    private fun HiveFormUiState.withError(error: ApiError) = when (error) {
        is ApiError.Validation -> copy(isSubmitting = false, errors = error.byField(), message = UiText.Resource(error.message()))
        else -> copy(isSubmitting = false, message = UiText.Resource(error.message()))
    }

    /** Erros por campo de um 400 da API, com os nomes do contrato. Mostra-se a primeira mensagem de cada. */
    private fun ApiError.Validation.byField(): Map<HiveField, UiText> = buildMap {
        val fields = mapOf("name" to HiveField.NAME, "apiaryId" to HiveField.APIARY)
        for ((apiName, messages) in errors) {
            val field = fields[apiName] ?: continue
            messages.firstOrNull()?.let { put(field, UiText.Literal(it)) }
        }
    }
}
