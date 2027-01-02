package pt.uptomar.dam2026.apisfield.ui.common

import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pt.uptomar.dam2026.apisfield.R

/**
 * Contraste das cores da paleta, com os mínimos das WCAG 2.1 (nível AA): 4,5:1 para texto e 3:1 para
 * contornos de campos e botões.
 *
 * Referência: https://www.w3.org/TR/WCAG21/#contrast-minimum
 */
@RunWith(AndroidJUnit4::class)
class ContrastTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Os fundos claros onde a app escreve. */
    private val lightBackgrounds = listOf(
        R.color.white,
        R.color.light,
        R.color.honey_light,
        R.color.surface_container_high,
        R.color.background_danger,
        R.color.background_warning,
        R.color.background_offline,
        R.color.background_unread,
    )

    private fun assertContrast(@ColorRes foreground: Int, @ColorRes background: Int, minimum: Double) {
        val ratio = ColorUtils.calculateContrast(
            ContextCompat.getColor(context, foreground),
            ContextCompat.getColor(context, background),
        )
        val names = context.resources.run { "${getResourceEntryName(foreground)} sobre ${getResourceEntryName(background)}" }
        assertTrue("$names: contraste de $ratio, o mínimo é $minimum", ratio >= minimum)
    }

    @Test
    fun textColorsAreReadableOnEveryLightBackground() {
        listOf(R.color.dark, R.color.medium, R.color.honey_text, R.color.status_danger).forEach { text ->
            lightBackgrounds.forEach { assertContrast(text, it, TEXT) }
        }
    }

    @Test
    fun textIsReadableOnTheToolbarAndOnFilledButtons() {
        assertContrast(R.color.light, R.color.dark, TEXT)
        assertContrast(R.color.honey, R.color.dark, TEXT) // a data, no cabeçalho do painel
        assertContrast(R.color.dark, R.color.honey, TEXT) // os botões cheios
        assertContrast(R.color.white, R.color.honey_text, TEXT) // o dia escolhido no calendário
    }

    @Test
    fun outlinesAreVisibleOnEveryLightBackground() {
        lightBackgrounds.forEach { assertContrast(R.color.outline, it, GRAPHIC) }
    }

    private companion object {
        const val TEXT = 4.5
        const val GRAPHIC = 3.0
    }
}
