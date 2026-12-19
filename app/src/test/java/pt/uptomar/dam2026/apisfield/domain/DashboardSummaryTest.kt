package pt.uptomar.dam2026.apisfield.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus.DANGER
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus.HEALTHY
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus.OFFLINE
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus.WARNING
import pt.uptomar.dam2026.apisfield.hive

/** Testes do cálculo do resumo do painel. */
class DashboardSummaryTest {

    private fun summary(vararg statuses: HiveStatus) =
        DashboardSummary.of(statuses.mapIndexed { i, status -> hive(id = i, status = status) })

    @Test
    fun countsHivesByStatus() {
        val r = summary(HEALTHY, WARNING, HEALTHY, DANGER, OFFLINE, HEALTHY)

        assertEquals(DashboardSummary(total = 6, healthy = 3, warning = 1, danger = 1, offline = 1), r)
    }

    @Test
    fun allHealthyMeansAllCalm() {
        assertEquals(ApiaryState.Calm, summary(HEALTHY, HEALTHY).state)
    }

    @Test
    fun noHivesMeansAllCalm() {
        assertEquals(ApiaryState.Calm, summary().state)
    }

    @Test
    fun warningStateSaysHowManyHives() {
        assertEquals(ApiaryState.Warning(2), summary(WARNING, HEALTHY, WARNING).state)
    }

    @Test
    fun offlineHiveAlsoNeedsAttention() {
        // Sem leituras não se sabe como está a colmeia, por isso não se pode dizer que está tudo tranquilo.
        assertEquals(ApiaryState.Warning(1), summary(OFFLINE, HEALTHY).state)
        assertEquals(ApiaryState.Warning(2), summary(OFFLINE, WARNING).state)
    }

    @Test
    fun dangerTakesPriorityOverWarning() {
        assertEquals(ApiaryState.Danger(1), summary(WARNING, WARNING, OFFLINE, DANGER).state)
    }
}
