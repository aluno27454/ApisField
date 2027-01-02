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

    /**
     * Dependências partilhadas pela app, criadas quando alguém as pede pela primeira vez. Pode ser o
     * SyncWorker, noutra thread e ainda antes do `onCreate`: o `by lazy` serve também nesse caso.
     */
    val container: AppContainer by lazy { AppContainer(this) }

    /**
     * Imagens da app (Coil). Usa o cliente HTTP da API, porque as fotografias das visitas só se
     * descarregam com o token da sessão.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.httpClient })) }
            .build()
}
