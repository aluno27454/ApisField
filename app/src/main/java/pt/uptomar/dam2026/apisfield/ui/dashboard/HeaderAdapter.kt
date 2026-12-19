package pt.uptomar.dam2026.apisfield.ui.dashboard

import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ItemDashboardHeaderBinding
import pt.uptomar.dam2026.apisfield.domain.DashboardSummary
import pt.uptomar.dam2026.apisfield.domain.ApiaryState
import pt.uptomar.dam2026.apisfield.domain.Greeting
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Cabeçalho do painel, como primeiro elemento da lista.
 *
 * É um adapter de um só elemento, junto ao dos apiários com um ConcatAdapter. Assim o cabeçalho
 * desliza com a lista, o que deixa mais espaço com o telemóvel deitado, e a RecyclerView continua
 * a reciclar os cartões (não continuaria dentro de um ScrollView).
 */
class HeaderAdapter : RecyclerView.Adapter<HeaderAdapter.HeaderViewHolder>() {

    /**
     * Conteúdo do cabeçalho. A data e a saudação são as do momento em que é criado.
     *
     * @property allApiaries o utilizador é administrador e vê os apiários de todos: o título da
     * lista passa de "Os teus apiários" para "Todos os apiários".
     */
    data class Header(
        val name: String,
        val now: LocalDateTime,
        val summary: DashboardSummary,
        val allApiaries: Boolean = false,
    )

    private var header: Header? = null

    /** Mostra o cabeçalho, ou esconde-o com null. */
    fun show(newHeader: Header?) {
        val previous = header
        header = newHeader
        when {
            previous == null && newHeader != null -> notifyItemInserted(0)
            previous != null && newHeader == null -> notifyItemRemoved(0)
            newHeader != null && previous != newHeader -> notifyItemChanged(0)
        }
    }

    override fun getItemCount() = if (header == null) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        HeaderViewHolder(ItemDashboardHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: HeaderViewHolder, position: Int) {
        header?.let(holder::bind)
    }

    class HeaderViewHolder(private val binding: ItemDashboardHeaderBinding) : RecyclerView.ViewHolder(binding.root) {

        private val context: Context = binding.root.context

        fun bind(c: Header) {
            binding.tvDate.text = c.now.format(DATE_FORMAT)
            binding.tvGreeting.text = context.getString(textFor(Greeting.forHour(c.now.hour)), c.name)
            showState(c.summary.state)

            binding.tvTotal.text = number(c.summary.total)
            binding.tvHealthy.text = number(c.summary.healthy)
            binding.tvWarning.text = number(c.summary.warning)
            binding.tvDanger.text = number(c.summary.danger)
            binding.tvOffline.text = number(c.summary.offline)
            // Quase sempre a zero: só ocupa espaço quando há alguma colmeia sem comunicação.
            binding.cardOffline.isVisible = c.summary.offline > 0

            binding.tvListTitle.setText(
                if (c.allApiaries) R.string.dashboard_all_apiaries else R.string.dashboard_your_apiaries
            )
        }

        private fun textFor(greeting: Greeting) = when (greeting) {
            Greeting.GOOD_MORNING -> R.string.dashboard_good_morning
            Greeting.GOOD_AFTERNOON -> R.string.dashboard_good_afternoon
            Greeting.GOOD_EVENING -> R.string.dashboard_good_evening
        }

        private fun showState(state: ApiaryState) {
            val res = context.resources
            val (text, color) = when (state) {
                ApiaryState.Calm ->
                    context.getString(R.string.dashboard_all_calm) to R.color.status_healthy
                is ApiaryState.Warning ->
                    res.getQuantityString(R.plurals.dashboard_hives_warning, state.hives, state.hives) to R.color.status_warning
                is ApiaryState.Danger ->
                    res.getQuantityString(R.plurals.dashboard_hives_danger, state.hives, state.hives) to R.color.status_danger
            }
            binding.tvStatus.text = text
            binding.statusDot.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, color))
        }

        private fun number(n: Int) = String.format(Locale.getDefault(), "%d", n)
    }

    private companion object {
        /** A app só existe em português, por isso a data também, qualquer que seja a língua do telemóvel. */
        val DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Locale.forLanguageTag("pt-PT"))
    }
}
