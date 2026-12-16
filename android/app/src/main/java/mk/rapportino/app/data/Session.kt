package mk.rapportino.app.data

import android.content.Context
import org.json.JSONObject

/** The person using the app, as the server knows them. */
data class Account(val id: String, val fullName: String, val phone: String, val email: String?, val occupation: String) {
    val firstName: String get() = fullName.substringBefore(' ')
}

/** A logged-in phone. [token] goes with every request; the password is never kept. */
data class Session(val token: String, val account: Account)

/** Keeps the phone logged in. App-private storage, not in backups (allowBackup=false). */
class SessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("session", Context.MODE_PRIVATE)

    fun load(): Session? = prefs.getString(KEY, null)?.let { runCatching { Api.parseSession(JSONObject(it)) }.getOrNull() }

    fun save(session: Session) = prefs.edit().putString(KEY, Api.toJson(session).toString()).apply()

    fun clear() = prefs.edit().remove(KEY).apply()

    private companion object {
        const val KEY = "session"
    }
}
