package pt.uptomar.dam2026.apisfield.ui.visits

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.core.os.bundleOf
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
import pt.uptomar.dam2026.apisfield.databinding.FragmentVisitsBinding
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.ui.common.UiState
import pt.uptomar.dam2026.apisfield.ui.common.submitKeepingTop

/**
 * Lista de visitas, com filtro por apiário e por colmeia. Tocar numa visita abre o detalhe.
 *
 * É o separador Visitas e também o conteúdo da [VisitsActivity], que o abre já filtrado por uma
 * colmeia ([ofHive]). A lógica está no [VisitsViewModel]; aqui só se desenha o estado.
 */
class VisitsFragment : Fragment(), MenuProvider {

    // Só existe entre onCreateView e onDestroyView, para não manter as Views em memória com o Fragment escondido.
    private var _binding: FragmentVisitsBinding? = null
    private val binding get() = _binding!!

    private val appContainer get() = (requireActivity().application as ApisFieldApp).container

    private val vm: VisitsViewModel by viewModels {
        viewModelFactory {
            initializer { VisitsViewModel(initialHive(), appContainer.visitRepository, appContainer.hiveRepository) }
        }
    }

    private val visits = VisitsAdapter { visit ->
        visit.localId?.let { startActivity(VisitDetailActivity.intent(requireContext(), it)) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVisitsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.adapter = visits
        binding.message.btnRetry.setOnClickListener { vm.refresh() }
        binding.btnSync.setOnClickListener { vm.syncNow() }
        // Com uma colmeia no filtro, a visita nova já vem com ela escolhida.
        binding.fabNewVisit.setOnClickListener {
            startActivity(VisitFormActivity.newVisit(requireContext(), vm.state.value.filter.hive?.id))
        }
        binding.btnApiary.setOnClickListener {
            val state = vm.state.value
            choose(R.string.filter_apiary, R.string.filter_all_apiaries, state.apiaries, state.filter.apiary, vm::selectApiary)
        }
        binding.btnHive.setOnClickListener {
            val state = vm.state.value
            choose(R.string.filter_hive, R.string.filter_all_hives, state.hives, state.filter.hive, vm::selectHive)
        }
        // Com RESUMED, a ação desaparece da toolbar ao mudar de separador.
        requireActivity().addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect(::show)
            }
        }
    }

    private fun show(state: VisitsUiState) {
        showFilters(state.filter)
        showUnsent(state)

        val content = state.screen.content
        binding.list.isVisible = content is UiState.Success
        binding.progress.isVisible = content is UiState.Loading
        binding.refreshProgress.isVisible = state.screen.isRefreshing && content is UiState.Success
        binding.message.root.isVisible = content is UiState.Empty || content is UiState.Error

        when (content) {
            is UiState.Loading -> Unit
            is UiState.Success -> binding.list.submitKeepingTop(visits, content.data)
            is UiState.Empty -> {
                binding.message.tvMessageTitle.setText(R.string.visits_empty_title)
                binding.message.tvMessageText.setText(
                    if (state.filter.isActive) R.string.visits_empty_filter_text else R.string.visits_empty_text,
                )
                binding.message.btnRetry.isVisible = false
            }
            is UiState.Error -> {
                binding.message.tvMessageTitle.setText(R.string.visits_error_title)
                binding.message.tvMessageText.setText(content.message)
                binding.message.btnRetry.isVisible = true
            }
        }

        state.screen.notice?.let {
            Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show()
            vm.noticeShown()
        }
    }

    /** Quantas visitas faltam enviar e quantas a API recusou. Sem nenhuma, a barra não aparece. */
    private fun showUnsent(state: VisitsUiState) {
        val (pending, rejected) = state.pendingCount to state.rejectedCount
        binding.syncBar.isVisible = pending > 0 || rejected > 0
        binding.tvUnsent.text = listOfNotNull(
            if (pending > 0) resources.getQuantityString(R.plurals.visits_pending, pending, pending) else null,
            if (rejected > 0) resources.getQuantityString(R.plurals.visits_rejected, rejected, rejected) else null,
        ).joinToString("\n")
        // As recusadas não se enviam outra vez iguais: só há botão para as pendentes.
        binding.btnSync.isVisible = pending > 0
        binding.btnSync.isEnabled = !state.isSyncing
        binding.btnSync.setText(if (state.isSyncing) R.string.submitting else R.string.visits_sync_now)
    }

    private fun showFilters(filter: VisitFilter) {
        val apiary = filter.apiary?.name ?: getString(R.string.filter_all_apiaries)
        val hive = filter.hive?.name ?: getString(R.string.filter_all_hives)
        binding.btnApiary.text = apiary
        binding.btnHive.text = hive
        // O leitor de ecrã diz também o que se está a filtrar: "Apiário: Todos os apiários".
        binding.btnApiary.contentDescription = getString(R.string.filter_description, getString(R.string.filter_apiary), apiary)
        binding.btnHive.contentDescription = getString(R.string.filter_description, getString(R.string.filter_hive), hive)
    }

    /** Diálogo para escolher uma das [options]. A primeira linha é [all], que tira o filtro. */
    private fun choose(
        @StringRes title: Int,
        @StringRes all: Int,
        options: List<FilterOption>,
        selected: FilterOption?,
        onChosen: (FilterOption?) -> Unit,
    ) {
        val names = listOf(getString(all)) + options.map { it.name }
        // Sem nada escolhido, indexOfFirst dá -1 e fica marcada a primeira linha.
        val checked = options.indexOfFirst { it.id == selected?.id } + 1
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setSingleChoiceItems(names.toTypedArray(), checked) { dialog, which ->
                onChosen(options.getOrNull(which - 1))
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) =
        menuInflater.inflate(R.menu.menu_refresh, menu)

    override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
        if (menuItem.itemId != R.id.actionRefresh) return false
        vm.refresh()
        return true
    }

    override fun onDestroyView() {
        // Solta o adapter, que de outra forma mantinha a RecyclerView em memória.
        binding.list.adapter = null
        super.onDestroyView()
        _binding = null
    }

    private fun initialHive(): FilterOption? {
        val args = arguments ?: return null
        if (!args.containsKey(ARG_HIVE_ID)) return null
        return FilterOption(args.getInt(ARG_HIVE_ID), args.getString(ARG_HIVE_NAME).orEmpty())
    }

    companion object {
        private const val ARG_HIVE_ID = "hiveId"
        private const val ARG_HIVE_NAME = "hiveName"

        /** Argumentos para abrir a lista só com as visitas da [hive]. */
        fun ofHive(hive: Hive): Bundle = bundleOf(ARG_HIVE_ID to hive.id, ARG_HIVE_NAME to hive.name)
    }
}
