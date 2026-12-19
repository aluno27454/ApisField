package pt.uptomar.dam2026.apisfield.ui.alerts

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.FragmentAlertsBinding
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState
import pt.uptomar.dam2026.apisfield.ui.hive.HiveDetailActivity

/**
 * Separador Alertas: o que se passou nas colmeias, do mais recente para o mais antigo.
 * Tocar num alerta marca-o como lido e abre o detalhe da colmeia. Na toolbar dá para os marcar todos.
 *
 * A lógica está no [AlertsViewModel]; aqui só se desenha o estado.
 */
class AlertsFragment : Fragment(), MenuProvider {

    // Só existe entre onCreateView e onDestroyView, para não manter as Views em memória com o Fragment escondido.
    private var _binding: FragmentAlertsBinding? = null
    private val binding get() = _binding!!

    private val appContainer get() = (requireActivity().application as ApisFieldApp).container

    private val vm: AlertsViewModel by viewModels {
        viewModelFactory { initializer { AlertsViewModel(appContainer.alertRepository) } }
    }

    private val alerts = AlertsAdapter { alert ->
        vm.markAsRead(alert)
        startActivity(HiveDetailActivity.intent(requireContext(), alert.hiveId))
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAlertsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.adapter = alerts
        binding.message.btnRetry.setOnClickListener { vm.refresh() }
        // Com RESUMED, a ação desaparece da toolbar ao mudar de separador.
        requireActivity().addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect(::show)
            }
        }
    }

    /** Atualiza ao voltar ao separador. Na primeira vez não repete o pedido que o ViewModel já fez. */
    override fun onStart() {
        super.onStart()
        vm.refresh()
    }

    private fun show(state: ScreenUiState<List<Alert>>) {
        val content = state.content
        binding.list.isVisible = content is UiState.Success
        binding.progress.isVisible = content is UiState.Loading
        binding.refreshProgress.isVisible = state.isRefreshing && content is UiState.Success
        binding.message.root.isVisible = content is UiState.Empty || content is UiState.Error

        when (content) {
            is UiState.Loading -> Unit
            is UiState.Success -> alerts.submitList(content.data)
            is UiState.Empty -> {
                binding.message.tvMessageTitle.setText(R.string.alerts_empty_title)
                binding.message.tvMessageText.setText(R.string.alerts_empty_text)
                binding.message.btnRetry.isVisible = false
            }
            is UiState.Error -> {
                binding.message.tvMessageTitle.setText(R.string.alerts_error_title)
                binding.message.tvMessageText.setText(content.message)
                binding.message.btnRetry.isVisible = true
            }
        }

        // Mostra ou esconde a ação "Marcar todos como lidos" (ver onPrepareMenu).
        requireActivity().invalidateMenu()

        state.notice?.let {
            Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show()
            vm.noticeShown()
        }
    }

    override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) =
        menuInflater.inflate(R.menu.menu_alerts, menu)

    override fun onPrepareMenu(menu: Menu) {
        val content = vm.state.value.content
        menu.findItem(R.id.actionMarkAllRead)?.isVisible =
            content is UiState.Success && content.data.any { !it.read }
    }

    override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
        R.id.actionRefresh -> {
            vm.refresh()
            true
        }
        R.id.actionMarkAllRead -> {
            confirmMarkAllRead()
            true
        }
        else -> false
    }

    /** Pede confirmação, porque não há forma de voltar a pôr os alertas por ler. */
    private fun confirmMarkAllRead() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.alerts_mark_all_title)
            .setMessage(R.string.alerts_mark_all_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.alerts_mark_all_confirm) { _, _ -> vm.markAllAsRead() }
            .show()
    }

    override fun onDestroyView() {
        // Solta o adapter, que de outra forma mantinha a RecyclerView em memória.
        binding.list.adapter = null
        super.onDestroyView()
        _binding = null
    }
}
