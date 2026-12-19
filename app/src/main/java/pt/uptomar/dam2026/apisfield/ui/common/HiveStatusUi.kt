package pt.uptomar.dam2026.apisfield.ui.common

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus

/*
 * Texto e cores de cada estado de uma colmeia, num só sítio para todos os ecrãs mostrarem o mesmo.
 */

@StringRes
fun HiveStatus.text(): Int = when (this) {
    HiveStatus.HEALTHY -> R.string.status_healthy
    HiveStatus.WARNING -> R.string.status_warning
    HiveStatus.DANGER -> R.string.status_danger
    HiveStatus.OFFLINE -> R.string.status_offline
}

/** Cor forte, para pontos e faixas. Não se usa em texto: o amarelo sobre branco lê-se mal. */
@ColorRes
fun HiveStatus.color(): Int = when (this) {
    HiveStatus.HEALTHY -> R.color.status_healthy
    HiveStatus.WARNING -> R.color.status_warning
    HiveStatus.DANGER -> R.color.status_danger
    HiveStatus.OFFLINE -> R.color.status_offline
}

/** Cor clara, para o fundo por trás do texto do estado. */
@ColorRes
fun HiveStatus.backgroundColor(): Int = when (this) {
    HiveStatus.HEALTHY -> R.color.forest_light
    HiveStatus.WARNING -> R.color.background_warning
    HiveStatus.DANGER -> R.color.background_danger
    HiveStatus.OFFLINE -> R.color.background_offline
}
