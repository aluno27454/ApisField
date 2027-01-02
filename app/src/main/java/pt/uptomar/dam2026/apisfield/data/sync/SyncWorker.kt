package pt.uptomar.dam2026.apisfield.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.repository.VisitRepository
import java.util.concurrent.TimeUnit

/**
 * Envia as visitas gravadas sem rede, mesmo com a app fechada.
 *
 * O WorkManager só o corre quando há rede e, se falhar, volta a tentar com intervalos cada vez
 * maiores. O pedido fica guardado no telemóvel, por isso resiste a reinícios.
 *
 * O Android cria-o com o construtor de dois parâmetros; [visits] só muda nos testes.
 *
 * Referência: https://developer.android.com/topic/libraries/architecture/workmanager
 */
class SyncWorker @JvmOverloads constructor(
    context: Context,
    params: WorkerParameters,
    private val visits: VisitRepository = (context.applicationContext as ApisFieldApp).container.visitRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (val result = visits.sendPending()) {
        is ApiResult.Success -> Result.success()
        // Sem sessão não vale a pena insistir: depois do login, a MainActivity agenda outra vez.
        is ApiResult.Failure -> if (result.error == ApiError.Unauthorized) Result.failure() else Result.retry()
    }

    companion object {
        private const val NAME = "enviar-visitas"
        private const val FIRST_RETRY_SECONDS = 30L

        /**
         * Agenda o envio para assim que houver rede.
         *
         * Substitui o que já estiver agendado, para não ficar à espera do intervalo de uma falha
         * antiga. Se estiver a decorrer, a visita que está a seguir é enviada até ao fim (ver
         * VisitRepositoryImpl) e o novo continua com as outras.
         */
        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, FIRST_RETRY_SECONDS, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
