package pt.uptomar.dam2026.apisfield.ui.common

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge

/**
 * Ecrã de ponta a ponta, com os ícones das barras do sistema sempre visíveis.
 *
 * Sem argumentos, o `enableEdgeToEdge` escolhe a cor dos ícones pelo modo claro ou escuro do
 * telemóvel. A app só tem modo claro e a toolbar é escura, por isso saíam pretos sobre a toolbar e,
 * com o telemóvel em modo escuro, brancos sobre o fundo claro. Aqui a cor depende do que está por baixo.
 *
 * @param darkToolbar a barra de estado fica por cima da toolbar escura? Só o login não tem toolbar.
 */
fun ComponentActivity.enableEdgeToEdgeWithVisibleIcons(darkToolbar: Boolean = true) {
    // "auto" com o modo escuro sempre desligado, e não "light": assim, nos telemóveis com três botões
    // em baixo, o Android continua a pôr um véu por trás deles quando o conteúdo passa por baixo.
    val lightBackground = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { false }
    enableEdgeToEdge(
        statusBarStyle = if (darkToolbar) SystemBarStyle.dark(Color.TRANSPARENT) else lightBackground,
        // Em baixo está sempre a barra dos separadores ou o fundo do ecrã, que são claros.
        navigationBarStyle = lightBackground,
    )
}
