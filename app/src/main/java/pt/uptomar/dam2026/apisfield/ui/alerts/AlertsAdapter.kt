package pt.uptomar.dam2026.apisfield.ui.alerts

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ItemAlertBinding
import pt.uptomar.dam2026.apisfield.domain.RelativeTime
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.domain.model.AlertType
import pt.uptomar.dam2026.apisfield.domain.model.Severity
import java.time.Instant

/**
 * Lista de alertas. Funciona como o HivesAdapter do painel.
 *
 * @param onClick chamada com o alerta do cartão em que se tocou.
 */
class AlertsAdapter(private val onClick: (Alert) -> Unit) :
    ListAdapter<Alert, AlertsAdapter.AlertViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        AlertViewHolder(ItemAlertBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: AlertViewHolder, position: Int) {
        val alert = getItem(position)
        holder.bind(alert)
        holder.itemView.setOnClickListener { onClick(alert) }
    }

    class AlertViewHolder(private val binding: ItemAlertBinding) : RecyclerView.ViewHolder(binding.root) {

        private val context = binding.root.context

        fun bind(alert: Alert) {
            binding.tvHive.text = alert.hiveName
            binding.tvMessage.text = alert.message
            binding.tvTime.text = timeText(RelativeTime.between(alert.timestamp, Instant.now()))

            binding.ivType.setImageResource(icon(alert.type))
            binding.ivType.imageTintList = tint(color(alert.severity))
            binding.ivType.backgroundTintList = tint(backgroundColor(alert.severity))
            // A gravidade só se vê pela cor do ícone: o leitor de ecrã tem de a dizer.
            binding.ivType.contentDescription = context.getString(severityText(alert.severity))

            // Por ler: fundo creme, título a negrito e o ponto. Lido: como os outros cartões da app.
            val unread = !alert.read
            binding.root.setCardBackgroundColor(ContextCompat.getColor(context, if (unread) R.color.background_unread else R.color.white))
            binding.root.strokeColor = ContextCompat.getColor(context, if (unread) R.color.honey_light else R.color.border)
            binding.tvHive.setTypeface(null, if (unread) Typeface.BOLD else Typeface.NORMAL)
            binding.unreadDot.isVisible = unread
            // O leitor de ecrã não vê o ponto nem o negrito: diz "Por ler" com o texto do cartão.
            ViewCompat.setStateDescription(binding.root, if (unread) context.getString(R.string.alert_unread) else null)
        }

        private fun timeText(t: RelativeTime): String {
            val res = context.resources
            return when (t) {
                RelativeTime.Now -> context.getString(R.string.time_now)
                is RelativeTime.Minutes -> res.getQuantityString(R.plurals.time_minutes, t.minutes, t.minutes)
                is RelativeTime.Hours -> res.getQuantityString(R.plurals.time_hours, t.hours, t.hours)
                is RelativeTime.Days -> res.getQuantityString(R.plurals.time_days, t.days, t.days)
            }
        }

        private fun tint(@ColorRes color: Int) = ColorStateList.valueOf(ContextCompat.getColor(context, color))
    }

    /** Diz ao ListAdapter se dois elementos são o mesmo alerta e se o conteúdo mudou. */
    private object DiffCallback : DiffUtil.ItemCallback<Alert>() {
        override fun areItemsTheSame(oldItem: Alert, newItem: Alert) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Alert, newItem: Alert) = oldItem == newItem
    }

    private companion object {
        /** O peso ainda não gera alertas (a API não tem limiar para ele): fica com o sino geral. */
        @DrawableRes
        fun icon(type: AlertType) = when (type) {
            AlertType.WASP -> R.drawable.ic_alert_wasp
            AlertType.TEMPERATURE -> R.drawable.ic_alert_temperature
            AlertType.BATTERY -> R.drawable.ic_alert_battery
            AlertType.SIGNAL -> R.drawable.ic_alert_signal
            AlertType.CO2 -> R.drawable.ic_alert_co2
            AlertType.WEIGHT -> R.drawable.ic_alerts
        }

        /** As mesmas cores dos estados das colmeias: perigo a vermelho, atenção a laranja. */
        @ColorRes
        fun color(severity: Severity) = when (severity) {
            Severity.DANGER -> R.color.status_danger
            Severity.WARNING -> R.color.status_warning
        }

        @StringRes
        fun severityText(severity: Severity) = when (severity) {
            Severity.DANGER -> R.string.status_danger
            Severity.WARNING -> R.string.status_warning
        }

        @ColorRes
        fun backgroundColor(severity: Severity) = when (severity) {
            Severity.DANGER -> R.color.background_danger
            Severity.WARNING -> R.color.background_warning
        }
    }
}
