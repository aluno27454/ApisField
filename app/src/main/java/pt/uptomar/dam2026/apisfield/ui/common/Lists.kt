package pt.uptomar.dam2026.apisfield.ui.common

import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

/**
 * Mostra [list] em [adapter] e, se esta lista estava no topo, continua no topo.
 *
 * Sem isto, quando entra um item antes do primeiro à vista (uma visita acabada de gravar), a
 * RecyclerView mantém à vista o que lá estava e o item novo fica escondido por cima. Quem estava a
 * ler mais abaixo não é levado para o topo.
 */
fun <T> RecyclerView.submitKeepingTop(adapter: ListAdapter<T, *>, list: List<T>) {
    val wasAtTop = !canScrollVertically(-1)
    // Só depois de o adapter aplicar as diferenças, que são calculadas noutra thread.
    adapter.submitList(list) { if (wasAtTop) scrollToPosition(0) }
}
