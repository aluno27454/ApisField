package pt.uptomar.dam2026.apisfield.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Acesso à cache de apiários. Funciona como o [HiveDao]: é uma classe abstrata para poder ter
 * [substituirTodos], que junta duas operações numa transação.
 */
@Dao
abstract class ApiaryDao {

    /** Todos os apiários guardados, por nome. */
    @Query("SELECT * FROM apiarios ORDER BY name")
    abstract fun observarTodos(): Flow<List<ApiaryEntity>>

    /**
     * Troca a cache pela lista acabada de chegar da API, numa transação: quem estiver a observar
     * nunca vê a tabela vazia a meio, e se a inserção falhar a lista antiga fica intacta.
     */
    @Transaction
    open suspend fun substituirTodos(apiarios: List<ApiaryEntity>) {
        apagarTodos()
        inserir(apiarios)
    }

    @Query("DELETE FROM apiarios")
    protected abstract suspend fun apagarTodos()

    @Insert
    protected abstract suspend fun inserir(apiarios: List<ApiaryEntity>)
}
