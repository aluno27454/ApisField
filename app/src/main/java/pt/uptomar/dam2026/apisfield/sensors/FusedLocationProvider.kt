package pt.uptomar.dam2026.apisfield.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * [LocationProvider] com o Fused Location Provider dos Google Play Services, que junta o GPS,
 * o Wi-Fi e as antenas para dar a melhor posição com pouco gasto de bateria.
 *
 * Referência: https://developer.android.com/develop/sensors-and-location/location/retrieve-current
 *
 * @param context contexto da aplicação (nunca o de uma Activity, para não a manter em memória).
 * @param timeoutMillis quanto tempo esperar pelo GPS antes de desistir.
 */
class FusedLocationProvider(
    private val context: Context,
    private val timeoutMillis: Long = TIMEOUT_MILLIS,
) : LocationProvider {

    private val client = LocationServices.getFusedLocationProviderClient(context)

    override suspend fun currentLocation(): LocationOutcome = LocationOutcome.resolve(
        hasPermission = hasPermission(),
        locationEnabled = locationEnabled(),
        readFix = ::readFix,
    )

    /** Chega a localização aproximada: a precisão fraca é avisada no ecrã ([GpsFix.isAccurate]). */
    private fun hasPermission() =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    private fun locationEnabled(): Boolean {
        val manager = context.getSystemService(LocationManager::class.java) ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    /**
     * Pede uma posição nova (ou uma com menos de [MAX_AGE_MILLIS]). Se a coroutine for cancelada,
     * por exemplo porque o utilizador saiu do ecrã, o pedido ao GPS também é cancelado.
     */
    @SuppressLint("MissingPermission") // A permissão é verificada em hasPermission(), antes de chegar aqui.
    private suspend fun readFix(): GpsFix? = withTimeoutOrNull(timeoutMillis) {
        suspendCancellableCoroutine { continuation ->
            val cancellation = CancellationTokenSource()
            val request = CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                .setMaxUpdateAgeMillis(MAX_AGE_MILLIS)
                .setDurationMillis(timeoutMillis)
                .build()

            client.getCurrentLocation(request, cancellation.token)
                .addOnSuccessListener { location ->
                    // Sem hasAccuracy(), o accuracy vem a 0, que pareceria uma posição perfeita.
                    val fix = location?.let {
                        GpsFix(it.latitude, it.longitude, if (it.hasAccuracy()) it.accuracy else null)
                    }
                    if (continuation.isActive) continuation.resume(fix)
                }
                .addOnFailureListener {
                    if (continuation.isActive) continuation.resume(null)
                }
            continuation.invokeOnCancellation { cancellation.cancel() }
        }
    }

    private companion object {
        /** Ao ar livre o GPS costuma responder em poucos segundos; dentro de casa pode nunca responder. */
        const val TIMEOUT_MILLIS = 15_000L

        /** Uma posição com até 10 s ainda serve: o apicultor está parado no apiário. */
        const val MAX_AGE_MILLIS = 10_000L
    }
}
