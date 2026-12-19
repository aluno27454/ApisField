package pt.uptomar.dam2026.apisfield

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.repository.AlertRepository
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.domain.model.AlertType
import pt.uptomar.dam2026.apisfield.domain.model.Severity
import java.time.Instant

/** Repositório de alertas falso: devolve os resultados escolhidos pelo teste e regista o que foi pedido. */
class FakeAlerts(
    var list: ApiResult<List<Alert>> = ApiResult.Success(emptyList()),
    /** Resultado de [markAsRead] e de [markAllAsRead]. */
    var markResult: ApiResult<Unit> = ApiResult.Success(Unit),
) : AlertRepository {
    /** Quantas vezes se pediu a lista. */
    var calls = 0

    /** Ids marcados como lidos, por ordem. */
    val markedIds = mutableListOf<Int>()

    /** Quantas vezes se marcaram todos como lidos. */
    var markAllCalls = 0

    private val current = MutableStateFlow<List<Alert>?>(null)
    override val alerts: Flow<List<Alert>> = current.filterNotNull()

    override suspend fun refresh(): ApiResult<List<Alert>> {
        calls++
        (list as? ApiResult.Success)?.let { current.value = it.data }
        return list
    }

    override suspend fun markAsRead(id: Int): ApiResult<Unit> {
        markedIds += id
        return mark { it.id == id }
    }

    override suspend fun markAllAsRead(): ApiResult<Unit> {
        markAllCalls++
        return mark { true }
    }

    override fun clear() {
        current.value = null
    }

    private fun mark(which: (Alert) -> Boolean): ApiResult<Unit> {
        if (markResult is ApiResult.Success) {
            current.update { list -> list?.map { if (which(it)) it.copy(read = true) else it } }
        }
        return markResult
    }
}

/** Alerta de temperatura por ler, para os testes só indicarem o que lhes interessa. */
fun alert(
    id: Int = 1,
    read: Boolean = false,
    timestamp: Instant = Instant.parse("2026-12-14T10:00:00Z"),
    hive: Int = 1,
) = Alert(
    id = id,
    hiveId = hive,
    hiveName = "Colmeia $hive",
    type = AlertType.TEMPERATURE,
    severity = Severity.DANGER,
    message = "Temperatura interior acima de 37 °C.",
    timestamp = timestamp,
    read = read,
)
