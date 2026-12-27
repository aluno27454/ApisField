package pt.uptomar.dam2026.apisfield

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepository
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.domain.model.ApiaryInput
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.HiveHistory
import pt.uptomar.dam2026.apisfield.domain.model.HiveInput
import pt.uptomar.dam2026.apisfield.domain.model.HiveLocation
import pt.uptomar.dam2026.apisfield.domain.model.HiveModel
import pt.uptomar.dam2026.apisfield.domain.model.HiveSensors
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus
import pt.uptomar.dam2026.apisfield.sensors.LocationOutcome
import pt.uptomar.dam2026.apisfield.sensors.LocationProvider
import java.time.Instant

/** Repositório falso: devolve os resultados escolhidos pelo teste e regista o que foi pedido. */
class FakeHives(
    var list: ApiResult<List<Hive>> = ApiResult.Success(emptyList()),
    var hive: ApiResult<Hive> = ApiResult.Failure(ApiError.NotFound),
    var history: ApiResult<HiveHistory> = ApiResult.Failure(ApiError.NotFound),
) : HiveRepository {
    /** Quantas vezes se pediu a lista. */
    var calls = 0

    /** Ids pedidos a [hive], por ordem. */
    val requestedIds = mutableListOf<Int>()

    /** Ids dos apiários pedidos a [hivesOfApiary], por ordem. */
    val requestedApiaries = mutableListOf<Int>()

    override val cachedHives = MutableStateFlow<List<Hive>>(emptyList())

    override suspend fun hives(): ApiResult<List<Hive>> {
        calls++
        (list as? ApiResult.Success)?.let { cachedHives.value = it.data }
        return list
    }

    /** Devolve a mesma [list] de [hives]: o teste escolhe o que o apiário tem. */
    override suspend fun hivesOfApiary(apiaryId: Int): ApiResult<List<Hive>> {
        requestedApiaries += apiaryId
        return list
    }

    override suspend fun hive(id: Int): ApiResult<Hive> {
        requestedIds += id
        return hive
    }

    override suspend fun history(id: Int): ApiResult<HiveHistory> = history

    var saved: ApiResult<Hive> = ApiResult.Success(hive())
    var deleted: ApiResult<Unit> = ApiResult.Success(Unit)

    val created = mutableListOf<HiveInput>()
    val updated = mutableListOf<Pair<Int, HiveInput>>()
    val deletedIds = mutableListOf<Int>()

    override suspend fun create(input: HiveInput): ApiResult<Hive> {
        created += input
        return saved
    }

    override suspend fun update(id: Int, input: HiveInput): ApiResult<Hive> {
        updated += id to input
        return saved
    }

    override suspend fun delete(id: Int): ApiResult<Unit> {
        deletedIds += id
        return deleted
    }
}

/** Colmeia com valores normais, para os testes só indicarem o que lhes interessa. */
fun hive(
    id: Int = 1,
    status: HiveStatus = HiveStatus.HEALTHY,
    name: String = "Colmeia $id",
    apiary: Int = 1,
) = Hive(
    id = id,
    name = name,
    model = HiveModel.STARTER,
    status = status,
    apiaryId = apiary,
    apiaryName = "Apiário $apiary",
    location = HiveLocation(39.6, -8.4, "Tomar"),
    sensors = HiveSensors(34.8, 14.2, 61.0, 38.4, null, 82, 74, false),
    lastUpdate = Instant.parse("2026-11-24T10:00:00Z"),
    ownerId = 2,
)

/**
 * Repositório de apiários falso, como o [FakeHives]. Cada pedido devolve o resultado configurado
 * e fica registado, para os testes verificarem o que foi enviado.
 */
class FakeApiaries(var list: ApiResult<List<Apiary>> = ApiResult.Success(emptyList())) : ApiaryRepository {
    /** Quantas vezes se pediu a lista. */
    var calls = 0

    var one: ApiResult<Apiary> = ApiResult.Success(apiary())
    var saved: ApiResult<Apiary> = ApiResult.Success(apiary())
    var deleted: ApiResult<Unit> = ApiResult.Success(Unit)

    val created = mutableListOf<ApiaryInput>()
    val updated = mutableListOf<Pair<Int, ApiaryInput>>()
    val deletedIds = mutableListOf<Int>()

    override val cachedApiaries = MutableStateFlow<List<Apiary>>(emptyList())

    override suspend fun apiaries(): ApiResult<List<Apiary>> {
        calls++
        (list as? ApiResult.Success)?.let { cachedApiaries.value = it.data }
        return list
    }

    override suspend fun apiary(id: Int): ApiResult<Apiary> = one

    override suspend fun create(input: ApiaryInput): ApiResult<Apiary> {
        created += input
        return saved
    }

    override suspend fun update(id: Int, input: ApiaryInput): ApiResult<Apiary> {
        updated += id to input
        return saved
    }

    override suspend fun delete(id: Int): ApiResult<Unit> {
        deletedIds += id
        return deleted
    }
}

/** GPS falso: devolve sempre [outcome] e conta os pedidos. */
class FakeLocation(var outcome: LocationOutcome = LocationOutcome.Unavailable) : LocationProvider {
    var calls = 0

    /** Se não for null, o GPS só responde quando o teste o completar. */
    var waitFor: CompletableDeferred<Unit>? = null

    override suspend fun currentLocation(): LocationOutcome {
        calls++
        waitFor?.await()
        return outcome
    }
}

/** Apiário com valores normais, para os testes só indicarem o que lhes interessa. */
fun apiary(
    id: Int = 1,
    hives: Int = 2,
    status: HiveStatus? = HiveStatus.HEALTHY,
    name: String = "Apiário $id",
) = Apiary(
    id = id,
    name = name,
    label = "Tomar",
    latitude = 39.6,
    longitude = -8.4,
    ownerId = 2,
    hiveCount = hives,
    status = status,
)
