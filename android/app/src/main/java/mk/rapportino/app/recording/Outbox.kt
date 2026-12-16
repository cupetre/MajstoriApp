package mk.rapportino.app.recording

import java.io.File

/** Voice notes waiting to be sent, oldest first. Lives in app-private storage. */
class Outbox(private val dir: File, private val clock: () -> Long = System::currentTimeMillis) {

    /** The name carries the client, so the two can't get separated before the note is sent. */
    fun newFile(customerId: String? = null): File {
        dir.mkdirs()
        return File(dir, "note-${clock()}${customerId?.let { "_$it" }.orEmpty()}.m4a")
    }

    fun pending(): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".m4a") && f.length() > 0 }
            ?.sortedBy { it.name }
            .orEmpty()

    companion object {
        /** The client a voice note is for; null for notes recorded before there was a client list. */
        fun customerId(note: File): String? = note.nameWithoutExtension.substringAfter('_', "").ifEmpty { null }

        /** Each account has its own folder, so a note is never sent from someone else's account. */
        fun of(filesDir: File, accountId: String?): Outbox =
            Outbox(File(filesDir, "outbox").let { if (accountId == null) it else File(it, accountId) })
    }
}
