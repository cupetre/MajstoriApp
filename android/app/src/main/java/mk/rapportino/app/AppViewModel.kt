package mk.rapportino.app

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mk.rapportino.app.data.Api
import mk.rapportino.app.data.CustomerFile
import mk.rapportino.app.data.DailyReport
import mk.rapportino.app.data.SampleData
import mk.rapportino.app.data.ScheduleItem
import mk.rapportino.app.recording.Outbox
import mk.rapportino.app.recording.UploadWorker
import java.io.File
import java.io.IOException

/**
 * App state. With a server set in the build (debug builds), voice notes are uploaded and the
 * report comes from the server; without one, the report is sample data. Customers and the
 * schedule are sample data either way for now.
 */
class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    val outbox = Outbox(File(app.filesDir, "outbox"))
    private val api: Api? = Api.fromBuildConfig()

    private val _report = MutableStateFlow(if (api == null) SampleData.report else null)
    val report: StateFlow<DailyReport?> = _report.asStateFlow()

    private val _pending = MutableStateFlow(outbox.pending())
    val pending: StateFlow<List<File>> = _pending.asStateFlow()

    val customers: List<CustomerFile> = SampleData.customers
    val schedule: List<ScheduleItem> = SampleData.schedule

    init {
        if (api != null) {
            if (outbox.pending().isNotEmpty()) UploadWorker.enqueue(app)
            // Each time an upload run changes state, the outbox banner catches up.
            viewModelScope.launch {
                WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(UploadWorker.NAME).collect {
                    _pending.value = outbox.pending()
                }
            }
        }
    }

    fun customer(id: String?): CustomerFile? = customers.firstOrNull { it.id == id }

    /** Fetches the newest checked report. Keeps what is shown if the server can't be reached. */
    fun refresh() {
        val api = api ?: return
        viewModelScope.launch {
            try {
                api.latestReport()?.let { _report.value = it }
            } catch (e: IOException) {
                Log.i(TAG, "Report not refreshed: ${e.message}")
            }
        }
    }

    fun answer(qty: Int) {
        _report.update { it?.answer(qty) } // shown at once; the server's version replaces it
        val id = _report.value?.id ?: return
        val api = api ?: return
        viewModelScope.launch {
            try {
                _report.value = api.answer(id, qty.toString())
            } catch (e: IOException) {
                Log.w(TAG, "Answer not sent: ${e.message}")
            }
        }
    }

    fun confirm() {
        _report.update { it?.copy(confirmed = true) }
        val id = _report.value?.id ?: return
        val api = api ?: return
        viewModelScope.launch {
            try {
                _report.value = api.confirm(id)
            } catch (e: IOException) {
                Log.w(TAG, "Confirmation not sent: ${e.message}")
            }
        }
    }

    fun onRecordingSaved() {
        _pending.value = outbox.pending()
        if (api != null) UploadWorker.enqueue(app)
    }

    private companion object {
        const val TAG = "Rapportino"
    }
}
