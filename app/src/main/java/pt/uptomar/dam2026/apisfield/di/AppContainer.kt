package pt.uptomar.dam2026.apisfield.di

import android.content.Context
import pt.uptomar.dam2026.apisfield.BuildConfig
import pt.uptomar.dam2026.apisfield.data.local.AppDatabase
import pt.uptomar.dam2026.apisfield.data.local.SessionStore
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.createApiService
import pt.uptomar.dam2026.apisfield.data.repository.AlertRepository
import pt.uptomar.dam2026.apisfield.data.repository.AlertRepositoryImpl
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepository
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepositoryImpl
import pt.uptomar.dam2026.apisfield.data.repository.AuthRepository
import pt.uptomar.dam2026.apisfield.data.repository.AuthRepositoryImpl
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepositoryImpl
import pt.uptomar.dam2026.apisfield.sensors.FusedLocationProvider
import pt.uptomar.dam2026.apisfield.sensors.LocationProvider

/**
 * Contentor de dependências da app (injeção de dependências manual).
 *
 * Em vez de usar uma framework como o Hilt, as dependências partilhadas são criadas aqui,
 * uma única vez, e os ecrãs vão buscá-las através de `(application as ApisFieldApp).container`.
 * Assim fica explícito quem cria o quê.
 *
 * Referência: https://developer.android.com/training/dependency-injection/manual
 *
 * As próximas funcionalidades acrescentam aqui os outros repositórios.
 *
 * @param appContext contexto da aplicação (nunca o de uma Activity, para não a manter em memória).
 */
class AppContainer(private val appContext: Context) {

    /** Sessão do utilizador (token e dados), guardada no dispositivo. */
    val sessao: SessionStore by lazy { SessionStore(appContext) }

    /**
     * Cliente da API. O endereço depende do tipo de build (ver app/build.gradle.kts) e os
     * pedidos só são escritos no Logcat em debug. Cada pedido leva o token da [sessao]; se a API
     * responder 401, a sessão termina e a MainActivity volta ao login.
     */
    val api: ApiService by lazy {
        createApiService(
            baseUrl = BuildConfig.API_BASE_URL,
            tokenProvider = { sessao.token },
            registarPedidos = BuildConfig.DEBUG,
            aoSessaoExpirar = { sessao.limpar() },
        )
    }

    val authRepository: AuthRepository by lazy { AuthRepositoryImpl(api, sessao, baseDados) }

    /**
     * Base de dados local (apiários e colmeias em cache, e visitas por enviar).
     * Só é aberta na primeira vez que alguém a pede (`by lazy`), e depois é sempre a mesma.
     */
    val baseDados: AppDatabase by lazy { AppDatabase.criar(appContext) }

    /** Apiários da API, com a última lista guardada na [baseDados]. */
    val apiaryRepository: ApiaryRepository by lazy { ApiaryRepositoryImpl(api, baseDados.apiarios()) }

    /** Colmeias da API, com a última lista guardada na [baseDados]. */
    val hiveRepository: HiveRepository by lazy { HiveRepositoryImpl(api, baseDados.colmeias()) }

    /** Alertas das colmeias, só da API. */
    val alertRepository: AlertRepository by lazy { AlertRepositoryImpl(api) }

    /** GPS, partilhado pelo formulário dos apiários e pelas visitas. */
    val locationProvider: LocationProvider by lazy { FusedLocationProvider(appContext) }
}
