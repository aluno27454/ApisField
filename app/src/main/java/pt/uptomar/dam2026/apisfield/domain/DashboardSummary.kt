package pt.uptomar.dam2026.apisfield.domain

import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus

/** Estado geral do apiário, da situação mais calma para a mais grave. */
sealed interface ApiaryState {
    data object Calm : ApiaryState

    /** Há [hives] a precisar de atenção e nenhuma em perigo. */
    data class Warning(val hives: Int) : ApiaryState

    /** Há [hives] em perigo. */
    data class Danger(val hives: Int) : ApiaryState
}

/** Contagens mostradas no topo do painel. */
data class DashboardSummary(
    val total: Int,
    val healthy: Int,
    val warning: Int,
    val danger: Int,
    val offline: Int,
) {
    /**
     * Frase principal do painel. O perigo tem prioridade sobre a atenção.
     *
     * Uma colmeia sem comunicação conta como a precisar de atenção: sem leituras não se sabe
     * como está, por isso não se pode dizer que está tudo tranquilo.
     */
    val state: ApiaryState
        get() = when {
            danger > 0 -> ApiaryState.Danger(danger)
            warning + offline > 0 -> ApiaryState.Warning(warning + offline)
            else -> ApiaryState.Calm
        }

    companion object {
        /** Conta as [hives] por estado. */
        fun of(hives: List<Hive>) = DashboardSummary(
            total = hives.size,
            healthy = hives.count { it.status == HiveStatus.HEALTHY },
            warning = hives.count { it.status == HiveStatus.WARNING },
            danger = hives.count { it.status == HiveStatus.DANGER },
            offline = hives.count { it.status == HiveStatus.OFFLINE },
        )
    }
}
