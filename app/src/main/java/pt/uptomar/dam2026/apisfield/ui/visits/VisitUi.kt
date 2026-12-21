package pt.uptomar.dam2026.apisfield.ui.visits

import androidx.annotation.StringRes
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.domain.model.BroodLevel
import pt.uptomar.dam2026.apisfield.domain.model.SyncState
import pt.uptomar.dam2026.apisfield.domain.model.Temperament

/*
 * Textos dos valores de uma visita, num só sítio para a lista e o detalhe mostrarem o mesmo.
 */

@StringRes
fun BroodLevel.text(): Int = when (this) {
    BroodLevel.FRACA -> R.string.brood_weak
    BroodLevel.MEDIA -> R.string.brood_medium
    BroodLevel.FORTE -> R.string.brood_strong
}

@StringRes
fun Temperament.text(): Int = when (this) {
    Temperament.CALMA -> R.string.temperament_calm
    Temperament.NERVOSA -> R.string.temperament_nervous
    Temperament.AGRESSIVA -> R.string.temperament_aggressive
}

/** Texto de uma visita que ainda não chegou à API, ou null se já lá está. */
@StringRes
fun SyncState.text(): Int? = when (this) {
    SyncState.SINCRONIZADO -> null
    SyncState.PENDENTE -> R.string.visit_pending
    SyncState.ERRO -> R.string.visit_rejected
}
