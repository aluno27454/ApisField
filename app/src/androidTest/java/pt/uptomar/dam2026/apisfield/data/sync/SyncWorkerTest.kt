package pt.uptomar.dam2026.apisfield.data.sync

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.repository.SaveResult
import pt.uptomar.dam2026.apisfield.data.repository.VisitRepository
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import pt.uptomar.dam2026.apisfield.domain.model.VisitInput

/** O que o [SyncWorker] diz ao WorkManager conforme o resultado do envio. O envio é testado no VisitRepositoryTest. */
@RunWith(AndroidJUnit4::class)
class SyncWorkerTest {

    /** Repositório falso, em que só interessa o resultado de [sendPending]. */
    private class FakeVisits(val result: ApiResult<Unit>) : VisitRepository {
        override val visits: Flow<List<Visit>> = flowOf(emptyList())
        override fun visit(localId: Long): Flow<Visit?> = flowOf(null)
        override suspend fun refresh() = error("não usado")
        override suspend fun delete(visit: Visit) = error("não usado")
        override suspend fun save(localId: Long?, input: VisitInput): SaveResult = error("não usado")
        override suspend fun sendPending() = result
    }

    private suspend fun run(result: ApiResult<Unit>): Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
                SyncWorker(appContext, workerParameters, FakeVisits(result))
        }
        return TestListenableWorkerBuilder<SyncWorker>(InstrumentationRegistry.getInstrumentation().targetContext)
            .setWorkerFactory(factory)
            .build()
            .doWork()
    }

    @Test
    fun endsWhenNothingIsLeftToSend() = runTest {
        assertEquals(Result.success(), run(ApiResult.Success(Unit)))
    }

    @Test
    fun triesAgainLaterWithoutConnectionOrWithAServerError() = runTest {
        assertEquals(Result.retry(), run(ApiResult.Failure(ApiError.NoConnection)))
        assertEquals(Result.retry(), run(ApiResult.Failure(ApiError.Server(503))))
    }

    @Test
    fun givesUpWithoutASession() = runTest {
        assertEquals(Result.failure(), run(ApiResult.Failure(ApiError.Unauthorized)))
    }
}
