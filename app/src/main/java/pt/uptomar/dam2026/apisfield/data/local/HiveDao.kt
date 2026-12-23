package pt.uptomar.dam2026.apisfield.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Acesso à cache de colmeias.
 *
 * É uma classe abstrata (e não uma interface) para poder ter [replaceAll], uma função com
 * código próprio que junta duas operações numa transação. O Room gera o resto da implementação.
 *
 * As funções que devolvem [Flow] emitem uma lista nova sempre que a tabela muda; as funções
 * `suspend` correm numa thread do Room, fora da thread principal.
 */
@Dao
abstract class HiveDao {

    /** Todas as colmeias guardadas, por nome. */
    @Query("SELECT * FROM colmeias ORDER BY name")
    abstract fun observeAll(): Flow<List<HiveEntity>>

    /**
     * Troca a cache pela lista acabada de chegar da API.
     *
     * Corre numa transação: quem estiver a observar a tabela nunca a vê vazia a meio da troca,
     * e se a inserção falhar a lista antiga fica intacta.
     */
    @Transaction
    open suspend fun replaceAll(hives: List<HiveEntity>) {
        deleteAll()
        insert(hives)
    }

    /** Quantas colmeias estão guardadas. Zero quer dizer que a lista ainda não foi pedida à API. */
    @Query("SELECT COUNT(*) FROM colmeias")
    abstract suspend fun count(): Int

    /** Junta uma colmeia à cache ou, se já lá estiver (mesmo `id`), troca-a por esta. */
    @Upsert
    abstract suspend fun upsert(hive: HiveEntity)

    /** Tira da cache a colmeia [id], se lá estiver. */
    @Query("DELETE FROM colmeias WHERE id = :id")
    abstract suspend fun deleteById(id: Int)

    @Query("DELETE FROM colmeias")
    protected abstract suspend fun deleteAll()

    @Insert
    protected abstract suspend fun insert(hives: List<HiveEntity>)
}
