package pt.uptomar.dam2026.apisfield.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import pt.uptomar.dam2026.apisfield.BuildConfig

/**
 * Base de dados local da app (SQLite, através do Room).
 *
 * Guarda o que tem de estar disponível sem rede: as últimas listas de apiários e de colmeias e
 * as visitas registadas no campo, até serem enviadas para a API.
 *
 * O Room gera, durante a compilação (com o KSP), o código SQL de cada DAO e verifica as consultas:
 * um erro numa `@Query` aparece ao compilar, e não só quando a app corre.
 *
 * `exportSchema = false` porque ainda não há migrações (ver [create]).
 *
 * Versões: 1, colmeias e visitas; 2, apiários e o apiário de cada colmeia (issue #47); 3,
 * fotografias por apagar na API (issue #14); 4, o `clientId` das visitas e a razão por que a API as
 * recusou (issue #18).
 *
 * Referência: https://developer.android.com/training/data-storage/room
 */
@Database(
    entities = [ApiaryEntity::class, HiveEntity::class, VisitEntity::class, VisitPhotoEntity::class],
    version = 4,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun apiaries(): ApiaryDao
    abstract fun hives(): HiveDao
    abstract fun visits(): VisitDao

    companion object {
        private const val NAME = "apisfield.db"

        /**
         * Abre (ou cria) a base de dados. Deve existir uma só instância na app: é o AppContainer
         * que a cria e partilha.
         *
         * Ainda não há migrações, nem são precisas para a primeira versão na Google Play: quem a
         * instalar cria logo a base de dados na versão atual. Só depois de publicar é que mudar as
         * tabelas obriga a escrever a migração.
         *
         * Em debug, se a estrutura das tabelas mudar entre versões, a base de dados é apagada e
         * criada de novo (perdem-se os dados locais, o que durante o desenvolvimento não faz mal).
         * Em release isso nunca acontece em silêncio: sem a migração, a app dá erro ao abrir.
         */
        fun create(context: Context): AppDatabase {
            val builder = Room.databaseBuilder(context, AppDatabase::class.java, NAME)
            if (BuildConfig.DEBUG) builder.fallbackToDestructiveMigration(dropAllTables = true)
            return builder.build()
        }
    }
}
