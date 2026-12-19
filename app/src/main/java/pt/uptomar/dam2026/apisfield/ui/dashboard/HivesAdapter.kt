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
import pt.uptomar.dam2026.apisfield.databinding.ItemHiveBinding
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.HiveModel
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus
import pt.uptomar.dam2026.apisfield.ui.common.backgroundColor
import pt.uptomar.dam2026.apisfield.ui.common.color
import pt.uptomar.dam2026.apisfield.ui.common.text

/**
 * Lista de colmeias de um apiário. O local não aparece no cartão: é o do apiário, que já está
 * no topo do ecrã.
 *
 * O [ListAdapter] compara a lista nova com a anterior (numa thread de fundo) e só redesenha os
 * cartões que mudaram.
 *
 * @param onClick chamada com a colmeia do cartão em que se tocou.
 */
class HivesAdapter(private val onClick: (Hive) -> Unit) :
    ListAdapter<Hive, HivesAdapter.HiveViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        HiveViewHolder(ItemHiveBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: HiveViewHolder, position: Int) {
        val hive = getItem(position)
        holder.bind(hive)
        holder.itemView.setOnClickListener { onClick(hive) }
    }

    class HiveViewHolder(private val binding: ItemHiveBinding) : RecyclerView.ViewHolder(binding.root) {

        private val context = binding.root.context

        fun bind(hive: Hive) {
            binding.tvName.text = hive.name
            showModel(hive.model)
            showStatus(hive.status)

            val offline = hive.status == HiveStatus.OFFLINE
            binding.tvNoCommunication.isVisible = offline
            binding.groupSensors.isVisible = !offline
            if (!offline) showSensors(hive)
        }

        private fun showModel(model: HiveModel) {
            val pro = model == HiveModel.PRO
            binding.tvModel.setText(if (pro) R.string.model_pro else R.string.model_starter)
            binding.tvModel.backgroundTintList = tint(if (pro) R.color.honey_light else R.color.light)
        }

        private fun showStatus(status: HiveStatus) {
            binding.statusStripe.backgroundTintList = tint(status.color())
            binding.tvStatus.setText(status.text())
            binding.tvStatus.backgroundTintList = tint(status.backgroundColor())
            TextViewCompat.setCompoundDrawableTintList(binding.tvStatus, tint(status.color()))
        }

        private fun showSensors(hive: Hive) {
            val s = hive.sensors
            binding.chipTemperature.text = context.getString(R.string.hive_temperature, s.tempInterior)
            binding.chipWeight.text = context.getString(R.string.hive_weight, s.weight)
            binding.chipBattery.text = context.getString(R.string.hive_battery, s.battery)
            // Só o modelo Pro tem sensor de CO₂.
            binding.chipCo2.isVisible = s.co2 != null
            s.co2?.let { binding.chipCo2.text = context.getString(R.string.hive_co2, it) }
            binding.chipWasp.isVisible = s.waspDetected
        }

        private fun tint(color: Int) = ColorStateList.valueOf(ContextCompat.getColor(context, color))
    }

    /** Diz ao ListAdapter se dois elementos são a mesma colmeia e se o conteúdo mudou. */
    private object DiffCallback : DiffUtil.ItemCallback<Hive>() {
        override fun areItemsTheSame(oldItem: Hive, newItem: Hive) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Hive, newItem: Hive) = oldItem == newItem
    }
}
