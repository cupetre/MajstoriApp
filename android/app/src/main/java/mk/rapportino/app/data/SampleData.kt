package mk.rapportino.app.data

import java.time.LocalDate

/**
 * Made-up data so every screen has something to show until the backend exists.
 * Not real people or customers.
 */
object SampleData {
    /** Sample jobs are dated around the real current day, so every screen agrees on "today". */
    val today: LocalDate = LocalDate.now()
    val account = Account("sample", "Goran Stojanovski", "+38970000000", null, "electrician")

    val report = DailyReport(
        date = today,
        readyAt = "07:12",
        jobs = listOf(
            Job(
                customerId = "petrovski",
                customer = "Petrovski",
                location = "Karpoš 2, Skopje",
                notes = "New wiring, living room",
                nextTime = "fit the distribution board",
                workers = listOf(Worker("Goran", 6.0), Worker("Darko", 6.5)),
                materials = listOf(
                    Material("cable PP-Y 3x2.5", 50.0, "m"),
                    Material("socket", 8.0, "ком"),
                    Material("junction box", 4.0, "ком"),
                ),
            ),
            Job(
                customerId = "marija",
                customer = "Marija",
                location = "Aerodrom",
                notes = "Breaker replaced",
                nextTime = null,
                workers = listOf(Worker("Goran", 1.5)),
                materials = listOf(
                    Material("circuit breaker 16A", 1.0, "ком"),
                    Material("switch", null, "ком"),
                ),
            ),
        ),
        question = FollowUpQuestion(
            jobIndex = 1,
            materialIndex = 1,
            text = "Switches at Marija's: how many did you fit?",
            options = listOf(1, 2, 3, 4),
        ),
    )

    val customers = listOf(
        CustomerFile(
            id = "petrovski",
            name = "Petrovski",
            address = "Karpoš 2, Skopje",
            phone = null,
            days = listOf(
                WorkDay(today, listOf("Goran", "Darko"), 12.5),
                WorkDay(today.minusDays(2), listOf("Goran"), 8.0),
                WorkDay(today.minusDays(3), listOf("Goran", "Darko"), 9.0),
                WorkDay(today.minusDays(4), listOf("Goran", "Darko"), 9.0),
            ),
            materials = listOf(
                Material("cable PP-Y 3x2.5", 180.0, "m"),
                Material("socket", 22.0, "ком"),
                Material("junction box", 9.0, "ком"),
                Material("switch", 6.0, "ком"),
            ),
        ),
        CustomerFile(
            id = "marija",
            name = "Marija",
            address = "Aerodrom, Skopje",
            phone = null,
            days = listOf(WorkDay(today, listOf("Goran"), 1.5)),
            materials = listOf(Material("circuit breaker 16A", 1.0, "ком")),
        ),
    )

    private val tomorrow = today.plusDays(1)

    val schedule = listOf(
        ScheduleItem(tomorrow, "08:00", "Petrovski", "Karpoš 2 · fit the board", "petrovski", "Karpoš 2, Skopje"),
        ScheduleItem(tomorrow, "13:00", "Stojanov", "Centar · site visit, new flat", null, "Centar, Skopje", suggestQuote = true),
        ScheduleItem(tomorrow, "16:30", "Supply shop", "cable 3x1.5 · 2 rolls"),
    )

    val dontForget = listOf("Distribution board for Petrovski (from yesterday's report)")

    /** Sample prices, clearly labelled as such on screen. */
    val quote = QuoteDraft(
        customer = "Stojanov",
        job = "Centar · new wiring, 60 m² flat",
        voiceNote = "three rooms, kitchen and bathroom, new board, about three days with Darko",
        labourLine = "Labour: 2 people × 3 days",
        labourHours = 48,
        hourlyRate = 600,
        materialLine = "Material (estimate)",
        materialEstimate = 35_000,
    )
}

data class QuoteDraft(
    val customer: String,
    val job: String,
    val voiceNote: String,
    val labourLine: String,
    val labourHours: Int,
    val hourlyRate: Long,
    val materialLine: String,
    val materialEstimate: Long,
) {
    val labourTotal: Long get() = labourHours * hourlyRate
    val total: Long get() = labourTotal + materialEstimate
}
