package mk.rapportino.app.data

import org.json.JSONArray
import java.io.File
import java.util.UUID

/**
 * The client list on this phone, so picking or adding a client works without signal.
 * New and changed clients wait here until [mk.rapportino.app.recording.Sender] has sent them.
 * One app-private JSON file per account. The screens and the upload worker both use it, hence the lock.
 */
class CustomerStore(private val file: File, private val clock: () -> Long = System::currentTimeMillis) {

    /** The client used last comes first. */
    fun all(): List<CustomerFile> = synchronized(lock) { read() }.sortedByDescending { it.lastUsedAt }

    /** Clients the server doesn't have yet, or has with old details. */
    fun unsent(): List<CustomerFile> = all().filter { !it.synced }

    fun add(name: String, address: String?, phone: String?): CustomerFile {
        val c = CustomerFile(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            address = address.clean(),
            phone = phone.clean(),
            days = emptyList(),
            materials = emptyList(),
            lastUsedAt = clock(),
            synced = false,
        )
        change { it + c }
        return c
    }

    fun edit(id: String, name: String, address: String?, phone: String?) = changeOne(id) {
        it.copy(name = name.trim(), address = address.clean(), phone = phone.clean(), synced = false)
    }

    /** He recorded for this client just now. */
    fun used(id: String) = changeOne(id) { it.copy(lastUsedAt = maxOf(it.lastUsedAt, clock())) }

    /** The server has [c]. If it was edited while it was being sent, the new details still have to go. */
    fun sent(c: CustomerFile) = changeOne(c.id) {
        if (it.name == c.name && it.address == c.address && it.phone == c.phone) it.copy(synced = true) else it
    }

    /** Takes over the server's list and totals. Nothing typed on this phone is lost. */
    fun merge(server: List<CustomerFile>) = change { local ->
        val known = local.associateBy { it.id }
        val ids = server.map { it.id }.toSet()
        server.map { s ->
            val mine = known[s.id] ?: return@map s
            val latest = s.copy(lastUsedAt = maxOf(s.lastUsedAt, mine.lastUsedAt))
            if (mine.synced) latest else latest.copy(name = mine.name, address = mine.address, phone = mine.phone, synced = false)
        } + local.filter { it.id !in ids }.map { it.copy(synced = false) }
    }

    private fun changeOne(id: String, f: (CustomerFile) -> CustomerFile) = change { all -> all.map { if (it.id == id) f(it) else it } }

    private fun change(f: (List<CustomerFile>) -> List<CustomerFile>) = synchronized(lock) {
        val json = JSONArray(f(read()).map(Api::toJson)).toString()
        file.parentFile?.mkdirs()
        // Written next to it and then swapped in, so a crash halfway never leaves a broken list.
        val next = File(file.path + ".new")
        next.writeText(json)
        if (!next.renameTo(file)) {
            file.writeText(json)
            next.delete()
        }
    }

    private fun read(): List<CustomerFile> =
        if (!file.exists()) emptyList() else runCatching { Api.parseCustomers(JSONArray(file.readText())) }.getOrDefault(emptyList())

    private fun String?.clean(): String? = this?.trim()?.ifEmpty { null }

    companion object {
        private val lock = Any()

        fun of(filesDir: File, accountId: String) = CustomerStore(File(filesDir, "clients/$accountId.json"))
    }
}
