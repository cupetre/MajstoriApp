package mk.rapportino.app.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** The server's report JSON (GET /api/reports/latest) as the app reads it. */
class ApiParseTest {
    private val json = """
        {"id":"18a2d368-b362-4a49-827a-4d7687083842","date":"2026-11-23","readyAt":"07:12","confirmed":false,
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
        assertEquals("18a2d368-b362-4a49-827a-4d7687083842", r.id)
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
}
