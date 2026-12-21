package pt.uptomar.dam2026.apisfield.ui.visits

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ItemVisitBinding
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import pt.uptomar.dam2026.apisfield.ui.common.dateAndTime
import java.time.ZoneId

/**
 * Lista de visitas. Funciona como o HivesAdapter do painel.
 *
 * @param onClick chamada com a visita do cartão em que se tocou.
 */
class VisitsAdapter(private val onClick: (Visit) -> Unit) :
    ListAdapter<Visit, VisitsAdapter.VisitViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VisitViewHolder(ItemVisitBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VisitViewHolder, position: Int) {
        val visit = getItem(position)
        holder.bind(visit)
        holder.itemView.setOnClickListener { onClick(visit) }
    }

    class VisitViewHolder(private val binding: ItemVisitBinding) : RecyclerView.ViewHolder(binding.root) {

        private val context = binding.root.context

        fun bind(visit: Visit) {
            binding.tvHive.text = visit.hiveName
            binding.tvDate.text = dateAndTime(visit.date, ZoneId.systemDefault())
            // "Criação forte": aqui o valor vem a meio do texto.
            val brood = context.getString(visit.broodLevel.text()).lowercase()
            binding.tvBrood.text = context.getString(R.string.visit_brood, brood)
            binding.tvTemperament.setText(visit.temperament.text())

            binding.tvPhotos.isVisible = visit.photoCount > 0
            binding.tvPhotos.text =
                context.resources.getQuantityString(R.plurals.visit_photos, visit.photoCount, visit.photoCount)

            val sync = visit.syncState.text()
            binding.tvSync.isVisible = sync != null
            sync?.let(binding.tvSync::setText)
        }
    }

    /** Diz ao ListAdapter se dois elementos são a mesma visita e se o conteúdo mudou. */
    private object DiffCallback : DiffUtil.ItemCallback<Visit>() {
        override fun areItemsTheSame(oldItem: Visit, newItem: Visit) = oldItem.localId == newItem.localId
        override fun areContentsTheSame(oldItem: Visit, newItem: Visit) = oldItem == newItem
    }
}
