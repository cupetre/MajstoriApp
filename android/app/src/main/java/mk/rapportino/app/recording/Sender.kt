package mk.rapportino.app.recording

import mk.rapportino.app.data.ApiRejected
import mk.rapportino.app.data.CustomerFile
import mk.rapportino.app.data.CustomerStore
import java.io.File
import java.io.IOException

/** Sends what is waiting on the phone: clients first, because the server files each recording under its client. */
class Sender(
    private val customers: CustomerStore,
    private val outbox: Outbox,
    private val putCustomer: suspend (CustomerFile) -> Unit,
    private val upload: suspend (file: File, customerId: String?) -> Unit,
) {
    /**
     * False if the connection failed and it should be tried again later.
     * What the server refuses stays on the phone, and does not hold up the rest.
     */
    suspend fun run(): Boolean {
        // Read before the clients: a client added while this runs then never has a recording ahead of it.
        val notes = outbox.pending()
        try {
            for (c in customers.unsent()) unlessRefused { putCustomer(c); customers.sent(c) }
            for (f in notes) unlessRefused { upload(f, Outbox.customerId(f)); f.delete() }
        } catch (e: ApiRejected) {
            return true // logged out: it goes out after the next log in
        } catch (e: IOException) {
            return false
        }
        return true
    }

    private suspend fun unlessRefused(send: suspend () -> Unit) {
        try {
            send()
        } catch (e: ApiRejected) {
            if (e.code == 401) throw e
        }
    }
}
