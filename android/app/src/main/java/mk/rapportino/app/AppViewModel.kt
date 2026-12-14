package mk.rapportino.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import mk.rapportino.app.data.CustomerFile
import mk.rapportino.app.data.DailyReport
import mk.rapportino.app.data.SampleData
import mk.rapportino.app.data.ScheduleItem
import mk.rapportino.app.recording.Outbox
import java.io.File

/**
 * App state. Reports, customers and the schedule are sample data until the backend exists;
 * voice notes are real recordings kept in the app's private outbox folder.
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val outbox = Outbox(File(app.filesDir, "outbox"))

    private val _report = MutableStateFlow(SampleData.report)
    val report: StateFlow<DailyReport> = _report.asStateFlow()

    private val _pending = MutableStateFlow(outbox.pending())
    val pending: StateFlow<List<File>> = _pending.asStateFlow()

    val customers: List<CustomerFile> = SampleData.customers
    val schedule: List<ScheduleItem> = SampleData.schedule

    fun customer(id: String?): CustomerFile? = customers.firstOrNull { it.id == id }

    fun answer(qty: Int) = _report.update { it.answer(qty) }

    fun confirm() = _report.update { it.copy(confirmed = true) }

    fun onRecordingSaved() {
        _pending.value = outbox.pending()
    }
}
