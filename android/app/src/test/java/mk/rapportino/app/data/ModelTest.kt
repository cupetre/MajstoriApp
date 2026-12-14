package mk.rapportino.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import mk.rapportino.app.recording.Outbox
import java.util.Locale

class ModelTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun `answering the question fills the asked quantity and clears the question`() {
        val answered = SampleData.report.answer(2)
        assertNull(answered.question)
        assertEquals(2.0, answered.jobs[1].materials[1].qty)
        assertEquals(SampleData.report.jobs[0], answered.jobs[0])
    }

    @Test fun `answer without a question changes nothing`() {
        val noQuestion = SampleData.report.copy(question = null)
        assertEquals(noQuestion, noQuestion.answer(3))
    }

    @Test fun `total hours adds every worker and skips unknown hours`() {
        assertEquals(14.0, SampleData.report.totalHours, 1e-9)
        val withUnknown = SampleData.report.copy(
            jobs = listOf(SampleData.report.jobs[0].copy(workers = listOf(Worker("Darko", null), Worker("Goran", 2.0)))),
        )
        assertEquals(2.0, withUnknown.totalHours, 1e-9)
    }

    @Test fun `customer totals come from the work days`() {
        val petrovski = SampleData.customers.first { it.id == "petrovski" }
        assertEquals(38.5, petrovski.totalHours, 1e-9)
        assertEquals(2, petrovski.workerCount)
        assertEquals(SampleData.today.minusDays(4), petrovski.since)
    }

    @Test fun `numbers follow the language`() {
        assertEquals("6.5", Format.number(6.5, Locale.ENGLISH))
        assertEquals("6,5", Format.number(6.5, Locale.forLanguageTag("mk")))
        assertEquals("14", Format.number(14.0, Locale.ENGLISH))
        assertNull(Format.number(null))
        assertEquals("28,800", Format.money(28_800, Locale.ENGLISH))
    }

    @Test fun `quote totals add up`() {
        assertEquals(28_800, SampleData.quote.labourTotal)
        assertEquals(63_800, SampleData.quote.total)
    }

    @Test fun `outbox lists only non-empty voice notes, oldest first`() {
        var t = 1_000L
        val outbox = Outbox(tmp.root) { t++ }
        val a = outbox.newFile().apply { writeText("x") }
        val b = outbox.newFile().apply { writeText("y") }
        outbox.newFile().writeText("") // empty: a recording that failed
        tmp.newFile("notes.txt").writeText("z")
        assertEquals(listOf(a, b), outbox.pending())
        assertTrue(Outbox(tmp.root.resolve("missing")).pending().isEmpty())
    }
}
