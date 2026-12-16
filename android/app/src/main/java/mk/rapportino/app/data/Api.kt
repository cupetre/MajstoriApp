package mk.rapportino.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mk.rapportino.app.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/** An answer from the server that retrying will not fix (logged out, rejected file, number already used). */
class ApiRejected(val code: Int, message: String) : IOException("HTTP $code: $message") {
    /** The server's error code, for example "phone_taken". Null when it sent none. */
    val reason: String? = runCatching { JSONObject(message).getString("error") }.getOrNull()
}

/**
 * The Rapportino server (pipeline/src/Rapportino.Api). Plain HttpURLConnection + org.json,
 * so the app needs no extra networking libraries. [token] is null until someone logs in.
 */
class Api(private val baseUrl: String, private val token: String? = null) {

    suspend fun register(fullName: String, phone: String, email: String, password: String, occupation: String): Session =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("fullName", fullName).put("phone", phone).put("email", email)
                .put("password", password).put("occupation", occupation)
            parseSession(JSONObject(postJson("/api/account/register", body)))
        }

    /** [login] is the phone number or the email. */
    suspend fun logIn(login: String, password: String): Session = withContext(Dispatchers.IO) {
        parseSession(JSONObject(postJson("/api/account/login", JSONObject().put("login", login).put("password", password))))
    }

    suspend fun logOut() = withContext(Dispatchers.IO) {
        request("POST", "/api/account/logout")
        Unit
    }

    /** Sends one voice note. Safe to repeat: the server knows the file by its name. */
    suspend fun upload(file: File) = withContext(Dispatchers.IO) {
        val boundary = "----rapportino" + UUID.randomUUID()
        request("POST", "/api/notes", "multipart/form-data; boundary=$boundary") { out ->
            out.write("--$boundary\r\n".toByteArray())
            out.write("Content-Disposition: form-data; name=\"audio\"; filename=\"${file.name}\"\r\n".toByteArray())
            out.write("Content-Type: audio/mp4\r\n\r\n".toByteArray())
            file.inputStream().use { it.copyTo(out) }
            out.write("\r\n--$boundary--\r\n".toByteArray())
        }
        Unit
    }

    /** The newest checked report, or null if there is none yet. */
    suspend fun latestReport(): DailyReport? = withContext(Dispatchers.IO) {
        request("GET", "/api/reports/latest")?.let { parseReport(JSONObject(it)) }
    }

    /** [path] names the question being answered, so a repeated answer can't land on the next question. */
    suspend fun answer(reportId: String, path: String, value: String): DailyReport = withContext(Dispatchers.IO) {
        parseReport(JSONObject(postJson("/api/reports/$reportId/answer", JSONObject().put("path", path).put("value", value))))
    }

    suspend fun confirm(reportId: String): DailyReport = withContext(Dispatchers.IO) {
        parseReport(JSONObject(request("POST", "/api/reports/$reportId/confirm")!!))
    }

    private fun postJson(path: String, body: JSONObject): String =
        request("POST", path, "application/json") { it.write(body.toString().toByteArray()) }!!

    /** Returns the body, or null for 204. Throws [ApiRejected] for 4xx and IOException for the rest. */
    private fun request(method: String, path: String, contentType: String? = null, write: ((java.io.OutputStream) -> Unit)? = null): String? {
        val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            if (method == "POST") {
                conn.doOutput = true
                contentType?.let { conn.setRequestProperty("Content-Type", it) }
                if (write != null) {
                    conn.setChunkedStreamingMode(64 * 1024)
                    conn.outputStream.use(write)
                } else {
                    conn.setFixedLengthStreamingMode(0)
                    conn.outputStream.close()
                }
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NO_CONTENT) return null
            if (code in 200..299) return conn.inputStream.bufferedReader().use { it.readText() }
            val error = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val rejected = ApiRejected(code, error)
            // 429 with a reason is a locked account, which waiting a few seconds won't fix.
            if (code in 400..499 && code != 408 && (code != 429 || rejected.reason != null)) throw rejected
            throw IOException("HTTP $code: $error")
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** Null when the build has no server set (release builds for now): the app shows sample data. */
        fun fromBuildConfig(session: Session?): Api? =
            BuildConfig.API_URL.takeIf { it.isNotBlank() }?.let { Api(it, session?.token) }

        fun parseSession(s: JSONObject): Session {
            val a = s.getJSONObject("account")
            return Session(
                token = s.getString("token"),
                account = Account(a.getString("id"), a.getString("fullName"), a.getString("phone"), a.str("email"), a.getString("occupation")),
            )
        }

        fun toJson(s: Session): JSONObject = JSONObject().put("token", s.token).put(
            "account",
            JSONObject().put("id", s.account.id).put("fullName", s.account.fullName).put("phone", s.account.phone)
                .put("email", s.account.email ?: JSONObject.NULL).put("occupation", s.account.occupation),
        )

        private val questionPath = Regex("""^jobs\[(\d+)\](?:\.materials\[(\d+)\])?""")

        fun parseReport(r: JSONObject): DailyReport {
            val jobs = r.getJSONArray("jobs").objects().map { j ->
                val customer = j.str("customer") ?: "?"
                Job(
                    customerId = customer.lowercase(Locale.ROOT),
                    customer = customer,
                    location = j.str("location"),
                    notes = j.str("notes"),
                    nextTime = null,
                    workers = j.getJSONArray("workers").objects().map { Worker(it.str("name") ?: "?", it.num("hours")) },
                    materials = j.getJSONArray("materials").objects().map { Material(it.str("item") ?: "?", it.num("qty"), it.str("unit")) },
                )
            }
            val question = r.optJSONObject("question")?.let { q ->
                val path = q.getString("path")
                val m = questionPath.find(path)
                val options = q.getJSONArray("options")
                FollowUpQuestion(
                    jobIndex = m?.groupValues?.get(1)?.toInt() ?: -1,
                    materialIndex = m?.groupValues?.get(2)?.takeIf { it.isNotEmpty() }?.toInt() ?: -1,
                    text = q.getString("text"),
                    options = List(options.length()) { options.getInt(it) },
                    path = path,
                )
            }
            return DailyReport(
                date = r.str("date")?.let(LocalDate::parse) ?: LocalDate.now(),
                readyAt = r.getString("readyAt"),
                jobs = jobs,
                question = question,
                confirmed = r.getBoolean("confirmed"),
                id = r.getString("id"),
            )
        }

        private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
        private fun JSONObject.str(key: String): String? = if (isNull(key)) null else getString(key)
        private fun JSONObject.num(key: String): Double? = if (isNull(key)) null else getDouble(key)
    }
}
