package pt.uptomar.dam2026.apisfield.ui.visits

import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import java.io.Serializable

/** Um apiário ou uma colmeia que se pode escolher num filtro ou no formulário da visita. */
data class FilterOption(val id: Int, val name: String) : Serializable

/** O que está escolhido nos filtros da lista de visitas. Null quer dizer todos. */
data class VisitFilter(val apiary: FilterOption? = null, val hive: FilterOption? = null) {

    val isActive get() = apiary != null || hive != null

    /** Aplica o filtro às [visits]. As visitas só sabem a colmeia, por isso o apiário vem de [hives]. */
    fun apply(visits: List<Visit>, hives: List<Hive>): List<Visit> {
        val hivesOfApiary = apiary?.let { a -> hives.filter { it.apiaryId == a.id }.map { it.id }.toSet() }
        return visits.filter { visit ->
            (hive == null || visit.hiveId == hive.id) && (hivesOfApiary == null || visit.hiveId in hivesOfApiary)
        }
    }

    /** Escolhe outro apiário. A colmeia escolhida só se mantém se for desse apiário. */
    fun withApiary(option: FilterOption?, hives: List<Hive>): VisitFilter {
        val keepsHive = option == null || hives.any { it.id == hive?.id && it.apiaryId == option.id }
        return VisitFilter(option, hive.takeIf { keepsHive })
    }
}

/** Apiários das [hives], por nome. Um apiário sem colmeias não tem visitas, por isso não faz falta. */
fun apiaryOptions(hives: List<Hive>): List<FilterOption> =
    hives.map { FilterOption(it.apiaryId, it.apiaryName) }.distinctBy { it.id }.sortedBy { it.name }

/** Colmeias que se podem escolher: só as do [apiary], se houver um escolhido. */
fun hiveOptions(hives: List<Hive>, apiary: FilterOption?): List<FilterOption> =
    hives.filter { apiary == null || it.apiaryId == apiary.id }.map { FilterOption(it.id, it.name) }
