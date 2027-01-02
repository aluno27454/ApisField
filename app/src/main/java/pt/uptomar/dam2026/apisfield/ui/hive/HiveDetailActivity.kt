package pt.uptomar.dam2026.apisfield.ui.hive

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.TextViewCompat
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
import pt.uptomar.dam2026.apisfield.databinding.ActivityHiveDetailBinding
import pt.uptomar.dam2026.apisfield.databinding.ItemSensorBinding
import pt.uptomar.dam2026.apisfield.domain.HiveThresholds
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.HiveHistory
import pt.uptomar.dam2026.apisfield.domain.model.HiveModel
import pt.uptomar.dam2026.apisfield.domain.model.HiveSensors
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus
import pt.uptomar.dam2026.apisfield.domain.model.SensorReading
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.LineChartView
import pt.uptomar.dam2026.apisfield.ui.common.UiState
import pt.uptomar.dam2026.apisfield.ui.common.color
import pt.uptomar.dam2026.apisfield.ui.common.backgroundColor
import pt.uptomar.dam2026.apisfield.ui.common.enableEdgeToEdgeWithVisibleIcons
import pt.uptomar.dam2026.apisfield.ui.common.timeOrDate
import pt.uptomar.dam2026.apisfield.ui.common.text
import pt.uptomar.dam2026.apisfield.ui.visits.VisitFormActivity
import pt.uptomar.dam2026.apisfield.ui.visits.VisitsActivity
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Detalhe de uma colmeia: estado, avisos e leituras, com as que estão fora do normal a vermelho.
 *
 * Abre-se com [intent]. A lógica está no [HiveDetailViewModel]; aqui só se desenha o estado.
 *
 * A ação Editar abre o [HiveFormActivity]. Se a colmeia mudar ou for apagada, devolve
 * [android.app.Activity.RESULT_OK], para o ecrã do apiário atualizar a lista.
 */
class HiveDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHiveDetailBinding

    private val appContainer get() = (application as ApisFieldApp).container

    private val hiveId get() = intent.getIntExtra(EXTRA_ID, 0)

    private val vm: HiveDetailViewModel by viewModels {
        viewModelFactory {
            initializer { HiveDetailViewModel(hiveId, appContainer.hiveRepository) }
        }
    }

    /** Volta do formulário: mostra a colmeia como ficou, ou fecha se foi apagada. */
    private val editHive = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        when (result.resultCode) {
            RESULT_OK -> {
                markChanged()
                vm.refresh()
            }
            HiveFormActivity.RESULT_DELETED -> {
                markChanged()
                finish()
            }
        }
    }

    /**
     * A colmeia foi editada aqui. Guarda-se ao rodar o ecrã porque o resultado da Activity não
     * sobrevive a isso, e sem ele a lista do apiário não se atualizava.
     */
    private var changed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithVisibleIcons()
        binding = ActivityHiveDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        // Título genérico: o nome da colmeia já aparece em grande no cartão, e sem título o TalkBack
        // não dizia em que ecrã se está.
        setTitle(R.string.hive_title)
        if (savedInstanceState?.getBoolean(STATE_CHANGED) == true) markChanged()

        binding.message.btnRetry.setOnClickListener { vm.refresh() }
        binding.btnHistoryRetry.setOnClickListener { vm.retryHistory() }
        binding.btnRegisterVisit.setOnClickListener {
            startActivity(VisitFormActivity.newVisit(this, intent.getIntExtra(EXTRA_ID, 0)))
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { vm.state.collect(::show) }
                launch { vm.history.collect(::showHistory) }
                // Se a sessão expirar aqui (401), fecha: a MainActivity, por baixo, volta ao login.
                launch {
                    appContainer.session.user.first { it == null }
                    finish()
                }
            }
        }
    }

    private fun show(state: ScreenUiState<Hive>) {
        val content = state.content
        binding.scroll.isVisible = content is UiState.Success
        binding.progress.isVisible = content is UiState.Loading
        // Sem ligação, o ecrã pode estar vazio e mesmo assim a atualizar: mostra-se a barra na mesma.
        binding.refreshProgress.isVisible = state.isRefreshing && (content is UiState.Success || state.isOffline)
        binding.offlineBanner.root.isVisible = state.isOffline
        binding.message.root.isVisible = content is UiState.Error

        when (content) {
            is UiState.Success -> showHive(content.data)
            is UiState.Error -> {
                binding.message.tvMessageTitle.setText(R.string.detail_error_title)
                binding.message.tvMessageText.setText(content.message)
            }
            // Uma colmeia ou existe ou dá erro: este ecrã nunca fica vazio.
            is UiState.Loading, is UiState.Empty -> Unit
        }

        state.notice?.let {
            showNotice(it)
            vm.noticeShown()
        }
    }

    private fun showHive(hive: Hive) {
        binding.tvName.text = hive.name
        // O apiário e, se houver, o nome do sítio: "Apiário do Nabão · Margem do Nabão, Tomar".
        val place = hive.location.label
        binding.tvPlace.text =
            if (place.isBlank()) hive.apiaryName else getString(R.string.detail_apiary_and_place, hive.apiaryName, place)

        binding.statusStripe.backgroundTintList = tint(hive.status.color())
        binding.tvStatus.setText(hive.status.text())
        binding.tvStatus.backgroundTintList = tint(hive.status.backgroundColor())
        TextViewCompat.setCompoundDrawableTintList(binding.tvStatus, tint(hive.status.color()))

        val pro = hive.model == HiveModel.PRO
        binding.tvModel.setText(if (pro) R.string.model_pro else R.string.model_starter)
        binding.tvModel.backgroundTintList = tint(if (pro) R.color.honey_light else R.color.light)

        val time = timeOrDate(hive.lastUpdate, Instant.now(), ZoneId.systemDefault())
        binding.tvUpdated.text = getString(R.string.detail_updated, time)
        binding.tvWaspNotice.isVisible = hive.sensors.waspDetected
        binding.tvOfflineNotice.isVisible = hive.status == HiveStatus.OFFLINE

        showSensors(hive.sensors)
        binding.btnOpenMap.setOnClickListener { openInMap(hive) }
        binding.btnViewVisits.setOnClickListener { startActivity(VisitsActivity.intent(this, hive)) }
    }

    private fun showSensors(s: HiveSensors) {
        binding.sensorTempInterior.show(
            R.string.sensor_temp_interior, getString(R.string.hive_temperature, s.tempInterior),
            getString(R.string.limit_max_temperature, HiveThresholds.TEMPERATURE_MAX)
                .takeIf { HiveThresholds.isTemperatureHigh(s.tempInterior) },
        )
        binding.sensorTempExterior.show(
            R.string.sensor_temp_exterior, getString(R.string.hive_temperature, s.tempExterior),
        )
        binding.sensorHumidity.show(
            R.string.sensor_humidity, getString(R.string.value_percentage, s.humidity.roundToInt()),
        )
        binding.sensorWeight.show(R.string.sensor_weight, getString(R.string.hive_weight, s.weight))
        // O modelo Starter não tem sensor de CO₂.
        binding.sensorCo2.root.isVisible = s.co2 != null
        s.co2?.let { co2 ->
            binding.sensorCo2.show(
                R.string.sensor_co2, getString(R.string.value_ppm, co2),
                getString(R.string.limit_max_ppm, HiveThresholds.CO2_MAX).takeIf { HiveThresholds.isCo2High(co2) },
            )
        }
        binding.sensorBattery.show(
            R.string.sensor_battery, getString(R.string.value_percentage, s.battery),
            getString(R.string.limit_min_percentage, HiveThresholds.BATTERY_MIN)
                .takeIf { HiveThresholds.isBatteryLow(s.battery) },
        )
        binding.sensorSignal.show(
            R.string.sensor_signal, getString(R.string.value_percentage, s.signal),
            getString(R.string.limit_min_percentage, HiveThresholds.SIGNAL_MIN)
                .takeIf { HiveThresholds.isSignalWeak(s.signal) },
        )
    }

    /** Gráficos dos últimos 7 dias, ou a mensagem que os substitui. */
    private fun showHistory(state: UiState<HiveHistory>) {
        binding.groupCharts.isVisible = state is UiState.Success
        binding.tvHistory.isVisible = state !is UiState.Success
        binding.btnHistoryRetry.isVisible = state is UiState.Error
        when (state) {
            is UiState.Loading -> binding.tvHistory.setText(R.string.loading)
            is UiState.Empty -> binding.tvHistory.setText(R.string.chart_empty)
            is UiState.Error -> binding.tvHistory.setText(state.message)
            is UiState.Success -> {
                showChart(binding.groupTemperature, binding.chartTemperature, state.data.temperature)
                showChart(binding.groupWeight, binding.chartWeight, state.data.weight)
                showChart(binding.groupCo2, binding.chartCo2, state.data.co2)
            }
        }
    }

    /** Sem nenhum valor, o gráfico não aparece. É o caso do CO₂ no modelo Starter, que não tem esse sensor. */
    private fun showChart(group: View, chart: LineChartView, readings: List<SensorReading>) {
        group.isVisible = readings.any { it.value != null }
        chart.show(readings)
        chart.contentDescription = getString(R.string.chart_description, chart.summary())
    }

    /**
     * Preenche a linha de um sensor. Com [limit], o valor fica a vermelho e o texto diz que limite
     * foi ultrapassado, para a informação não depender só da cor.
     */
    private fun ItemSensorBinding.show(@StringRes name: Int, value: String, limit: String? = null) {
        tvName.setText(name)
        tvValue.text = value
        tvLimit.text = limit
        tvLimit.isVisible = limit != null
        val color = if (limit != null) R.color.status_danger else R.color.dark
        tvValue.setTextColor(ContextCompat.getColor(this@HiveDetailActivity, color))
    }

    /**
     * Mostra o apiário da colmeia na app de mapas do telemóvel, com um intent `geo:`. A colmeia não
     * tem coordenadas próprias: a localização é a do apiário.
     *
     * Referência: https://developer.android.com/guide/components/intents-common#Maps
     */
    private fun openInMap(hive: Hive) {
        val (latitude, longitude) = hive.location
        val uri = "geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(hive.apiaryName)})".toUri()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.detail_no_map, Toast.LENGTH_LONG).show()
        }
    }

    private fun showNotice(@StringRes message: Int) =
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()

    private fun tint(color: Int) = ColorStateList.valueOf(ContextCompat.getColor(this, color))

    /** O ecrã que abriu este tem de voltar a pedir a lista. */
    private fun markChanged() {
        changed = true
        setResult(RESULT_OK)
    }

    /** Se a ligação voltou noutro ecrã, a faixa "Sem ligação" sai sem tocar em Atualizar (ver [onStop]). */
    override fun onStart() {
        super.onStart()
        vm.screenShown()
    }

    /** Rodar o telemóvel também passa por aqui, mas aí o ecrã não sai de vista. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) vm.screenHidden()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_CHANGED, changed)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_hive_detail, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.actionEdit -> {
            editHive.launch(HiveFormActivity.editIntent(this, hiveId))
            true
        }
        R.id.actionRefresh -> {
            vm.refresh()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    /** Seta de "voltar": fecha este ecrã e regressa ao que o abriu (painel ou alertas). */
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
        private const val EXTRA_ID = "id"
        private const val STATE_CHANGED = "changed"

        /** Intent para abrir o detalhe da colmeia [id], a usar nas colmeias de um apiário e nos alertas. */
        fun intent(context: Context, id: Int): Intent =
            Intent(context, HiveDetailActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
