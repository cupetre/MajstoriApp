package mk.rapportino.app.recording

import java.io.File

/** Voice notes waiting to be sent, oldest first. Lives in app-private storage. */
class Outbox(private val dir: File, private val clock: () -> Long = System::currentTimeMillis) {

    fun newFile(): File {
        dir.mkdirs()
        return File(dir, "note-${clock()}.m4a")
    }

    fun pending(): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".m4a") && f.length() > 0 }
            ?.sortedBy { it.name }
            .orEmpty()
}
