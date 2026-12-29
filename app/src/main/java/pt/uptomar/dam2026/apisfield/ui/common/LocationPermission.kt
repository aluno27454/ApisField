package pt.uptomar.dam2026.apisfield.ui.common

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import pt.uptomar.dam2026.apisfield.R

/** Que localização o utilizador deixa a app usar. A aproximada pode errar 2 km. */
enum class LocationAccess { EXACT, APPROXIMATE, DENIED }

/**
 * Pede a permissão de localização, no formulário do apiário e no da visita. Tem de ser criada com a
 * Activity (numa propriedade), porque o Android só aceita registar pedidos antes de ela arrancar.
 *
 * @param onAnswer o que fazer com a resposta.
 */
class LocationPermission(
    private val activity: AppCompatActivity,
    private val onAnswer: (LocationAccess) -> Unit,
) {
    private val request =
        activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onAnswer(access()) }

    /**
     * Com a localização exata, responde logo. Sem ela, explica primeiro para que serve e só depois
     * mostra o pedido do Android. Quem só deu a aproximada recebe outra vez o pedido, onde o Android
     * oferece a exata. Se o utilizador já recusou de vez, o Android responde logo que não.
     */
    fun ask() {
        if (access() == LocationAccess.EXACT) {
            onAnswer(LocationAccess.EXACT)
            return
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.location_permission_title)
            .setMessage(R.string.location_permission_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.location_permission_continue) { _, _ ->
                request.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            .show()
    }

    private fun access() = when {
        has(Manifest.permission.ACCESS_FINE_LOCATION) -> LocationAccess.EXACT
        has(Manifest.permission.ACCESS_COARSE_LOCATION) -> LocationAccess.APPROXIMATE
        else -> LocationAccess.DENIED
    }

    private fun has(permission: String) =
        ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED
}
