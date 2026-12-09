package pt.uptomar.dam2026.apisfield.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus

/**
 * Cópia local da última lista de apiários recebida da API.
 *
 * Como a [HiveEntity], é só uma cache, substituída por inteiro a cada lista nova
 * ([ApiaryDao.substituirTodos]). Existe para as visitas (#16) encontrarem o apiário mais próximo
 * pelo GPS mesmo sem rede, e para o painel sem rede (#25).
 *
 * A chave é o id da API. O [status] é null num apiário ainda sem colmeias.
 */
@Entity(tableName = "apiarios")
data class ApiaryEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val ownerId: Int,
    val hiveCount: Int,
    val status: HiveStatus?,
)
