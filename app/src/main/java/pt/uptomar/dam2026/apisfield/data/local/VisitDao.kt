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

    /** Visitas num dado estado; a issue #18 usa-a para obter as que estão por enviar. */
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

    @Query("SELECT * FROM fotos_visita WHERE visitLocalId = :visitLocalId")
    suspend fun photosOfVisit(visitLocalId: Long): List<VisitPhotoEntity>
}
