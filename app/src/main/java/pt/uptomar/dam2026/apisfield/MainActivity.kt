package pt.uptomar.dam2026.apisfield

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.sync.SyncWorker
import pt.uptomar.dam2026.apisfield.databinding.ActivityMainBinding
import pt.uptomar.dam2026.apisfield.ui.about.AboutActivity
import pt.uptomar.dam2026.apisfield.ui.auth.LoginActivity
import pt.uptomar.dam2026.apisfield.ui.common.enableEdgeToEdgeWithVisibleIcons

/**
 * Ecrã principal da app, mostrado depois do login.
 *
 * Contém a barra superior (com o menu **Sobre** e **Terminar sessão**) e a barra de navegação
 * inferior com os três separadores: Painel, Visitas e Alertas. O conteúdo de cada
 * separador é um Fragment, trocado pelo Navigation Component segundo `res/navigation/nav_graph.xml`.
 * O separador Alertas tem um badge com o número de alertas por ler.
 *
 * Enquanto está visível, observa a sessão: se ela terminar (pelo menu ou por um 401 da API),
 * volta ao ecrã de login.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithVisibleIcons()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        setUpNavigation()
        returnToLoginWhenSessionEnds()
        keepUnreadBadgeUpdated()
    }

    /** Ao abrir a app ou voltar a ela, tenta logo enviar o que estiver por enviar. */
    override fun onStart() {
        super.onStart()
        SyncWorker.schedule(this)
    }

    private val container get() = (application as ApisFieldApp).container

    /**
     * Quando a sessão deixa de existir, abre o login e fecha este ecrã. Cobre o "Terminar sessão"
     * e o 401 da API (token expirado), tratado no AuthInterceptor.
     */
    private fun returnToLoginWhenSessionEnds() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.session.user.collect { user ->
                    if (user == null) {
                        container.alertRepository.clear()
                        startActivity(
                            Intent(this@MainActivity, LoginActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        )
                        finish()
                    }
                }
            }
        }
    }

    /**
     * Mostra no separador Alertas quantos faltam ler e pede-os à API sempre que a app abre ou volta
     * a ser mostrada. Se o pedido falhar, fica o último número conhecido: é só um indicador, e o
     * separador Alertas é que mostra o erro.
     */
    private fun keepUnreadBadgeUpdated() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Com o separador Alertas aberto, é ele que faz o pedido.
                if (binding.bottomNav.selectedItemId != R.id.alerts) {
                    launch { container.alertRepository.refresh() }
                }
                container.alertRepository.unreadCount.collect(::showUnreadBadge)
            }
        }
    }

    private fun showUnreadBadge(count: Int) {
        if (count == 0) {
            binding.bottomNav.removeBadge(R.id.alerts)
            return
        }
        binding.bottomNav.getOrCreateBadge(R.id.alerts).apply {
            number = count
            maxNumber = MAX_BADGE_NUMBER
            // Lido pelo TalkBack a seguir ao nome do separador.
            setContentDescriptionQuantityStringsResource(R.plurals.alerts_unread_badge)
        }
    }

    /**
     * Pede confirmação antes de terminar a sessão, para um toque acidental não obrigar a novo login.
     *
     * Terminar a sessão apaga os dados guardados no telemóvel. Se houver visitas
     * que ainda não chegaram à API, a mensagem diz quantas são, porque essas perdem-se.
     */
    private fun confirmLogout() {
        lifecycleScope.launch {
            val unsentCount = container.authRepository.unsentVisitCount()
            val message = buildString {
                append(getString(R.string.logout_message))
                if (unsentCount > 0) {
                    append("\n\n")
                    val warning = R.plurals.logout_unsent_warning
                    append(resources.getQuantityString(warning, unsentCount, unsentCount))
                }
            }
            MaterialAlertDialogBuilder(this@MainActivity)
                .setTitle(R.string.logout_title)
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.logout_confirm) { _, _ ->
                    lifecycleScope.launch { container.authRepository.logout() }
                }
                .show()
        }
    }

    /**
     * Liga a barra inferior e o título da toolbar ao [androidx.navigation.NavController].
     *
     * Os quatro separadores são destinos de topo, por isso a toolbar nunca mostra a seta de "voltar"
     * ao alternar entre eles.
     */
    private fun setUpNavigation() {
        // O NavHostFragment é obtido pelo FragmentManager porque, com FragmentContainerView,
        // o NavController ainda não existe quando a Activity é criada.
        val navHost = supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
        val navController = navHost.navController

        val topLevelDestinations = setOf(R.id.dashboard, R.id.visits, R.id.alerts)
        setupActionBarWithNavController(navController, AppBarConfiguration(topLevelDestinations))
        binding.bottomNav.setupWithNavController(navController)
    }

    /**
     * Com o ecrã de ponta a ponta (edge-to-edge), o conteúdo desenha-se por baixo das barras
     * do sistema. Aqui afastam-se a toolbar da barra de estado e a barra inferior da barra de gestos.
     */
    private fun applySystemInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.toolbar.updatePadding(top = bars.top)
            binding.bottomNav.updatePadding(bottom = bars.bottom)
            insets
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.actionAbout -> {
            startActivity(Intent(this, AboutActivity::class.java))
            true
        }
        R.id.actionLogout -> {
            confirmLogout()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private companion object {
        /** Acima disto o badge mostra "99+". */
        const val MAX_BADGE_NUMBER = 99
    }
}
