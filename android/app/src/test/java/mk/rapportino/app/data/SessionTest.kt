package mk.rapportino.app.data

import mk.rapportino.app.recording.Outbox
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val json = """
        {"token":"abc","account":{"id":"1","fullName":"Марко Илиев","phone":"+38971000001","email":null,"occupation":"electrician"}}
    """.trimIndent()

    @Test
    fun a_saved_session_reads_back_the_same() {
        val session = Api.parseSession(JSONObject(json))
        assertEquals("Марко", session.account.firstName)
        assertNull(session.account.email)
        assertEquals(session, Api.parseSession(JSONObject(Api.toJson(session).toString())))

        val withEmail = session.copy(account = session.account.copy(email = "marko@example.com"))
        assertEquals(withEmail, Api.parseSession(JSONObject(Api.toJson(withEmail).toString())))
    }

    @Test
    fun the_servers_reason_is_read_from_the_error() {
        assertEquals("phone_taken", ApiRejected(409, """{"error":"phone_taken"}""").reason)
        assertNull(ApiRejected(401, "").reason)
        assertNull(ApiRejected(409, "\"That question was already answered.\"").reason)
    }

    @Test
    fun each_account_has_its_own_outbox() {
        Outbox.of(folder.root, "a").newFile().writeText("audio")
        assertEquals(1, Outbox.of(folder.root, "a").pending().size)
        assertEquals(0, Outbox.of(folder.root, "b").pending().size)
        assertEquals(0, Outbox.of(folder.root, null).pending().size)
    }
}
