package pt.uptomar.dam2026.apisfield.ui.about

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import pt.uptomar.dam2026.apisfield.BuildConfig
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ActivityAboutBinding
import pt.uptomar.dam2026.apisfield.databinding.ItemLibraryBinding
import pt.uptomar.dam2026.apisfield.ui.common.enableEdgeToEdgeWithVisibleIcons

/**
 * Ecrã **Sobre**, obrigatório pelas regras da UC.
 *
 * Identifica o trabalho (curso, unidade curricular, ano letivo e instituição), os autores
 * (n.º, nome e fotografia), a versão da app e as bibliotecas e código de terceiros usados,
 * com a respetiva origem. É aberto a partir do menu da barra superior da
 * [pt.uptomar.dam2026.apisfield.MainActivity].
 *
 * O conteúdo é fixo, por isso não há estado a guardar quando o ecrã roda: a posição do scroll
 * é reposta pelo próprio `ScrollView`, porque tem um id no layout.
 */
class AboutActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithVisibleIcons()
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        // A versão vem do versionName em app/build.gradle.kts, para nunca ficar desatualizada.
        binding.tvVersion.text = getString(R.string.about_version, BuildConfig.VERSION_NAME)
        showLibraries()
    }

    /**
     * Acrescenta à secção de bibliotecas uma linha por cada entrada das listas
     * `about_libraries_names` e `about_libraries_sources` de `strings.xml`.
     *
     * Usa-se um [android.widget.LinearLayout] em vez de um `RecyclerView` porque a lista é curta
     * e fixa: não há nada para reciclar.
     */
    private fun showLibraries() {
        val names = resources.getStringArray(R.array.about_libraries_names)
        val sources = resources.getStringArray(R.array.about_libraries_sources)
        // As duas listas têm de andar a par; se alguém acrescentar só a uma, falha logo ao abrir o ecrã.
        check(names.size == sources.size) {
            "Listas de bibliotecas com tamanhos diferentes: ${names.size} nomes e ${sources.size} origens"
        }

        names.zip(sources).forEach { (name, source) ->
            val row = ItemLibraryBinding.inflate(layoutInflater, binding.libraryList, true)
            row.tvName.text = name
            row.tvSource.text = source
            row.root.setOnClickListener { openInBrowser(source) }
        }
    }

    /**
     * Abre [url] na app de browser do dispositivo.
     *
     * Se não houver nenhuma app capaz de abrir ligações, o Android lança
     * [ActivityNotFoundException]; nesse caso mostra-se uma mensagem em vez de a app fechar.
     */
    private fun openInBrowser(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.about_error_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Seta de "voltar" da toolbar: fecha este ecrã e regressa à MainActivity que já está aberta.
     *
     * Não se usa `android:parentActivityName` no manifesto porque, com o modo de lançamento normal,
     * a MainActivity seria recriada e perdia-se o separador que estava escolhido.
     */
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /**
     * Com o ecrã de ponta a ponta (edge-to-edge), o conteúdo desenha-se por baixo das barras
     * do sistema. Aqui afasta-se a toolbar da barra de estado e o conteúdo da barra de navegação.
     * Os lados também contam: em modo paisagem a barra de navegação e o recorte da câmara
     * podem ficar à esquerda ou à direita.
     */
    private fun applySystemInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val insetMargins = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            binding.toolbar.updatePadding(left = insetMargins.left, top = insetMargins.top, right = insetMargins.right)
            binding.scrollAbout.updatePadding(left = insetMargins.left, right = insetMargins.right, bottom = insetMargins.bottom)
            insets
        }
    }
}
