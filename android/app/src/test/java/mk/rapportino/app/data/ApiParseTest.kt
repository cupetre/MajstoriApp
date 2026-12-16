package mk.rapportino.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** The server's report JSON (GET /api/reports) as the app reads it. */
class ApiParseTest {
    private val json = """
        {"id":"2026-11-23","date":"2026-11-23","readyAt":"07:12","confirmed":false,
         "jobs":[
           {"customer":"Петровски","location":"Карпош 2, Скопје","notes":"Нова инсталација",
            "workers":[{"name":"Горан","hours":6},{"name":"Дарко","hours":6.5}],
            "materials":[{"item":"кабел ППЈ 3x2,5","qty":50,"unit":"m"}]},
           {"customer":null,"location":"Аеродром","notes":null,
            "workers":[{"name":"Горан","hours":null}],
            "materials":[{"item":"прекинувач","qty":null,"unit":"ком"}]}],
         "question":{"path":"jobs[1].materials[0].qty","text":"Прекинувач: колку парчиња?","options":[1,2,3,4]},
         "reportText":"..."}
    """.trimIndent()

    @Test
    fun reads_jobs_workers_and_materials() {
        val r = Api.parseReport(JSONObject(json))
        assertEquals(LocalDate.of(2026, 11, 23), r.date)
        assertEquals("2026-11-23", r.id)
        assertEquals("петровски", r.jobs[0].customerId)
        assertEquals(12.5, r.totalHours, 0.0)
        assertEquals(50.0, r.jobs[0].materials[0].qty!!, 0.0)
        assertFalse(r.confirmed)
    }

    @Test
    fun missing_values_stay_missing() {
        val job = Api.parseReport(JSONObject(json)).jobs[1]
        assertEquals("?", job.customer)
        assertNull(job.workers[0].hours)
        assertNull(job.materials[0].qty)
    }

    @Test
    fun question_points_at_the_material() {
        val q = Api.parseReport(JSONObject(json)).question!!
        assertEquals(1, q.jobIndex)
        assertEquals(0, q.materialIndex)
        assertEquals(listOf(1, 2, 3, 4), q.options)
        assertEquals("jobs[1].materials[0].qty", q.path)
    }

    @Test
    fun a_question_about_hours_has_no_material() {
        val q = Api.parseReport(JSONObject(json.replace("jobs[1].materials[0].qty", "jobs[1].workers[0].hours"))).question!!
        assertEquals(1, q.jobIndex)
        assertEquals(-1, q.materialIndex)
    }

    private fun job(clientId: String?, customer: String) =
        """{"clientId":${clientId?.let { "\"$it\"" }},"customer":"$customer","location":null,"notes":null,"workers":[{"name":"Горан","hours":2}],"materials":[]}"""

    private fun day(date: String, vararg jobs: String) =
        """{"id":"$date","date":"$date","readyAt":"07:12","confirmed":false,"question":null,"jobs":[${jobs.joinToString()}]}"""

    @Test
    fun each_job_of_the_day_belongs_to_its_own_client() {
        val r = Api.parseReport(JSONObject(day("2026-12-15", job("c1", "Петровски"), job("c2", "Марија"), job(null, "Ана"))))
        assertEquals(listOf("c1", "c2", "ана"), r.jobs.map { it.customerId })
    }

    @Test
    fun reads_every_waiting_day() {
        val all = Api.parseReports(JSONArray("[${day("2026-12-15", job("c1", "Петровски"))},${day("2026-12-14", job("c1", "Петровски"))}]"))
        assertEquals(listOf("2026-12-15", "2026-12-14"), all.map { it.id })
    }

    @Test
    fun a_client_with_two_recordings_is_named_once() {
        val r = Api.parseReport(JSONObject(day("2026-12-15", job("c1", "Петровски"), job("c2", "Марија"), job("c1", "Петровски"))))
        assertEquals(listOf("Петровски", "Марија"), r.customerNames)
        assertNull(r.onlyCustomerId) // two clients: no single page to open
        assertEquals("c1", r.copy(jobs = listOf(r.jobs[0], r.jobs[2])).onlyCustomerId)
    }
}
