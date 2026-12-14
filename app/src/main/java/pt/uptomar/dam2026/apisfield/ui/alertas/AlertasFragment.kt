package pt.uptomar.dam2026.apisfield.ui.alertas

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
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.FragmentAlertasBinding
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.ui.colmeia.HiveDetailActivity
import pt.uptomar.dam2026.apisfield.ui.common.EcraUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Separador Alertas: o que se passou nas colmeias, do mais recente para o mais antigo.
 * Tocar num alerta marca-o como lido e abre o detalhe da colmeia.
 *
 * A lógica está no [AlertasViewModel]; aqui só se desenha o estado.
 */
class AlertasFragment : Fragment(), MenuProvider {

    // Só existe entre onCreateView e onDestroyView (ver EmConstrucaoFragment).
    private var _binding: FragmentAlertasBinding? = null
    private val binding get() = _binding!!

    private val appContainer get() = (requireActivity().application as ApisFieldApp).container

    private val vm: AlertasViewModel by viewModels {
        viewModelFactory { initializer { AlertasViewModel(appContainer.alertRepository) } }
    }

    private val alertas = AlertasAdapter { alerta ->
        vm.marcarComoLido(alerta)
        startActivity(HiveDetailActivity.intent(requireContext(), alerta.hiveId))
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAlertasBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.lista.adapter = alertas
        binding.mensagem.btnTentar.setOnClickListener { vm.atualizar() }
        // Com RESUMED, a ação desaparece da toolbar ao mudar de separador.
        requireActivity().addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.estado.collect(::mostrar)
            }
        }
    }

    private fun mostrar(estado: EcraUiState<List<Alert>>) {
        val conteudo = estado.conteudo
        binding.lista.isVisible = conteudo is UiState.Success
        binding.progresso.isVisible = conteudo is UiState.Loading
        binding.progressoAtualizar.isVisible = estado.aAtualizar && conteudo is UiState.Success
        binding.mensagem.root.isVisible = conteudo is UiState.Empty || conteudo is UiState.Error

        when (conteudo) {
            is UiState.Loading -> Unit
            is UiState.Success -> alertas.submitList(conteudo.data)
            is UiState.Empty -> {
                binding.mensagem.tvMensagemTitulo.setText(R.string.alertas_vazio_titulo)
                binding.mensagem.tvMensagemTexto.setText(R.string.alertas_vazio_texto)
                binding.mensagem.btnTentar.isVisible = false
            }
            is UiState.Error -> {
                binding.mensagem.tvMensagemTitulo.setText(R.string.alertas_erro_titulo)
                binding.mensagem.tvMensagemTexto.setText(conteudo.message)
                binding.mensagem.btnTentar.isVisible = true
            }
        }

        estado.aviso?.let {
            Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show()
            vm.avisoMostrado()
        }
    }

    override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) =
        menuInflater.inflate(R.menu.menu_atualizar, menu)

    override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
        if (menuItem.itemId != R.id.acaoAtualizar) return false
        vm.atualizar()
        return true
    }

    override fun onDestroyView() {
        // Solta o adapter, que de outra forma mantinha a RecyclerView em memória.
        binding.lista.adapter = null
        super.onDestroyView()
        _binding = null
    }
}
