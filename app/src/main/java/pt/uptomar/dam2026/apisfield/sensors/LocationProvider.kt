package pt.uptomar.dam2026.apisfield.sensors

import kotlin.math.roundToInt

/**
 * Posição dada pelo GPS.
 *
 * @property latitude graus decimais (WGS 84).
 * @property longitude graus decimais (WGS 84).
 * @property accuracyMeters raio, em metros, dentro do qual a posição real está com 68 % de confiança;
 * `null` quando o Android não a sabe.
 */
data class GpsFix(val latitude: Double, val longitude: Double, val accuracyMeters: Float?) {

    /**
     * `true` se a precisão chega para guardar a posição de um apiário sem avisar o utilizador.
     * Com a "localização aproximada" (Android 12+) nunca chega, porque anda pelos 2 km; sem precisão
     * conhecida também não.
     */
    val isAccurate: Boolean get() = accuracyMeters != null && accuracyMeters <= MAX_GOOD_ACCURACY_METERS

    /**
     * Precisão arredondada ao metro, para mostrar "±8 m", ou `null` se não for conhecida.
     * Nunca é 0, que daria a ideia de exata.
     */
    val roundedAccuracyMeters: Int? get() = accuracyMeters?.roundToInt()?.coerceAtLeast(1)

    companion object {
        /** Acima disto o formulário avisa que a posição pode não ser a do apiário. */
        const val MAX_GOOD_ACCURACY_METERS = 30f
    }
}

/** Resultado de um pedido de localização. Cada caso tem uma mensagem própria no ecrã. */
sealed interface LocationOutcome {

    /** O GPS deu uma posição. */
    data class Found(val fix: GpsFix) : LocationOutcome

    /** O utilizador não deu a permissão de localização (pode escrever as coordenadas à mão). */
    data object PermissionDenied : LocationOutcome

    /** A localização do telemóvel está desligada nas definições. */
    data object LocationOff : LocationOutcome

    /** O GPS não respondeu a tempo (por exemplo, dentro de casa). */
    data object Unavailable : LocationOutcome

    companion object {

        /**
         * Decide o resultado. Só pergunta ao GPS ([readFix]) se houver permissão e a localização
         * estiver ligada. Fica separado do [FusedLocationProvider] para poder ser testado sem Android.
         *
         * @param readFix pede a posição ao GPS; devolve `null` se não houver nenhuma a tempo.
         */
        suspend fun resolve(
            hasPermission: Boolean,
            locationEnabled: Boolean,
            readFix: suspend () -> GpsFix?,
        ): LocationOutcome = when {
            !hasPermission -> PermissionDenied
            !locationEnabled -> LocationOff
            else -> readFix()?.let(::Found) ?: Unavailable
        }
    }
}

/**
 * Acesso ao GPS, partilhado pelo formulário dos apiários (#48) e pelas visitas (#16).
 *
 * Pede uma única posição de cada vez, quando o utilizador precisa dela, em vez de seguir a
 * localização continuamente: gasta menos bateria. Os ecrãs dependem desta interface e não do
 * [FusedLocationProvider], para os ViewModels poderem ser testados com uma posição falsa.
 */
interface LocationProvider {

    /** Pede a posição atual. Não pede a permissão: isso é feito pelo ecrã, antes de chamar. */
    suspend fun currentLocation(): LocationOutcome
}
