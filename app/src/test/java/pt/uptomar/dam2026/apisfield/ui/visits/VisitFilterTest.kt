package pt.uptomar.dam2026.apisfield.ui.visits

import org.junit.Assert.assertEquals
import org.junit.Test
import pt.uptomar.dam2026.apisfield.hive
import pt.uptomar.dam2026.apisfield.visit

class VisitFilterTest {

    private val hives = listOf(hive(1, apiary = 1), hive(2, apiary = 1), hive(3, apiary = 2))
    private val visits = listOf(visit(10, hive = 1), visit(11, hive = 2), visit(12, hive = 3))
    private val firstApiary = FilterOption(1, "Apiário 1")

    private fun VisitFilter.ids() = apply(visits, hives).map { it.id }

    @Test
    fun withoutChoicesShowsEverything() = assertEquals(listOf(10, 11, 12), VisitFilter().ids())

    @Test
    fun filtersByHive() = assertEquals(listOf(12), VisitFilter(hive = FilterOption(3, "Colmeia 3")).ids())

    @Test
    fun filtersByTheHivesOfAnApiary() = assertEquals(listOf(10, 11), VisitFilter(apiary = firstApiary).ids())

    @Test
    fun changingApiaryKeepsTheHiveOnlyIfItBelongsThere() {
        val second = FilterOption(2, "Colmeia 2")
        val third = FilterOption(3, "Colmeia 3")

        assertEquals(second, VisitFilter(hive = second).withApiary(firstApiary, hives).hive)
        assertEquals(null, VisitFilter(hive = third).withApiary(firstApiary, hives).hive)
        assertEquals(third, VisitFilter(apiary = firstApiary, hive = third).withApiary(null, hives).hive)
    }

    @Test
    fun optionsComeFromTheHives() {
        assertEquals(listOf(firstApiary, FilterOption(2, "Apiário 2")), apiaryOptions(hives))
        assertEquals(listOf(1, 2), hiveOptions(hives, firstApiary).map { it.id })
        assertEquals(listOf(1, 2, 3), hiveOptions(hives, null).map { it.id })
    }
}
