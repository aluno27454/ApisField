package pt.uptomar.dam2026.apisfield.ui.dashboard

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ItemApiaryBinding
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.ui.common.backgroundColor
import pt.uptomar.dam2026.apisfield.ui.common.color
import pt.uptomar.dam2026.apisfield.ui.common.text

/**
 * Lista de apiários do painel. Funciona como o [HivesAdapter].
 *
 * @param onClick chamada com o apiário do cartão em que se tocou.
 */
class ApiariesAdapter(private val onClick: (Apiary) -> Unit) :
    ListAdapter<Apiary, ApiariesAdapter.ApiaryViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ApiaryViewHolder(ItemApiaryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ApiaryViewHolder, position: Int) {
        val apiary = getItem(position)
        holder.bind(apiary)
        holder.itemView.setOnClickListener { onClick(apiary) }
    }

    class ApiaryViewHolder(private val binding: ItemApiaryBinding) : RecyclerView.ViewHolder(binding.root) {

        private val context = binding.root.context

        fun bind(apiary: Apiary) {
            binding.tvName.text = apiary.name
            binding.tvPlace.text = apiary.label
            binding.tvPlace.isVisible = apiary.label.isNotBlank()
            binding.tvHives.text = if (apiary.hiveCount == 0) {
                context.getString(R.string.apiary_no_hives)
            } else {
                context.resources.getQuantityString(R.plurals.apiary_hives, apiary.hiveCount, apiary.hiveCount)
            }

            // Sem colmeias não há estado: a faixa fica cinzenta e o chip desaparece.
            val status = apiary.status
            binding.tvStatus.isVisible = status != null
            binding.statusStripe.backgroundTintList = tint(status?.color() ?: R.color.border)
            if (status != null) {
                binding.tvStatus.setText(status.text())
                binding.tvStatus.backgroundTintList = tint(status.backgroundColor())
                TextViewCompat.setCompoundDrawableTintList(binding.tvStatus, tint(status.color()))
            }
        }

        private fun tint(color: Int) = ColorStateList.valueOf(ContextCompat.getColor(context, color))
    }

    /** Diz ao ListAdapter se dois elementos são o mesmo apiário e se o conteúdo mudou. */
    private object DiffCallback : DiffUtil.ItemCallback<Apiary>() {
        override fun areItemsTheSame(oldItem: Apiary, newItem: Apiary) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Apiary, newItem: Apiary) = oldItem == newItem
    }
}
