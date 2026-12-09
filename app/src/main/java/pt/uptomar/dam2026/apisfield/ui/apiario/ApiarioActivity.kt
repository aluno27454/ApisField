package pt.uptomar.dam2026.apisfield.ui.apiario

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ActivityApiarioBinding
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.ui.colmeia.HiveDetailActivity
import pt.uptomar.dam2026.apisfield.ui.common.EcraUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState
import pt.uptomar.dam2026.apisfield.ui.painel.ColmeiasAdapter

/**
 * Colmeias de um apiário, com o mesmo cartão do painel. Tocar numa abre o detalhe.
 *
 * Abre-se com [intent]. O nome e o local do apiário vêm no intent, para a toolbar aparecer logo,
 * sem esperar pela API. A lógica está no [ApiarioViewModel].
 */
class ApiarioActivity : AppCompatActivity() {

    private lateinit var binding: ActivityApiarioBinding

    private val appContainer get() = (application as ApisFieldApp).container

    private val vm: ApiarioViewModel by viewModels {
        viewModelFactory {
            initializer { ApiarioViewModel(this@ApiarioActivity.intent.getIntExtra(EXTRA_ID, 0), appContainer.hiveRepository) }
        }
    }

    private val colmeias = ColmeiasAdapter { colmeia ->
        startActivity(HiveDetailActivity.intent(this, colmeia.id))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityApiarioBinding.inflate(layoutInflater)
        setContentView(binding.root)
        aplicarMargensDoSistema()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = intent.getStringExtra(EXTRA_NOME).orEmpty()
        supportActionBar?.subtitle = intent.getStringExtra(EXTRA_LOCAL)?.takeIf { it.isNotBlank() }

        binding.lista.adapter = colmeias
        binding.mensagem.btnTentar.setOnClickListener { vm.atualizar() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { vm.estado.collect(::mostrar) }
                // Se a sessão expirar aqui (401), fecha: a MainActivity, por baixo, volta ao login.
                launch {
                    appContainer.sessao.utilizador.first { it == null }
                    finish()
                }
            }
        }
    }

    private fun mostrar(estado: EcraUiState<List<Hive>>) {
        val conteudo = estado.conteudo
        binding.lista.isVisible = conteudo is UiState.Success
        binding.progresso.isVisible = conteudo is UiState.Loading
        binding.progressoAtualizar.isVisible = estado.aAtualizar && conteudo is UiState.Success
        binding.mensagem.root.isVisible = conteudo is UiState.Empty || conteudo is UiState.Error

        when (conteudo) {
            is UiState.Loading -> Unit
            is UiState.Success -> colmeias.submitList(conteudo.data)
            is UiState.Empty -> {
                binding.mensagem.tvMensagemTitulo.setText(R.string.apiario_vazio_titulo)
                binding.mensagem.tvMensagemTexto.setText(R.string.apiario_vazio_texto)
                binding.mensagem.btnTentar.isVisible = false
            }
            is UiState.Error -> {
                binding.mensagem.tvMensagemTitulo.setText(R.string.apiario_erro_titulo)
                binding.mensagem.tvMensagemTexto.setText(conteudo.message)
                binding.mensagem.btnTentar.isVisible = true
            }
        }

        estado.aviso?.let {
            Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show()
            vm.avisoMostrado()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_atualizar, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != R.id.acaoAtualizar) return super.onOptionsItemSelected(item)
        vm.atualizar()
        return true
    }

    /** A seta da toolbar volta ao painel. */
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /** Afasta a toolbar da barra de estado e o fim da lista da barra de gestos (ecrã de ponta a ponta). */
    private fun aplicarMargensDoSistema() {
        val margemDaLista = binding.lista.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val m = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.toolbar.updatePadding(left = m.left, top = m.top, right = m.right)
            binding.corpo.updatePadding(left = m.left, right = m.right)
            binding.lista.updatePadding(bottom = margemDaLista + m.bottom)
            insets
        }
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_NOME = "nome"
        private const val EXTRA_LOCAL = "local"

        /** Intent para abrir as colmeias do [apiario]. */
        fun intent(context: Context, apiario: Apiary): Intent =
            Intent(context, ApiarioActivity::class.java)
                .putExtra(EXTRA_ID, apiario.id)
                .putExtra(EXTRA_NOME, apiario.name)
                .putExtra(EXTRA_LOCAL, apiario.label)
    }
}
