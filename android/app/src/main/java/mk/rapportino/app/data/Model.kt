package mk.rapportino.app.data

import java.time.LocalDate

// Mirrors pipeline/schema/extraction.schema.json (v1). Units use the schema's values ("m", "ком", ...).

data class Worker(val name: String, val hours: Double?)

data class Material(val item: String, val qty: Double?, val unit: String?)

data class Job(
    val customerId: String,
    val customer: String,
    val location: String?,
    val notes: String?,
    val nextTime: String?,
    val workers: List<Worker>,
    val materials: List<Material>,
)

/**
 * The single follow-up question for a report (rule: at most one at a time).
 * [path] is the schema path the server asks about; indexes are -1 when it is not about a material.
 */
data class FollowUpQuestion(
    val jobIndex: Int,
    val materialIndex: Int,
    val text: String,
    val options: List<Int>,
    val path: String = "",
)

/** One day's work: a job for each recording of that day, possibly for several clients. */
data class DailyReport(
    val date: LocalDate,
    val readyAt: String,
    val jobs: List<Job>,
    val question: FollowUpQuestion?,
    val confirmed: Boolean = false,
    /** The day itself, "2026-12-16": there is one report per day. */
    val id: String = date.toString(),
) {
    val totalHours: Double get() = jobs.sumOf { job -> job.workers.sumOf { it.hours ?: 0.0 } }

    /** For a short summary: a client he recorded for twice is named once. */
    val customerNames: List<String> get() = jobs.distinctBy { it.customerId }.map { it.customer }

    /** The client whose page shows this report's result; null if it covers several. */
    val onlyCustomerId: String? get() = jobs.map { it.customerId }.distinct().singleOrNull()

    /** Fills in the asked quantity and clears the question. */
    fun answer(qty: Int): DailyReport {
        val q = question ?: return this
        val newJobs = jobs.mapIndexed { ji, job ->
            if (ji != q.jobIndex) job
            else job.copy(materials = job.materials.mapIndexed { mi, m ->
                if (mi == q.materialIndex) m.copy(qty = qty.toDouble()) else m
            })
        }
        return copy(jobs = newJobs, question = null)
    }
}

data class WorkDay(val date: LocalDate, val workers: List<String>, val hours: Double)

/** A client, with the totals from the confirmed reports. Only the name is always known. */
data class CustomerFile(
    val id: String,
    val name: String,
    val address: String?,
    val phone: String?,
    val days: List<WorkDay>,
    val materials: List<Material>,
    /** Epoch millis of the last recording, or of when the client was added. */
    val lastUsedAt: Long = 0,
    /** False until the server has the latest details. */
    val synced: Boolean = true,
) {
    val totalHours: Double get() = days.sumOf { it.hours }
    val workerCount: Int get() = days.flatMap { it.workers }.distinct().size
    val since: LocalDate? get() = days.minOfOrNull { it.date }
}

data class ScheduleItem(
    val date: LocalDate,
    val time: String,
    val title: String,
    val subtitle: String,
    val customerId: String? = null,
    val address: String? = null,
    val suggestQuote: Boolean = false,
)
