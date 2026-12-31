package pt.uptomar.dam2026.apisfield.di

import android.content.Context
import coil3.SingletonImageLoader
import okhttp3.OkHttpClient
import pt.uptomar.dam2026.apisfield.BuildConfig
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.data.local.AppDatabase
import pt.uptomar.dam2026.apisfield.data.local.SessionStore
import pt.uptomar.dam2026.apisfield.data.photos.JpegReducer
import pt.uptomar.dam2026.apisfield.data.photos.PhotoStore
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.createApiService
import pt.uptomar.dam2026.apisfield.data.remote.createHttpClient
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.AlertRepository
import pt.uptomar.dam2026.apisfield.data.repository.AlertRepositoryImpl
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepository
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepositoryImpl
import pt.uptomar.dam2026.apisfield.data.repository.AuthRepository
import pt.uptomar.dam2026.apisfield.data.repository.AuthRepositoryImpl
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepositoryImpl
import pt.uptomar.dam2026.apisfield.data.repository.VisitRepository
import pt.uptomar.dam2026.apisfield.data.repository.VisitRepositoryImpl
import pt.uptomar.dam2026.apisfield.data.sync.SyncWorker
import pt.uptomar.dam2026.apisfield.sensors.FusedLocationProvider
import pt.uptomar.dam2026.apisfield.sensors.LocationProvider
import java.io.File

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
    val session: SessionStore by lazy { SessionStore(appContext) }

    /**
     * Cliente HTTP da API. Os pedidos só são escritos no Logcat em debug. Cada pedido leva o token
     * da [session]; se a API responder 401, a sessão termina e a MainActivity volta ao login.
     */
    val httpClient: OkHttpClient by lazy {
        createHttpClient(
            tokenProvider = { session.token },
            logRequests = BuildConfig.DEBUG,
            onSessionExpired = { session.clear() },
        )
    }

    /** Rotas da API. O endereço depende do tipo de build (ver app/build.gradle.kts). */
    val api: ApiService by lazy { createApiService(BuildConfig.API_BASE_URL, httpClient) }

    /** Ficheiros das fotografias das visitas. */
    val photoStore: PhotoStore by lazy {
        PhotoStore(
            savedDir = File(appContext.filesDir, "fotos"),
            draftDir = File(appContext.filesDir, "rascunhos"),
            reducer = JpegReducer,
            clearImageCache = {
                val loader = SingletonImageLoader.get(appContext)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            },
        )
    }

    val authRepository: AuthRepository by lazy { AuthRepositoryImpl(api, session, database, photoStore) }

    /**
     * Base de dados local (apiários e colmeias em cache, e visitas por enviar).
     * Só é aberta na primeira vez que alguém a pede (`by lazy`), e depois é sempre a mesma.
     */
    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    /** Apiários da API, com a última lista guardada na [database]. */
    val apiaryRepository: ApiaryRepository by lazy { ApiaryRepositoryImpl(api, database.apiaries()) }

    /** Colmeias da API, com a última lista guardada na [database]. */
    val hiveRepository: HiveRepository by lazy { HiveRepositoryImpl(api, database.hives()) }

    /** Visitas: as da API e as que estão por enviar, todas na [database]. */
    val visitRepository: VisitRepository by lazy {
        VisitRepositoryImpl(
            api,
            database.visits(),
            photoStore,
            currentUserId = { session.user.value?.id },
            scheduleSync = { SyncWorker.schedule(appContext) },
            errorText = { appContext.getString(if (it == ApiError.NotFound) R.string.visit_rejected_gone else it.message()) },
        )
    }

    /** Alertas das colmeias, só da API. */
    val alertRepository: AlertRepository by lazy { AlertRepositoryImpl(api) }

    /** GPS, partilhado pelo formulário dos apiários e pelas visitas. */
    val locationProvider: LocationProvider by lazy { FusedLocationProvider(appContext) }
}
