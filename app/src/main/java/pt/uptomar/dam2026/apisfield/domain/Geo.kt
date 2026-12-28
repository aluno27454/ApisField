package pt.uptomar.dam2026.apisfield.domain

import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import java.io.Serializable
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Um ponto no mapa, em graus decimais (WGS 84). É [Serializable] para o formulário da visita o guardar. */
data class GeoPoint(val latitude: Double, val longitude: Double) : Serializable

/** O apiário mais próximo de um ponto e a que distância fica. */
data class NearestApiary(val apiary: Apiary, val distanceMeters: Double) {
    /** Está perto o suficiente para se dizer que o apicultor está neste apiário? */
    val isHere: Boolean get() = distanceMeters <= Geo.MAX_HERE_METERS
}

/** Distâncias no mapa. */
object Geo {

    /**
     * Até esta distância, considera-se que o apicultor está no apiário. Dá para o erro do GPS
     * (5 a 15 m) e para o tamanho do terreno.
     */
    const val MAX_HERE_METERS = 100.0

    /** Raio médio da Terra. */
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Distância em metros entre dois pontos, pela fórmula de Haversine, que trata a Terra como uma
     * esfera. O erro é inferior a 0,5 %: a 100 m, menos de meio metro.
     *
     * Referência: https://en.wikipedia.org/wiki/Haversine_formula
     */
    fun distanceMeters(from: GeoPoint, to: GeoPoint): Double {
        val fromLatitude = Math.toRadians(from.latitude)
        val toLatitude = Math.toRadians(to.latitude)
        val halfLatitude = (toLatitude - fromLatitude) / 2
        val halfLongitude = Math.toRadians(to.longitude - from.longitude) / 2

        val a = sin(halfLatitude).pow(2) + cos(fromLatitude) * cos(toLatitude) * sin(halfLongitude).pow(2)
        // Os arredondamentos podem dar um pouco mais do que 1 entre pontos opostos, e o asin dava NaN.
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(a.coerceAtMost(1.0)))
    }

    /** Está [here] a [MAX_HERE_METERS] ou menos deste apiário? */
    fun isAt(here: GeoPoint, apiary: Apiary): Boolean =
        distanceMeters(here, GeoPoint(apiary.latitude, apiary.longitude)) <= MAX_HERE_METERS

    /**
     * O apiário mais próximo de [here], por mais longe que esteja (ver [NearestApiary.isHere]), ou
     * null se não houver apiários. Em caso de empate, fica o primeiro da lista.
     */
    fun nearestApiary(here: GeoPoint, apiaries: List<Apiary>): NearestApiary? =
        apiaries
            .map { NearestApiary(it, distanceMeters(here, GeoPoint(it.latitude, it.longitude))) }
            .minByOrNull { it.distanceMeters }
}
