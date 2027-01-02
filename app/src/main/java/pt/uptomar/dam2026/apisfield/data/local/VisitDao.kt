package pt.uptomar.dam2026.apisfield.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import pt.uptomar.dam2026.apisfield.domain.model.SyncState

/**
 * Acesso às visitas gravadas no telemóvel e às suas fotografias.
 *
 * As consultas que devolvem [VisitWithPhotos] têm [Transaction] porque o Room as executa em duas
 * consultas (visitas e fotografias); a transação garante que as duas veem os mesmos dados.
 */
@Dao
interface VisitDao {

    /** Todas as visitas, da mais recente para a mais antiga. */
    @Transaction
    @Query("SELECT * FROM visitas ORDER BY date DESC")
    fun observeAll(): Flow<List<VisitWithPhotos>>

    /** A visita [localId], ou null se não existir (por exemplo, depois de apagada). */
    @Transaction
    @Query("SELECT * FROM visitas WHERE localId = :localId")
    fun observe(localId: Long): Flow<VisitWithPhotos?>

    /** A visita [localId], sem as fotografias, ou null se não existir. */
    @Query("SELECT * FROM visitas WHERE localId = :localId")
    suspend fun find(localId: Long): VisitEntity?

    /** Visitas que existem na API, incluindo as que têm alterações por enviar. */
    @Transaction
    @Query("SELECT * FROM visitas WHERE serverId IS NOT NULL")
    suspend fun withServerId(): List<VisitWithPhotos>

    /** Visitas num dado estado, da mais antiga para a mais recente: o envio usa-a com `PENDENTE`. */
    @Transaction
    @Query("SELECT * FROM visitas WHERE syncState = :state ORDER BY date")
    suspend fun byState(state: SyncState): List<VisitWithPhotos>

    /**
     * Número de visitas que não estão no estado [state]. Com `SINCRONIZADO`, dá as que ainda não
     * chegaram à API: as pendentes e as que a API recusou (ERRO).
     * O estado vai como parâmetro, como em [byState], para o Room o converter e não haver nomes
     * de enums escritos à mão no SQL.
     */
    @Query("SELECT COUNT(*) FROM visitas WHERE syncState != :state")
    suspend fun countExcept(state: SyncState): Int

    /** Grava uma visita nova e devolve o `localId` que lhe foi atribuído. */
    @Insert
    suspend fun insert(visit: VisitEntity): Long

    /** Atualiza uma visita existente (procurada pelo `localId`). */
    @Update
    suspend fun update(visit: VisitEntity)

    /** Apaga uma visita; as suas fotografias são apagadas em cascata pelo SQLite. */
    @Delete
    suspend fun delete(visit: VisitEntity)

    /** Associa uma fotografia a uma visita e devolve o id que lhe foi atribuído. */
    @Insert
    suspend fun insertPhoto(photo: VisitPhotoEntity): Long

    @Update
    suspend fun updatePhoto(photo: VisitPhotoEntity)

    @Delete
    suspend fun deletePhoto(photo: VisitPhotoEntity)

    /** Caminhos dos ficheiros das fotografias que ainda fazem falta. */
    @Query("SELECT filePath FROM fotos_visita WHERE isRemoved = 0 AND filePath != ''")
    suspend fun photoPaths(): List<String>

    /**
     * Grava a visita (nova, se o `localId` for 0) e as fotografias com que fica: as que já tinha e
     * estão em [keptPhotoIds], mais as novas ([newPhotoPaths]). Devolve o `localId`.
     *
     * Das outras, as que nunca chegaram à API saem logo; as que lá estão ficam marcadas, para o
     * envio as apagar também lá.
     */
    @Transaction
    suspend fun saveWithPhotos(visit: VisitEntity, keptPhotoIds: Set<Long>, newPhotoPaths: List<String>): Long {
        val localId = if (visit.localId == 0L) insert(visit) else visit.localId.also { update(visit) }
        for (photo in photosOfVisit(localId)) {
            if (photo.id in keptPhotoIds || photo.isRemoved) continue
            if (photo.serverId == null) deletePhoto(photo) else updatePhoto(photo.copy(isRemoved = true))
        }
        newPhotoPaths.forEach { insertPhoto(VisitPhotoEntity(visitLocalId = localId, filePath = it)) }
        return localId
    }

    /**
     * Põe as visitas já enviadas iguais às da API ([visits]): junta as novas, atualiza as que
     * mudaram e tira as que já lá não estão.
     *
     * As que têm alguma coisa por enviar não mudam: o que está no telemóvel é mais recente do que
     * o que está na API. Uma visita já conhecida mantém o `localId`, porque é por ele que o detalhe
     * a abre, e mantém as fotografias que estão no telemóvel.
     *
     * Corre numa transação: quem estiver a observar a tabela nunca vê a troca a meio.
     */
    @Transaction
    suspend fun replaceSynced(visits: List<VisitWithPhotos>) {
        val saved = withServerId().associateBy { it.visit.serverId }
        val fromApi = visits.map { it.visit.serverId }.toSet()

        saved.values
            .filter { it.visit.syncState == SyncState.SINCRONIZADO && it.visit.serverId !in fromApi }
            .forEach { delete(it.visit) }

        for (new in visits) {
            val old = saved[new.visit.serverId]
            if (old != null && old.visit.syncState != SyncState.SINCRONIZADO) continue

            val localId = if (old == null) {
                insert(new.visit)
            } else {
                update(new.visit.copy(localId = old.visit.localId))
                old.visit.localId
            }
            val oldPhotos = old?.photos.orEmpty().filter { it.serverId != null }
            val oldIds = oldPhotos.map { it.serverId }
            val newIds = new.photos.map { it.serverId }
            oldPhotos.filter { it.serverId !in newIds }.forEach { deletePhoto(it) }
            new.photos.filter { it.serverId !in oldIds }.forEach { insertPhoto(it.copy(visitLocalId = localId)) }
        }
    }

    /** Apaga as linhas com o id [serverId] na API, exceto a [localId]. Serve a [markSent]. */
    @Query("DELETE FROM visitas WHERE serverId = :serverId AND localId != :localId")
    suspend fun deleteOtherCopies(serverId: Int, localId: Long)

    /**
     * A visita [localId] chegou à API, que respondeu com [sent] (já com o `serverId`). Fica como a
     * API a guardou, mantendo o `localId` e as fotografias.
     *
     * Se a lista da API tiver chegado enquanto a visita era enviada, já a trouxe numa linha nova,
     * com o mesmo `serverId`; essa cópia sai, para a visita não aparecer duas vezes.
     */
    @Transaction
    suspend fun markSent(localId: Long, sent: VisitEntity) {
        deleteOtherCopies(requireNotNull(sent.serverId), localId)
        update(sent.copy(localId = localId))
    }

    @Query("SELECT * FROM fotos_visita WHERE visitLocalId = :visitLocalId")
    suspend fun photosOfVisit(visitLocalId: Long): List<VisitPhotoEntity>
}
