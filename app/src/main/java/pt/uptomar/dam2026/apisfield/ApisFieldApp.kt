package pt.uptomar.dam2026.apisfield

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import pt.uptomar.dam2026.apisfield.di.AppContainer

/**
 * Classe [Application] da ApisField.
 *
 * É criada pelo Android antes de qualquer Activity e vive enquanto o processo da app existir.
 * Por isso é o sítio certo para guardar o [AppContainer], que partilha as dependências
 * (cliente da API, base de dados, sessão) por todos os ecrãs.
 */
class ApisFieldApp : Application(), SingletonImageLoader.Factory {

    /** Dependências partilhadas pela app. Inicializado em [onCreate]. */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    /**
     * Imagens da app (Coil). Usa o cliente HTTP da API, porque as fotografias das visitas só se
     * descarregam com o token da sessão.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.httpClient })) }
            .build()
}
