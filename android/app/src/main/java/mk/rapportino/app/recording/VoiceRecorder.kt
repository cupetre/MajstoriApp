package mk.rapportino.app.recording

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Records one voice note as AAC/.m4a (mono, 16 kHz: what Whisper works at) into the outbox.
 * Audio never leaves app-private storage here; uploading and deleting after transcription
 * belong to the backend step that does not exist yet.
 */
class VoiceRecorder(private val context: Context, private val outbox: Outbox) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    val isRecording: Boolean get() = recorder != null

    /** Starts recording; returns false if the microphone could not be opened. */
    fun start(): Boolean {
        if (recorder != null) return true
        val target = outbox.newFile()
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000)
            r.setAudioEncodingBitRate(48_000)
            r.setOutputFile(target.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            file = target
            true
        } catch (e: Exception) {
            r.release()
            target.delete()
            false
        }
    }

    /** 0..1, for the level bars. */
    fun level(): Float = (recorder?.maxAmplitude ?: 0) / 32767f

    /** Stops and keeps the file. Returns null if nothing usable was recorded. */
    fun finish(): File? {
        val r = recorder ?: return null
        val f = file
        recorder = null
        file = null
        val ok = try {
            r.stop(); true
        } catch (e: RuntimeException) {
            false // stop() throws when almost nothing was recorded
        } finally {
            r.release()
        }
        if (!ok) f?.delete()
        return if (ok) f else null
    }

    /** Stops and throws the recording away. */
    fun cancel() {
        finish()?.delete()
    }
}
