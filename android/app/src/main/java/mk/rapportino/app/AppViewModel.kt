package mk.rapportino.app

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mk.rapportino.app.data.Account
import mk.rapportino.app.data.Api
import mk.rapportino.app.data.ApiRejected
import mk.rapportino.app.data.CustomerFile
import mk.rapportino.app.data.CustomerStore
import mk.rapportino.app.data.DailyReport
import mk.rapportino.app.data.SampleData
import mk.rapportino.app.data.ScheduleItem
import mk.rapportino.app.data.Session
import mk.rapportino.app.data.SessionStore
import mk.rapportino.app.recording.Outbox
import mk.rapportino.app.recording.UploadWorker
import java.io.File
import java.io.IOException
import java.util.UUID

enum class Answering { Idle, Sending, Failed }

/** Where log in or registration stands. [error] is a server code such as "wrong_login", or "offline". */
data class SignIn(val working: Boolean = false, val error: String? = null)

/**
 * App state. With a server set in the build (debug builds), people log in, voice notes are uploaded
 * and the report comes from the server; without one, everything is sample data and there is no log in.
 * The schedule and documents are sample data either way for now.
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

    private val _reports = MutableStateFlow(if (hasServer) emptyList() else listOf(SampleData.report))

    /** One per day, newest first. Usually just yesterday's. */
    val reports: StateFlow<List<DailyReport>> = _reports.asStateFlow()

    private val _answering = MutableStateFlow(Answering.Idle)
    val answering: StateFlow<Answering> = _answering.asStateFlow()

    private val _pending = MutableStateFlow(outbox.pending())
    val pending: StateFlow<List<File>> = _pending.asStateFlow()

    /** The logged-in account's own clients, kept on the phone. Null for sample data. */
    private val store: CustomerStore? get() = session?.let { CustomerStore.of(app.filesDir, it.account.id) }

    private val _customers = MutableStateFlow(if (hasServer) store?.all().orEmpty() else SampleData.customers)

    /** The client used last comes first. */
    val customers: StateFlow<List<CustomerFile>> = _customers.asStateFlow()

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

    fun customer(id: String?): CustomerFile? = _customers.value.firstOrNull { it.id == id }

    /** Works without signal; the server gets it with the next upload. Returns the new client's id. */
    fun addCustomer(name: String, address: String, phone: String): String {
        val store = store
        if (store == null) {
            val c = CustomerFile(UUID.randomUUID().toString(), name.trim(), address.trim().ifEmpty { null }, phone.trim().ifEmpty { null }, emptyList(), emptyList())
            _customers.update { listOf(c) + it }
            return c.id
        }
        val c = store.add(name, address, phone)
        _customers.value = store.all()
        sendPending()
        return c.id
    }

    fun editCustomer(id: String, name: String, address: String, phone: String) {
        val store = store
        if (store == null) {
            _customers.update { all ->
                all.map { if (it.id == id) it.copy(name = name.trim(), address = address.trim().ifEmpty { null }, phone = phone.trim().ifEmpty { null }) else it }
            }
            return
        }
        store.edit(id, name, address, phone)
        _customers.value = store.all()
        sendPending()
    }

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
                _customers.value = store?.all().orEmpty()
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
        _reports.value = emptyList()
        _customers.value = emptyList()
        _answering.value = Answering.Idle
        _pending.value = emptyList()
    }

    /** The server no longer knows this phone (the password was reset): back to the log in screen. */
    private fun leaveIfLoggedOut(e: IOException, used: Session?) {
        if (e is ApiRejected && e.code == 401 && used == session) leave()
    }

    private fun sendPending() {
        _pending.value = outbox.pending()
        if (_pending.value.isNotEmpty() || store?.unsent().orEmpty().isNotEmpty()) {
            if (session != null) UploadWorker.enqueue(app)
        }
    }

    /** Fetches the checked reports and the clients. Keeps what is shown if the server can't be reached. */
    fun refresh() {
        refreshReports()
        refreshCustomers()
    }

    private fun refreshCustomers() {
        val api = api ?: return
        val store = store ?: return
        val used = session
        viewModelScope.launch {
            try {
                val latest = api.customers()
                val all = withContext(Dispatchers.IO) {
                    store.merge(latest)
                    store.all()
                }
                if (used == session) {
                    _customers.value = all
                    sendPending()
                }
            } catch (e: IOException) {
                Log.i(TAG, "Clients not refreshed: ${e.message}")
                leaveIfLoggedOut(e, used)
            }
        }
    }

    private fun refreshReports() {
        val api = api ?: return
        val used = session
        viewModelScope.launch {
            try {
                val latest = api.reports()
                if (used == session) _reports.value = latest
            } catch (e: IOException) {
                Log.i(TAG, "Reports not refreshed: ${e.message}")
                leaveIfLoggedOut(e, used)
            }
        }
    }

    private fun show(updated: DailyReport) = _reports.update { all -> all.map { if (it.id == updated.id) updated else it } }

    /** The question stays on screen until the server has saved the answer. */
    fun answer(report: DailyReport, value: String) {
        val question = report.question ?: return
        val api = api
        val used = session
        if (api == null) {
            value.toIntOrNull()?.let { show(report.answer(it)) } // sample data
            return
        }
        if (_answering.value == Answering.Sending) return
        _answering.value = Answering.Sending
        viewModelScope.launch {
            val result = try {
                val updated = api.answer(report.id, question.path, value)
                if (used == session) show(updated)
                Answering.Idle
            } catch (e: IOException) {
                Log.w(TAG, "Answer not saved: ${e.message}")
                leaveIfLoggedOut(e, used)
                if (e is ApiRejected && e.code == 409) {
                    refreshReports() // this question was already answered
                    Answering.Idle
                } else {
                    Answering.Failed
                }
            }
            _answering.value = if (used == session) result else Answering.Idle
        }
    }

    fun confirm(report: DailyReport) {
        show(report.copy(confirmed = true))
        val api = api ?: return
        val used = session
        viewModelScope.launch {
            try {
                val updated = api.confirm(report.id, report.jobs.size)
                if (used == session) {
                    show(updated)
                    refreshCustomers() // its hours and material now count for the clients
                }
            } catch (e: IOException) {
                Log.w(TAG, "Confirmation not sent: ${e.message}")
                if (used == session) show(report) // not confirmed after all: the card asks again
                leaveIfLoggedOut(e, used)
                if (e is ApiRejected && e.code == 409) refreshReports() // a job was added meanwhile
            }
        }
    }

    fun onRecordingSaved(customerId: String) {
        store?.let {
            it.used(customerId)
            _customers.value = it.all()
        }
        sendPending()
    }

    private companion object {
        const val TAG = "Rapportino"
    }
}
