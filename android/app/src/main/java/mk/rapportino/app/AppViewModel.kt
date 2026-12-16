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
import mk.rapportino.app.data.Account
import mk.rapportino.app.data.Api
import mk.rapportino.app.data.ApiRejected
import mk.rapportino.app.data.CustomerFile
import mk.rapportino.app.data.DailyReport
import mk.rapportino.app.data.SampleData
import mk.rapportino.app.data.ScheduleItem
import mk.rapportino.app.data.Session
import mk.rapportino.app.data.SessionStore
import mk.rapportino.app.recording.Outbox
import mk.rapportino.app.recording.UploadWorker
import java.io.File
import java.io.IOException

enum class Answering { Idle, Sending, Failed }

/** Where log in or registration stands. [error] is a server code such as "wrong_login", or "offline". */
data class SignIn(val working: Boolean = false, val error: String? = null)

/**
 * App state. With a server set in the build (debug builds), people log in, voice notes are uploaded
 * and the report comes from the server; without one, everything is sample data and there is no log in.
 * Customers and the schedule are sample data either way for now.
 */
class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    private val sessions = SessionStore(app)
    private val hasServer = Api.fromBuildConfig(null) != null
    private var session: Session? = if (hasServer) sessions.load() else null
    private val api: Api? get() = session?.let { Api.fromBuildConfig(it) }

    private val _account = MutableStateFlow(if (hasServer) session?.account else SampleData.account)

    /** Null = show the log in screen. */
    val account: StateFlow<Account?> = _account.asStateFlow()

    private val _signIn = MutableStateFlow(SignIn())
    val signIn: StateFlow<SignIn> = _signIn.asStateFlow()

    /** The logged-in account's own outbox. */
    val outbox: Outbox get() = Outbox.of(app.filesDir, session?.account?.id)

    private val _report = MutableStateFlow(if (hasServer) null else SampleData.report)
    val report: StateFlow<DailyReport?> = _report.asStateFlow()

    private val _answering = MutableStateFlow(Answering.Idle)
    val answering: StateFlow<Answering> = _answering.asStateFlow()

    private val _pending = MutableStateFlow(outbox.pending())
    val pending: StateFlow<List<File>> = _pending.asStateFlow()

    val customers: List<CustomerFile> = SampleData.customers
    val schedule: List<ScheduleItem> = SampleData.schedule

    init {
        if (hasServer) {
            sendPending()
            // Each time an upload run changes state, the outbox banner catches up.
            viewModelScope.launch {
                WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(UploadWorker.NAME).collect {
                    _pending.value = outbox.pending()
                }
            }
        }
    }

    fun customer(id: String?): CustomerFile? = customers.firstOrNull { it.id == id }

    fun logIn(login: String, password: String) = enter { it.logIn(login, password) }

    fun register(fullName: String, phone: String, email: String, password: String, occupation: String) =
        enter { it.register(fullName, phone, email, password, occupation) }

    /** For switching between log in and registration, so an old error doesn't follow along. */
    fun clearSignInError() = _signIn.update { it.copy(error = null) }

    private fun enter(call: suspend (Api) -> Session) {
        val open = Api.fromBuildConfig(null) ?: return
        if (_signIn.value.working) return
        _signIn.value = SignIn(working = true)
        viewModelScope.launch {
            _signIn.value = try {
                val s = call(open)
                sessions.save(s)
                session = s
                _account.value = s.account
                sendPending()
                SignIn()
            } catch (e: ApiRejected) {
                SignIn(error = e.reason ?: "unknown")
            } catch (e: IOException) {
                Log.i(TAG, "Log in failed: ${e.message}")
                SignIn(error = "offline")
            }
        }
    }

    /** Unsent voice notes stay on the phone and go out the next time this person logs in. */
    fun logOut() {
        val api = api ?: return
        leave()
        viewModelScope.launch {
            try {
                api.logOut()
            } catch (e: IOException) {
                Log.i(TAG, "Server not told about the log out: ${e.message}")
            }
        }
    }

    private fun leave() {
        sessions.clear()
        session = null
        _account.value = null
        _report.value = null
        _answering.value = Answering.Idle
        _pending.value = emptyList()
    }

    /** The server no longer knows this phone (the password was reset): back to the log in screen. */
    private fun leaveIfLoggedOut(e: IOException, used: Session?) {
        if (e is ApiRejected && e.code == 401 && used == session) leave()
    }

    private fun sendPending() {
        _pending.value = outbox.pending()
        if (session != null && _pending.value.isNotEmpty()) UploadWorker.enqueue(app)
    }

    /** Fetches the newest checked report. Keeps what is shown if the server can't be reached. */
    fun refresh() {
        val api = api ?: return
        val used = session
        viewModelScope.launch {
            try {
                val latest = api.latestReport()
                if (latest != null && used == session) _report.value = latest
            } catch (e: IOException) {
                Log.i(TAG, "Report not refreshed: ${e.message}")
                leaveIfLoggedOut(e, used)
            }
        }
    }

    /** The question stays on screen until the server has saved the answer. */
    fun answer(value: String) {
        val current = _report.value ?: return
        val question = current.question ?: return
        val id = current.id
        val api = api
        val used = session
        if (api == null || id == null) {
            value.toIntOrNull()?.let { qty -> _report.update { it?.answer(qty) } } // sample data
            return
        }
        if (_answering.value == Answering.Sending) return
        _answering.value = Answering.Sending
        viewModelScope.launch {
            val result = try {
                val updated = api.answer(id, question.path, value)
                if (used == session) _report.value = updated
                Answering.Idle
            } catch (e: IOException) {
                Log.w(TAG, "Answer not saved: ${e.message}")
                leaveIfLoggedOut(e, used)
                if (e is ApiRejected && e.code == 409) {
                    refresh() // this question was already answered
                    Answering.Idle
                } else {
                    Answering.Failed
                }
            }
            _answering.value = if (used == session) result else Answering.Idle
        }
    }

    fun confirm() {
        _report.update { it?.copy(confirmed = true) }
        val id = _report.value?.id ?: return
        val api = api ?: return
        val used = session
        viewModelScope.launch {
            try {
                val updated = api.confirm(id)
                if (used == session) _report.value = updated
            } catch (e: IOException) {
                Log.w(TAG, "Confirmation not sent: ${e.message}")
                leaveIfLoggedOut(e, used)
            }
        }
    }

    fun onRecordingSaved() = sendPending()

    private companion object {
        const val TAG = "Rapportino"
    }
}
