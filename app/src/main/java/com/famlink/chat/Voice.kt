package com.famlink.chat

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * Records a voice note as AAC audio in an .m4a file.
 * Mono, 22 kHz, 32 kbit/s: clear for speech and only ~4 KB per second,
 * so a 60-second note is ~240 KB and fits in one Firestore document like a photo.
 */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    fun start(): Boolean = runCatching {
        val f = File(context.cacheDir, "rec_${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioChannels(1)
        r.setAudioSamplingRate(22_050)
        r.setAudioEncodingBitRate(32_000)
        r.setOutputFile(f.absolutePath)
        r.prepare()
        r.start()
        recorder = r; file = f; startedAt = System.currentTimeMillis()
        true
    }.getOrElse { cancel(); false }

    /** Stops and returns the file + duration, or null if too short / failed. */
    fun stop(): Pair<File, Long>? {
        val r = recorder ?: return null
        val f = file
        val duration = System.currentTimeMillis() - startedAt
        recorder = null; file = null
        return try {
            r.stop()
            r.release()
            if (f == null || duration < MIN_MS) { f?.delete(); null } else f to duration
        } catch (e: RuntimeException) { // stop() throws if almost nothing was recorded
            r.release(); f?.delete(); null
        }
    }

    fun cancel() {
        runCatching { recorder?.stop() }
        recorder?.release()
        recorder = null
        file?.delete()
        file = null
    }

    companion object {
        const val MAX_MS = 60_000L
        const val MIN_MS = 700L
    }
}

/** Plays one voice note at a time; observable from Compose. */
class VoicePlayer {
    var playingId by mutableStateOf<String?>(null)
        private set
    var positionMs by mutableIntStateOf(0)
        private set
    private var player: MediaPlayer? = null

    fun toggle(id: String, path: String) {
        if (playingId == id) { stop(); return }
        stop()
        player = runCatching {
            MediaPlayer().apply {
                setDataSource(path)
                setOnCompletionListener { stop() }
                prepare()
                start()
            }
        }.getOrNull()
        if (player != null) playingId = id
    }

    fun poll() { positionMs = runCatching { player?.currentPosition }.getOrNull() ?: 0 }

    fun stop() {
        player?.release()
        player = null
        playingId = null
        positionMs = 0
    }
}
