package pt.uptomar.dam2026.apisfield.domain.model

import pt.uptomar.dam2026.apisfield.domain.GeoPoint
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

/*
 * Modelos de domínio: os dados como a app os usa.
 *
 * Diferem dos DTOs em três pontos:
 *  - os valores fixos (estado, modelo, tipo de alerta...) são enums em vez de texto, para o
 *    compilador apanhar erros de escrita e o `when` obrigar a tratar todos os casos;
 *  - as datas são Instant / LocalDate em vez de texto;
 *  - não dependem do Retrofit nem do Gson, por isso podem ser usados em testes sem rede.
 */

/** Papel do utilizador: o administrador vê todas as colmeias. */
enum class Role { USER, ADMIN }

data class User(val id: Int, val name: String, val email: String, val role: Role)

/** Modelo de colmeia. Só o [PRO] tem sensor de CO₂. */
enum class HiveModel { STARTER, PRO }

/** Estado calculado pela API a partir das leituras (regras em docs/CONTRATO.md da API). */
enum class HiveStatus { HEALTHY, WARNING, DANGER, OFFLINE }

data class HiveLocation(val latitude: Double, val longitude: Double, val label: String)

/** Últimas leituras. [co2] é nulo no modelo [HiveModel.STARTER]. */
data class HiveSensors(
    val tempInterior: Double,
    val tempExterior: Double,
    val humidity: Double,
    val weight: Double,
    val co2: Double?,
    val battery: Int,
    val signal: Int,
    val waspDetected: Boolean,
)

/**
 * Colmeia com sensores.
 *
 * @property apiaryId apiário onde está; a [location] é a desse apiário (a colmeia não tem coordenadas próprias).
 * @property apiaryName nome do apiário, para o mostrar sem outro pedido.
 */
data class Hive(
    val id: Int,
    val name: String,
    val model: HiveModel,
    val status: HiveStatus,
    val apiaryId: Int,
    val apiaryName: String,
    val location: HiveLocation,
    val sensors: HiveSensors,
    val lastUpdate: Instant,
    val ownerId: Int,
)

/**
 * Apiário: o terreno onde estão várias colmeias.
 *
 * O GPS do telemóvel erra 5 a 15 m e as colmeias estão a 1 ou 2 m umas das outras, por isso a
 * localização é a do apiário e não a de cada colmeia: o GPS identifica o apiário e o apicultor
 * escolhe a colmeia.
 *
 * @property hiveCount número de colmeias do apiário.
 * @property status o pior estado entre as colmeias; null se o apiário ainda não tiver colmeias.
 */
data class Apiary(
    val id: Int,
    val name: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val ownerId: Int,
    val hiveCount: Int,
    val status: HiveStatus?,
)

/**
 * Dados de um apiário a criar ou a alterar, já validados e sem espaços nas pontas.
 *
 * @property label descrição do local; pode ser vazia.
 */
data class ApiaryInput(val name: String, val label: String, val latitude: Double, val longitude: Double)

/**
 * Dados de uma colmeia a criar ou a alterar, já validados e sem espaços nas pontas. Mudar o
 * [apiaryId] muda a colmeia de apiário (transumância); a localização passa a ser a do novo.
 */
data class HiveInput(val name: String, val model: HiveModel, val apiaryId: Int)

/** Leitura de um dia do histórico. [value] é nulo quando não houve dados nesse dia. */
data class SensorReading(val label: String, val date: LocalDate, val value: Double?)

data class HiveHistory(
    val temperature: List<SensorReading>,
    val weight: List<SensorReading>,
    val co2: List<SensorReading>,
)

enum class AlertType { WASP, TEMPERATURE, WEIGHT, BATTERY, SIGNAL, CO2 }
enum class Severity { WARNING, DANGER }

data class Alert(
    val id: Int,
    val hiveId: Int,
    val hiveName: String,
    val type: AlertType,
    val severity: Severity,
    val message: String,
    val timestamp: Instant,
    val read: Boolean,
)

/**
 * Quantidade de criação observada numa visita. O nome na API está entre parênteses.
 *
 * Este enum, [Temperament] e [SyncState] têm os nomes em português porque o Room os grava assim:
 * mudá-los obrigava a subir a versão da base de dados.
 */
enum class BroodLevel(val apiValue: String) { FRACA("fraca"), MEDIA("media"), FORTE("forte") }

/** Comportamento das abelhas durante a visita. */
enum class Temperament(val apiValue: String) { CALMA("calma"), NERVOSA("nervosa"), AGRESSIVA("agressiva") }

/**
 * Estado de sincronização de um registo feito na app (por agora, as visitas).
 *
 * No apiário pode não haver rede: o registo é gravado primeiro no telemóvel como [PENDENTE] e
 * passa a [SINCRONIZADO] quando a API o aceita. [ERRO] indica que a API o recusou (ex.: dados
 * inválidos) e que tentar enviar outra vez não resolve.
 */
enum class SyncState { SINCRONIZADO, PENDENTE, ERRO }

/**
 * Visita a uma colmeia.
 *
 * @property id id na API; é null enquanto a visita ainda não foi enviada.
 * @property photoCount número de fotografias, incluindo as que ainda estão por enviar (que não têm id em [photoIds]).
 * @property photos as fotografias, para as mostrar; só está preenchido nas visitas lidas do telemóvel.
 * @property localId id na base de dados do telemóvel; é null nas visitas que vieram só da API.
 * @property syncState se a visita já chegou à API.
 * @property syncError com [SyncState.ERRO], a razão por que a API a recusou.
 */
data class Visit(
    val id: Int?,
    val hiveId: Int,
    val hiveName: String,
    val date: Instant,
    val queenSeen: Boolean,
    val broodLevel: BroodLevel,
    val temperament: Temperament,
    val treatment: String?,
    val notes: String?,
    val latitude: Double?,
    val longitude: Double?,
    val photoIds: List<Int>,
    val authorId: Int,
    val photoCount: Int = photoIds.size,
    val photos: List<VisitPhoto> = emptyList(),
    val localId: Long? = null,
    val syncState: SyncState = SyncState.SINCRONIZADO,
    val syncError: String? = null,
)

/**
 * Fotografia de um quadro, tirada numa visita.
 *
 * É [Serializable] para o formulário a poder guardar se o Android fechar a app com a câmara aberta.
 *
 * @property id id na base de dados do telemóvel; null numa acabada de tirar, que ainda não foi gravada.
 * @property filePath ficheiro no telemóvel; null se a imagem só está na API.
 * @property serverId id na API; null enquanto não é enviada.
 */
data class VisitPhoto(val id: Long?, val filePath: String?, val serverId: Int?) : Serializable

/**
 * O que o formulário das visitas grava. O autor não vem do formulário: o repositório mantém o que a
 * visita já tinha.
 *
 * @property location onde estava o telemóvel ao registar a visita, se estava no apiário dela; null se
 * não estava, se não se souber ou ao editar (nesse caso, fica a que a visita já tinha).
 * @property photos as fotografias com que a visita fica: as que já tinha e não estão aqui são apagadas.
 */
data class VisitInput(
    val hiveId: Int,
    val hiveName: String,
    val date: Instant,
    val queenSeen: Boolean,
    val broodLevel: BroodLevel,
    val temperament: Temperament,
    val treatment: String?,
    val notes: String?,
    val location: GeoPoint?,
    val photos: List<VisitPhoto>,
)
