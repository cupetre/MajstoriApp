package mk.rapportino.app.data

import kotlinx.coroutines.runBlocking
import mk.rapportino.app.recording.Outbox
import mk.rapportino.app.recording.Sender
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.LocalDate

/** The client list on the phone, and sending it with the recordings. */
class CustomerStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private var now = 1_000L
    private val file by lazy { File(tmp.root, "clients/a.json") }
    private fun store() = CustomerStore(file) { now++ }

    private fun fromServer(id: String, name: String, usedAt: Long = 0) = CustomerFile(
        id, name, null, null,
        days = listOf(WorkDay(LocalDate.of(2026, 12, 15), listOf("Горан"), 3.5)),
        materials = listOf(Material("кабел", 80.0, "m"), Material("прекинувач", null, "ком")),
        lastUsedAt = usedAt,
    )

    // ---- The list on the phone ----

    @Test fun `a client added without signal is still there after a restart`() {
        val added = store().add("  Петровски ", " Карпош 2", "")
        val c = store().all().single()
        assertEquals(added, c)
        assertEquals("Петровски", c.name)
        assertEquals("Карпош 2", c.address)
        assertNull(c.phone)
        assertFalse(c.synced)
    }

    @Test fun `the client used last comes first`() {
        val s = store()
        val a = s.add("Петровски", null, null)
        val b = s.add("Марија", null, null)
        assertEquals(listOf(b.id, a.id), s.all().map { it.id })
        s.used(a.id)
        assertEquals(listOf(a.id, b.id), s.all().map { it.id })
    }

    @Test fun `editing keeps the id and sends it again`() {
        val s = store()
        val c = s.add("Петровски", null, null)
        s.sent(c)
        assertTrue(s.unsent().isEmpty())
        s.edit(c.id, "Петровски Јован", "Карпош 2", null)
        assertEquals("Петровски Јован", s.unsent().single { it.id == c.id }.name)
    }

    @Test fun `a change made while sending is not marked as sent`() {
        val s = store()
        val c = s.add("Петровски", null, null)
        s.edit(c.id, "Петровски Јован", null, null)
        s.sent(c) // the server got the old name
        assertEquals("Петровски Јован", s.unsent().single().name)
    }

    @Test fun `a broken file starts an empty list instead of crashing`() {
        file.parentFile!!.mkdirs()
        file.writeText("{not json")
        assertTrue(store().all().isEmpty())
    }

    // ---- Together with the server ----

    @Test fun `the server's history replaces the one on the phone and survives a restart`() {
        store().merge(listOf(fromServer("1", "Петровски", usedAt = 5)))
        val c = store().all().single()
        assertEquals(fromServer("1", "Петровски", usedAt = 5), c)
        assertTrue(c.synced)
    }

    @Test fun `changes not sent yet win over the server, history still comes in`() {
        val s = store()
        s.merge(listOf(fromServer("1", "Петровски")))
        s.edit("1", "Петровски Јован", "Карпош 2", null)
        s.merge(listOf(fromServer("1", "Петровски")))
        val c = s.all().single()
        assertEquals("Петровски Јован", c.name)
        assertEquals("Карпош 2", c.address)
        assertEquals(3.5, c.totalHours, 0.0)
        assertFalse(c.synced)
    }

    @Test fun `a client the server does not have is kept and sent again`() {
        val s = store()
        val c = s.add("Марија", null, null)
        s.sent(c)
        s.merge(emptyList())
        assertEquals(listOf("Марија"), s.unsent().map { it.name })
    }

    @Test fun `a recording not sent yet still counts as last used`() {
        val s = store()
        s.merge(listOf(fromServer("1", "Петровски", usedAt = 10), fromServer("2", "Марија", usedAt = 20)))
        s.used("1")
        s.merge(listOf(fromServer("1", "Петровски", usedAt = 10), fromServer("2", "Марија", usedAt = 20)))
        assertEquals("1", s.all().first().id)
    }

    @Test fun `reads the server's client list`() {
        val json = """
            [{"id":"c1","name":"Петровски","address":"Карпош 2","phone":null,"lastUsedAt":"1970-01-01T01:00:01.5+01:00",
              "days":[{"date":"2026-12-15","workers":["Горан","Дарко"],"hours":3.5}],
              "materials":[{"item":"кабел","qty":80,"unit":"m"},{"item":"прекинувач","qty":null,"unit":null}]}]
        """.trimIndent()
        val c = Api.parseCustomers(JSONArray(json)).single()
        assertEquals("c1", c.id)
        assertEquals("Карпош 2", c.address)
        assertNull(c.phone)
        assertEquals(1_500L, c.lastUsedAt)
        assertEquals(WorkDay(LocalDate.of(2026, 12, 15), listOf("Горан", "Дарко"), 3.5), c.days.single())
        assertEquals(Material("прекинувач", null, null), c.materials[1])
        assertTrue(c.synced)
    }

    @Test fun `a report made for a chosen client opens that client`() {
        val report = """
            {"id":"2026-12-15","date":"2026-12-15","readyAt":"07:12","confirmed":false,"question":null,
             "jobs":[{"clientId":"c1","customer":"Петровски","location":null,"notes":null,"workers":[],"materials":[]}]}
        """.trimIndent()
        assertEquals("c1", Api.parseReport(JSONObject(report)).jobs.single().customerId)
    }

    // ---- Recordings belong to a client ----

    @Test fun `the recording's file name says which client it is for`() {
        val outbox = Outbox(tmp.root) { now++ }
        val id = "0b9c7c1e-6f2c-4d3a-9b1e-2f5d8c7a6b54"
        assertEquals(id, Outbox.customerId(outbox.newFile(id)))
        assertNull(Outbox.customerId(outbox.newFile(null)))
        assertNull(Outbox.customerId(File("note-1765880000000.m4a"))) // recorded with an older version
    }

    private class Server {
        val got = mutableListOf<String>()
        var refuse: (String) -> IOException? = { null }
        fun take(what: String) {
            refuse(what)?.let { throw it }
            got += what
        }
    }

    private fun sender(s: CustomerStore, outbox: Outbox, server: Server) = Sender(
        s, outbox,
        putCustomer = { server.take("client ${it.name}") },
        upload = { f, id -> server.take("note for ${s.all().firstOrNull { it.id == id }?.name}:${f.readText()}") },
    )

    @Test fun `new clients are sent before their recordings`() = runBlocking {
        val s = store()
        val outbox = Outbox(File(tmp.root, "outbox")) { now++ }
        outbox.newFile(s.add("Марија", null, null).id).writeText("a")
        val server = Server()
        assertTrue(sender(s, outbox, server).run())
        assertEquals(listOf("client Марија", "note for Марија:a"), server.got)
        assertTrue(outbox.pending().isEmpty())
        assertTrue(s.unsent().isEmpty())
    }

    @Test fun `without signal everything stays and is tried again`() = runBlocking {
        val s = store()
        val outbox = Outbox(File(tmp.root, "outbox")) { now++ }
        outbox.newFile(s.add("Марија", null, null).id).writeText("a")
        val server = Server().apply { refuse = { IOException("no signal") } }
        assertFalse(sender(s, outbox, server).run())
        assertEquals(1, outbox.pending().size)
        assertEquals(1, s.unsent().size)
    }

    @Test fun `one refused recording does not hold up the others`() = runBlocking {
        val s = store()
        val outbox = Outbox(File(tmp.root, "outbox")) { now++ }
        val id = s.add("Марија", null, null).id
        outbox.newFile(id).writeText("bad")
        outbox.newFile(id).writeText("good")
        val server = Server().apply { refuse = { if (it.endsWith("bad")) ApiRejected(400, "") else null } }
        assertTrue(sender(s, outbox, server).run())
        assertEquals(listOf("bad"), outbox.pending().map { it.readText() }) // kept on the phone
        assertEquals(listOf("client Марија", "note for Марија:good"), server.got)
    }

    @Test fun `a logged out phone stops sending`() = runBlocking {
        val s = store()
        val outbox = Outbox(File(tmp.root, "outbox")) { now++ }
        outbox.newFile(s.add("Марија", null, null).id).writeText("a")
        var calls = 0
        val server = Server().apply { refuse = { calls++; ApiRejected(401, "") } }
        assertTrue(sender(s, outbox, server).run())
        assertEquals(1, calls)
        assertEquals(1, outbox.pending().size)
    }
}
