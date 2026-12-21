package pt.uptomar.dam2026.apisfield.data.local

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pt.uptomar.dam2026.apisfield.domain.model.Role
import pt.uptomar.dam2026.apisfield.domain.model.User

/**
 * Guarda a sessão do utilizador (token e dados do utilizador) nas SharedPreferences.
 *
 * As SharedPreferences ficam na área privada da app, que outras apps não conseguem ler, e o
 * manifesto desativa os backups, por isso o token não sai do dispositivo.
 *
 * O utilizador atual é exposto como [StateFlow]: quando a sessão termina (pelo menu ou por um
 * 401 da API), quem estiver a observar, como a MainActivity, volta ao login.
 *
 * Referência: https://developer.android.com/training/data-storage/shared-preferences
 */
class SessionStore(context: Context) {

    private val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    private val _user = MutableStateFlow(readUser())

    /** Utilizador com sessão iniciada, ou null se não houver sessão. */
    val user: StateFlow<User?> = _user.asStateFlow()

    /** Token a enviar no cabeçalho Authorization, ou null se não houver sessão. */
    val token: String?
        get() = prefs.getString(KEY_TOKEN, null)

    /** Guarda uma sessão nova, depois do login ou do registo. */
    fun save(token: String, user: User) {
        prefs.edit {
            putString(KEY_TOKEN, token)
            putInt(KEY_ID, user.id)
            putString(KEY_NAME, user.name)
            putString(KEY_EMAIL, user.email)
            putString(KEY_ROLE, user.role.name)
        }
        _user.value = user
    }

    /**
     * Id de quem usou a app antes, guardado ao terminar a sessão. Se a seguir entrar outra pessoa, os
     * dados que ficaram na base de dados não são dela (ver AuthRepositoryImpl).
     */
    val previousUserId: Int?
        get() = if (prefs.contains(KEY_PREVIOUS_ID)) prefs.getInt(KEY_PREVIOUS_ID, 0) else null

    /** Termina a sessão: apaga o token e os dados do utilizador. Só fica o id, em [previousUserId]. */
    fun clear() {
        val id = _user.value?.id ?: previousUserId
        prefs.edit {
            clear()
            if (id != null) putInt(KEY_PREVIOUS_ID, id)
        }
        _user.value = null
    }

    /** Reconstrói o utilizador a partir do que ficou guardado (por exemplo, ao reabrir a app). */
    private fun readUser(): User? {
        if (prefs.getString(KEY_TOKEN, null) == null) return null
        return User(
            id = prefs.getInt(KEY_ID, 0),
            name = prefs.getString(KEY_NAME, "").orEmpty(),
            email = prefs.getString(KEY_EMAIL, "").orEmpty(),
            role = runCatching { Role.valueOf(prefs.getString(KEY_ROLE, "").orEmpty()) }.getOrDefault(Role.USER),
        )
    }

    private companion object {
        const val FILE_NAME = "sessao"
        const val KEY_TOKEN = "token"
        const val KEY_ID = "utilizador_id"
        const val KEY_PREVIOUS_ID = "utilizador_anterior_id"
        const val KEY_NAME = "utilizador_nome"
        const val KEY_EMAIL = "utilizador_email"
        const val KEY_ROLE = "utilizador_papel"
    }
}
