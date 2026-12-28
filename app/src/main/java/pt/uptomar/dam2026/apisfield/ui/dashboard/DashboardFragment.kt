package pt.uptomar.dam2026.apisfield.ui.dashboard

import android.app.Activity
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.ConcatAdapter
import com.google.android.material.snackbar.Snackbar
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.FragmentDashboardBinding
import pt.uptomar.dam2026.apisfield.domain.firstName
import pt.uptomar.dam2026.apisfield.domain.model.Role
import pt.uptomar.dam2026.apisfield.ui.apiary.ApiaryActivity
import pt.uptomar.dam2026.apisfield.ui.apiary.ApiaryFormActivity
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Painel: o estado das colmeias à primeira vista, com o resumo e a lista de apiários. Tocar num
 * apiário abre as suas colmeias ([ApiaryActivity]); o botão "Novo apiário" abre o
 * [ApiaryFormActivity]. Quando um deles muda algum apiário, a lista volta a ser pedida.
 *
 * A lógica está no [DashboardViewModel]; aqui só se desenha o estado.
 */
class DashboardFragment : Fragment(), MenuProvider {

    // Só existe entre onCreateView e onDestroyView, para não manter as Views em memória com o Fragment escondido.
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private val appContainer get() = (requireActivity().application as ApisFieldApp).container

    private val vm: DashboardViewModel by viewModels {
        viewModelFactory { initializer { DashboardViewModel(appContainer.hiveRepository, appContainer.apiaryRepository) } }
    }

    private val header = HeaderAdapter()
    /** Abre um ecrã que pode mudar os apiários; se mudar (RESULT_OK), atualiza a lista. */
    private val openAndRefresh = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) vm.refresh()
    }

    private val apiaries = ApiariesAdapter { apiary ->
        openAndRefresh.launch(ApiaryActivity.intent(requireContext(), apiary))
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.adapter = ConcatAdapter(header, apiaries)
        binding.message.btnRetry.setOnClickListener { vm.refresh() }
        binding.fabNewApiary.setOnClickListener {
            openAndRefresh.launch(ApiaryFormActivity.intent(requireContext()))
        }
        // Com RESUMED, a ação desaparece da toolbar ao mudar de separador.
        requireActivity().addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect(::show)
            }
        }
    }

    private fun show(state: ScreenUiState<DashboardData>) {
        val content = state.content
        binding.list.isVisible = content is UiState.Success
        binding.progress.isVisible = content is UiState.Loading
        // Sem ligação, o ecrã pode estar vazio e mesmo assim a atualizar: mostra-se a barra na mesma.
        binding.refreshProgress.isVisible = state.isRefreshing && (content is UiState.Success || state.isOffline)
        binding.offlineBanner.root.isVisible = state.isOffline
        binding.message.root.isVisible = content is UiState.Empty || content is UiState.Error

        when (content) {
            is UiState.Loading -> Unit
            is UiState.Success -> showData(content.data)
            is UiState.Empty -> {
                binding.message.tvMessageTitle.setText(R.string.dashboard_empty_title)
                binding.message.tvMessageText.setText(R.string.dashboard_empty_text)
                binding.message.btnRetry.isVisible = false
            }
            is UiState.Error -> {
                binding.message.tvMessageTitle.setText(R.string.dashboard_error_title)
                binding.message.tvMessageText.setText(content.message)
                binding.message.btnRetry.isVisible = true
            }
        }

        state.notice?.let {
            Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show()
            vm.noticeShown()
        }
    }

    private fun showData(data: DashboardData) {
        val user = appContainer.session.user.value
        val name = firstName(user?.name.orEmpty())
        val admin = user?.role == Role.ADMIN
        // Só a hora conta. Com os segundos, o cabeçalho seria sempre "diferente" e piscava a cada atualização.
        val now = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS)
        header.show(HeaderAdapter.Header(name, now, data.summary, admin))
        apiaries.submitList(data.apiaries)
    }

    override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) =
        menuInflater.inflate(R.menu.menu_refresh, menu)

    override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
        if (menuItem.itemId != R.id.actionRefresh) return false
        vm.refresh()
        return true
    }

    /** O painel deixou de estar à vista (outro separador ou outro ecrã por cima). */
    private var wasStopped = false

    override fun onStop() {
        super.onStop()
        wasStopped = true
    }

    /**
     * Ao voltar ao painel (não ao abri-lo, nem ao rodar o ecrã), se a ligação voltou entretanto, a
     * faixa "Sem ligação" sai sem ser preciso tocar em Atualizar.
     */
    override fun onStart() {
        super.onStart()
        if (wasStopped) vm.refreshIfOffline()
    }

    override fun onDestroyView() {
        // Solta os adapters, que de outra forma mantinham a RecyclerView em memória.
        binding.list.adapter = null
        super.onDestroyView()
        _binding = null
    }
}
