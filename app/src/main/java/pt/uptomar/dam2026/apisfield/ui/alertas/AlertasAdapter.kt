package pt.uptomar.dam2026.apisfield.ui.alertas

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ItemAlertBinding
import pt.uptomar.dam2026.apisfield.domain.TempoRelativo
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.domain.model.AlertType
import pt.uptomar.dam2026.apisfield.domain.model.Severity
import java.time.Instant

/**
 * Lista de alertas. Funciona como o ColmeiasAdapter do painel.
 *
 * @param aoTocar chamada com o alerta do cartão em que se tocou.
 */
class AlertasAdapter(private val aoTocar: (Alert) -> Unit) :
    ListAdapter<Alert, AlertasAdapter.AlertaViewHolder>(Diferenca) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        AlertaViewHolder(ItemAlertBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: AlertaViewHolder, position: Int) {
        val alerta = getItem(position)
        holder.mostrar(alerta)
        holder.itemView.setOnClickListener { aoTocar(alerta) }
    }

    class AlertaViewHolder(private val binding: ItemAlertBinding) : RecyclerView.ViewHolder(binding.root) {

        private val context = binding.root.context

        fun mostrar(alerta: Alert) {
            binding.tvColmeia.text = alerta.hiveName
            binding.tvMensagem.text = alerta.message
            binding.tvTempo.text = tempo(TempoRelativo.entre(alerta.timestamp, Instant.now()))

            binding.ivTipo.setImageResource(icone(alerta.type))
            binding.ivTipo.imageTintList = cores(cor(alerta.severity))
            binding.ivTipo.backgroundTintList = cores(corFundo(alerta.severity))

            // Por ler: fundo creme, título a negrito e o ponto. Lido: como os outros cartões da app.
            val porLer = !alerta.read
            binding.root.setCardBackgroundColor(ContextCompat.getColor(context, if (porLer) R.color.background_unread else R.color.white))
            binding.root.strokeColor = ContextCompat.getColor(context, if (porLer) R.color.honey_light else R.color.border)
            binding.tvColmeia.setTypeface(null, if (porLer) Typeface.BOLD else Typeface.NORMAL)
            binding.pontoPorLer.isVisible = porLer
            // O leitor de ecrã não vê o ponto nem o negrito: diz "Por ler" depois do texto do cartão.
            ViewCompat.setStateDescription(binding.root, if (porLer) context.getString(R.string.alert_unread) else null)
        }

        private fun tempo(t: TempoRelativo): String {
            val res = context.resources
            return when (t) {
                TempoRelativo.Agora -> context.getString(R.string.time_now)
                is TempoRelativo.Minutos -> res.getQuantityString(R.plurals.time_minutes, t.minutos, t.minutos)
                is TempoRelativo.Horas -> res.getQuantityString(R.plurals.time_hours, t.horas, t.horas)
                is TempoRelativo.Dias -> res.getQuantityString(R.plurals.time_days, t.dias, t.dias)
            }
        }

        private fun cores(@ColorRes cor: Int) = ColorStateList.valueOf(ContextCompat.getColor(context, cor))
    }

    /** Diz ao ListAdapter se dois elementos são o mesmo alerta e se o conteúdo mudou. */
    private object Diferenca : DiffUtil.ItemCallback<Alert>() {
        override fun areItemsTheSame(antigo: Alert, novo: Alert) = antigo.id == novo.id
        override fun areContentsTheSame(antigo: Alert, novo: Alert) = antigo == novo
    }

    private companion object {
        /** O peso ainda não gera alertas (a API não tem limiar para ele): fica com o sino geral. */
        @DrawableRes
        fun icone(tipo: AlertType) = when (tipo) {
            AlertType.WASP -> R.drawable.ic_alert_wasp
            AlertType.TEMPERATURE -> R.drawable.ic_alert_temperature
            AlertType.BATTERY -> R.drawable.ic_alert_battery
            AlertType.SIGNAL -> R.drawable.ic_alert_signal
            AlertType.CO2 -> R.drawable.ic_alert_co2
            AlertType.WEIGHT -> R.drawable.ic_alerts
        }

        /** As mesmas cores dos estados das colmeias: perigo a vermelho, atenção a laranja. */
        @ColorRes
        fun cor(gravidade: Severity) = when (gravidade) {
            Severity.DANGER -> R.color.status_danger
            Severity.WARNING -> R.color.status_warning
        }

        @ColorRes
        fun corFundo(gravidade: Severity) = when (gravidade) {
            Severity.DANGER -> R.color.background_danger
            Severity.WARNING -> R.color.background_warning
        }
    }
}
