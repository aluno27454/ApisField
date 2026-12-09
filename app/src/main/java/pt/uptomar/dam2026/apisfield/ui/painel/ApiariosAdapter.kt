package pt.uptomar.dam2026.apisfield.ui.painel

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
import pt.uptomar.dam2026.apisfield.databinding.ItemApiarioBinding
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.ui.common.cor
import pt.uptomar.dam2026.apisfield.ui.common.corFundo
import pt.uptomar.dam2026.apisfield.ui.common.texto

/**
 * Lista de apiários do painel. Funciona como o [ColmeiasAdapter].
 *
 * @param aoTocar chamada com o apiário do cartão em que se tocou.
 */
class ApiariosAdapter(private val aoTocar: (Apiary) -> Unit) :
    ListAdapter<Apiary, ApiariosAdapter.ApiarioViewHolder>(Diferenca) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ApiarioViewHolder(ItemApiarioBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ApiarioViewHolder, position: Int) {
        val apiario = getItem(position)
        holder.mostrar(apiario)
        holder.itemView.setOnClickListener { aoTocar(apiario) }
    }

    class ApiarioViewHolder(private val binding: ItemApiarioBinding) : RecyclerView.ViewHolder(binding.root) {

        private val context = binding.root.context

        fun mostrar(apiario: Apiary) {
            binding.tvNome.text = apiario.name
            binding.tvLocal.text = apiario.label
            binding.tvLocal.isVisible = apiario.label.isNotBlank()
            binding.tvColmeias.text = if (apiario.hiveCount == 0) {
                context.getString(R.string.apiario_sem_colmeias)
            } else {
                context.resources.getQuantityString(R.plurals.apiario_colmeias, apiario.hiveCount, apiario.hiveCount)
            }

            // Sem colmeias não há estado: a faixa fica cinzenta e o chip desaparece.
            val estado = apiario.status
            binding.tvEstado.isVisible = estado != null
            binding.faixaEstado.backgroundTintList = cores(estado?.cor() ?: R.color.borda)
            if (estado != null) {
                binding.tvEstado.setText(estado.texto())
                binding.tvEstado.backgroundTintList = cores(estado.corFundo())
                TextViewCompat.setCompoundDrawableTintList(binding.tvEstado, cores(estado.cor()))
            }
        }

        private fun cores(cor: Int) = ColorStateList.valueOf(ContextCompat.getColor(context, cor))
    }

    /** Diz ao ListAdapter se dois elementos são o mesmo apiário e se o conteúdo mudou. */
    private object Diferenca : DiffUtil.ItemCallback<Apiary>() {
        override fun areItemsTheSame(antigo: Apiary, novo: Apiary) = antigo.id == novo.id
        override fun areContentsTheSame(antigo: Apiary, novo: Apiary) = antigo == novo
    }
}
