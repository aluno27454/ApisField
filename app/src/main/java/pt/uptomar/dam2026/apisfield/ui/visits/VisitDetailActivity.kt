package pt.uptomar.dam2026.apisfield.ui.visits

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.annotation.StringRes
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ActivityVisitDetailBinding
import pt.uptomar.dam2026.apisfield.databinding.ItemPhotoBinding
import pt.uptomar.dam2026.apisfield.databinding.ItemSensorBinding
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import pt.uptomar.dam2026.apisfield.domain.model.VisitPhoto
import pt.uptomar.dam2026.apisfield.ui.common.dateAndTime
import java.time.ZoneId
import pt.uptomar.dam2026.apisfield.ui.common.enableEdgeToEdgeWithVisibleIcons

/**
 * Detalhe de uma visita, com a ação de a apagar.
 *
 * Abre-se com [intent]. A lógica está no [VisitDetailViewModel]; aqui só se desenha o estado.
 */
class VisitDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVisitDetailBinding

    private val appContainer get() = (application as ApisFieldApp).container

    /** Fotografias que estão desenhadas, para só as desenhar outra vez quando mudam. */
    private var shownPhotos: List<VisitPhoto>? = null

    private val vm: VisitDetailViewModel by viewModels {
        viewModelFactory {
            initializer {
                VisitDetailViewModel(this@VisitDetailActivity.intent.getLongExtra(EXTRA_LOCAL_ID, 0), appContainer.visitRepository)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithVisibleIcons()
        binding = ActivityVisitDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { vm.state.collect(::show) }
                // Se a sessão expirar aqui (401), fecha: a MainActivity, por baixo, volta ao login.
                launch {
                    appContainer.session.user.first { it == null }
                    finish()
                }
            }
        }
    }

    private fun show(state: VisitDetailUiState) {
        if (state.isGone) {
            finish()
            return
        }
        binding.scroll.isVisible = state.visit != null
        binding.deleteProgress.isVisible = state.isDeleting
        state.visit?.let(::showVisit)
        // Mostra ou esconde a ação de apagar (ver onPrepareOptionsMenu).
        invalidateOptionsMenu()

        state.notice?.let {
            Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show()
            vm.noticeShown()
        }
    }

    private fun showVisit(visit: Visit) {
        binding.tvHive.text = visit.hiveName
        binding.tvDate.text = dateAndTime(visit.date, ZoneId.systemDefault())

        val sync = visit.syncState.text()
        binding.tvSync.isVisible = sync != null
        binding.tvSync.text = when {
            sync == null -> null
            visit.syncError != null -> getString(R.string.visit_rejected_reason, visit.syncError)
            else -> getString(sync)
        }

        binding.rowQueen.show(R.string.visit_queen_seen, getString(if (visit.queenSeen) R.string.yes else R.string.no))
        binding.rowBrood.show(R.string.visit_brood_label, getString(visit.broodLevel.text()))
        binding.rowTemperament.show(R.string.visit_temperament, getString(visit.temperament.text()))
        binding.rowPhotos.show(R.string.visit_photos_label, visit.photoCount.toString())

        // A localização é opcional: sem GPS, a visita guarda-se na mesma.
        val hasLocation = visit.latitude != null && visit.longitude != null
        binding.rowLocation.root.isVisible = hasLocation
        if (hasLocation) {
            binding.rowLocation.show(
                R.string.visit_location, getString(R.string.visit_coordinates, visit.latitude, visit.longitude),
            )
        }

        binding.tvTreatment.text = visit.treatment.orNone()
        binding.tvNotes.text = visit.notes.orNone()
        showPhotos(visit.photos)
    }

    private fun showPhotos(photos: List<VisitPhoto>) {
        binding.tvPhotosTitle.isVisible = photos.isNotEmpty()
        if (photos == shownPhotos) return
        shownPhotos = photos
        binding.photos.removeAllViews()
        photos.forEachIndexed { index, photo ->
            val image = ItemPhotoBinding.inflate(layoutInflater, binding.photos, false).root
            binding.photos.addView(image)
            image.contentDescription = getString(R.string.visit_photo_description, index + 1, photos.size)
            image.showPhoto(photo)
        }
    }

    private fun String?.orNone() = if (isNullOrBlank()) getString(R.string.visit_none) else this

    /** As linhas do detalhe usam o layout das dos sensores, sem o limite. */
    private fun ItemSensorBinding.show(@StringRes name: Int, value: String) {
        tvName.setText(name)
        tvValue.text = value
        tvLimit.isVisible = false
    }

    /** Pede confirmação. A mensagem muda numa visita por enviar, que não existe em mais lado nenhum. */
    private fun confirmDelete() {
        val visit = vm.state.value.visit ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.visit_delete_title)
            .setMessage(if (visit.id == null) R.string.visit_delete_unsent_message else R.string.visit_delete_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> vm.delete() }
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_visit_detail, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val state = vm.state.value
        val canChange = state.visit != null && !state.isDeleting
        menu.findItem(R.id.actionEdit).isVisible = canChange
        menu.findItem(R.id.actionDelete).isVisible = canChange
        return super.onPrepareOptionsMenu(menu)
    }

    /** Editar abre o formulário; ao voltar, o detalhe já mostra as alterações, porque lê do Room. */
    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.actionEdit -> {
            startActivity(VisitFormActivity.edit(this, intent.getLongExtra(EXTRA_LOCAL_ID, 0)))
            true
        }
        R.id.actionDelete -> {
            confirmDelete()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    /** A seta da toolbar volta à lista. */
    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /** Afasta a toolbar e o conteúdo das barras do sistema e do recorte da câmara (ecrã de ponta a ponta). */
    private fun applySystemInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val m = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.toolbar.updatePadding(left = m.left, top = m.top, right = m.right)
            binding.body.updatePadding(left = m.left, right = m.right)
            binding.scroll.updatePadding(bottom = m.bottom)
            insets
        }
    }

    companion object {
        private const val EXTRA_LOCAL_ID = "localId"

        /** Intent para abrir a visita com o id [localId] no telemóvel. */
        fun intent(context: Context, localId: Long): Intent =
            Intent(context, VisitDetailActivity::class.java).putExtra(EXTRA_LOCAL_ID, localId)
    }
}
