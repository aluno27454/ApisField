package pt.uptomar.dam2026.apisfield

import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.repository.AlertRepository
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.domain.model.AlertType
import pt.uptomar.dam2026.apisfield.domain.model.Severity
import java.time.Instant

/** Repositório de alertas falso: devolve os resultados escolhidos pelo teste e regista o que foi pedido. */
class FakeAlerts(
    var list: ApiResult<List<Alert>> = ApiResult.Success(emptyList()),
    /** Resultado de [markAsRead]; null devolve o alerta pedido, já lido. */
    var markResult: ApiResult<Alert>? = null,
) : AlertRepository {
    /** Quantas vezes se pediu a lista. */
    var calls = 0

    /** Ids marcados como lidos, por ordem. */
    val markedIds = mutableListOf<Int>()

    override suspend fun alerts(): ApiResult<List<Alert>> {
        calls++
        return list
    }

    override suspend fun markAsRead(id: Int): ApiResult<Alert> {
        markedIds += id
        return markResult ?: ApiResult.Success(alert(id, read = true))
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
