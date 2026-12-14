package pt.uptomar.dam2026.apisfield

import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.repository.AlertRepository
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.domain.model.AlertType
import pt.uptomar.dam2026.apisfield.domain.model.Severity
import java.time.Instant

/** Repositório de alertas falso: devolve os resultados escolhidos pelo teste e regista o que foi pedido. */
class AlertasFalsos(
    var lista: ApiResult<List<Alert>> = ApiResult.Sucesso(emptyList()),
    /** Resultado de [marcarComoLido]; null devolve o alerta pedido, já lido. */
    var marcar: ApiResult<Alert>? = null,
) : AlertRepository {
    /** Quantas vezes se pediu a lista. */
    var chamadas = 0

    /** Ids marcados como lidos, por ordem. */
    val marcados = mutableListOf<Int>()

    override suspend fun alertas(): ApiResult<List<Alert>> {
        chamadas++
        return lista
    }

    override suspend fun marcarComoLido(id: Int): ApiResult<Alert> {
        marcados += id
        return marcar ?: ApiResult.Sucesso(alerta(id, lido = true))
    }
}

/** Alerta de temperatura por ler, para os testes só indicarem o que lhes interessa. */
fun alerta(
    id: Int = 1,
    lido: Boolean = false,
    quando: Instant = Instant.parse("2026-12-14T10:00:00Z"),
    colmeia: Int = 1,
) = Alert(
    id = id,
    hiveId = colmeia,
    hiveName = "Colmeia $colmeia",
    type = AlertType.TEMPERATURE,
    severity = Severity.DANGER,
    message = "Temperatura interior acima de 37 °C.",
    timestamp = quando,
    read = lido,
)
