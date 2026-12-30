package pt.uptomar.dam2026.apisfield.ui.common

import androidx.core.view.isNotEmpty
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

/**
 * Mostra [list] em [adapter] e, se esta lista estava no topo, continua no topo.
 *
 * Sem isto, quando entra um item antes do primeiro à vista (uma visita acabada de gravar), a
 * RecyclerView mantém à vista o que lá estava e o item novo fica escondido por cima. Quem estava a
 * ler mais abaixo não é levado para o topo, nem quem roda o telemóvel a meio da lista.
 */
fun <T> RecyclerView.submitKeepingTop(adapter: ListAdapter<T, *>, list: List<T>) {
    // Sem linhas desenhadas (ecrã acabado de criar, por exemplo ao rodar o telemóvel), a RecyclerView
    // ainda vai repor a posição guardada: voltar ao topo apagava-a.
    val wasAtTop = isNotEmpty() && !canScrollVertically(-1)
    // Só depois de o adapter aplicar as diferenças, que são calculadas noutra thread.
    adapter.submitList(list) { if (wasAtTop) scrollToPosition(0) }
}
