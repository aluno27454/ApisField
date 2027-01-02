package pt.uptomar.dam2026.apisfield.ui.visits

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ActivityVisitsBinding
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.ui.common.enableEdgeToEdgeWithVisibleIcons

/**
 * Visitas de uma colmeia, abertas a partir do detalhe dela com [intent].
 *
 * É só uma toolbar à volta do [VisitsFragment], o mesmo do separador Visitas. Num ecrã à parte, a
 * seta de "voltar" regressa à colmeia.
 */
class VisitsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVisitsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithVisibleIcons()
        binding = ActivityVisitsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        // Ao rodar o ecrã, o FragmentManager já repõe o Fragment sozinho.
        if (savedInstanceState == null) {
            supportFragmentManager.commit {
                replace(R.id.content, VisitsFragment::class.java, intent.getBundleExtra(EXTRA_FILTER))
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Se a sessão expirar aqui (401), fecha: a MainActivity, por baixo, volta ao login.
                (application as ApisFieldApp).container.session.user.first { it == null }
                finish()
            }
        }
    }

    /** A seta da toolbar volta à colmeia. */
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /** Afasta a toolbar e a lista das barras do sistema e do recorte da câmara (ecrã de ponta a ponta). */
    private fun applySystemInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val m = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.toolbar.updatePadding(left = m.left, top = m.top, right = m.right)
            binding.content.updatePadding(left = m.left, right = m.right, bottom = m.bottom)
            insets
        }
    }

    companion object {
        private const val EXTRA_FILTER = "filter"

        /** Intent para abrir as visitas da [hive]. */
        fun intent(context: Context, hive: Hive): Intent =
            Intent(context, VisitsActivity::class.java).putExtra(EXTRA_FILTER, VisitsFragment.ofHive(hive))
    }
}
