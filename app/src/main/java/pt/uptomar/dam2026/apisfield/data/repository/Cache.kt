package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.CancellationException

/**
 * Grava uma lista acabada de chegar da API na cache do Room, sem deixar que uma falha a gravar
 * (ex.: disco cheio) estrague um pedido que correu bem.
 *
 * A cache é só uma cópia para quando não há rede: se a gravação falhar, a transação do DAO deixa
 * lá a lista anterior, e o ecrã mostra na mesma a lista nova.
 */
internal suspend fun gravarNaCache(gravar: suspend () -> Unit) {
    try {
        gravar()
    } catch (e: CancellationException) {
        // Uma coroutine cancelada não é uma falha da cache: deixa-se seguir, como no safeApiCall.
        throw e
    } catch (e: Exception) {
        // A lista nova não fica guardada, e não há mais nada a fazer.
    }
}
