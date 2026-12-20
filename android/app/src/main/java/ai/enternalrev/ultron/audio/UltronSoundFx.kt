package ai.enternalrev.ultron.audio

import ai.enternalrev.ultron.data.SettingsRepository
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Procedural, low-latency sci-fi earcons (adapted from the JARVIS tutorial
 * by Tech GPTx, https://github.com/techgptx/Playlist, under TAMCL v1.0): synthesized into 16-bit PCM — no
 * audio assets needed. Used for wake, standby, device actions, success and
 * error cues. Gated by the Boss's "sound effects" setting.
 */
object UltronSoundFx {
    private const val SAMPLE_RATE = 44100

    private val wakePcm: ByteArray by lazy {
        synth(300) { i, n ->
            when {
                i < ms(95) -> tone(i, 587.33, 0.3, 1174.66, attackMs = 8, decayMs = 30)
                i < ms(115) -> 0.0
                else -> {
                    val s = i - ms(115)
                    val total = n - ms(115)
                    tone(s, 880.0, 0.35, 1760.0, attackMs = 6, decayMs = (total * 0.7).toInt()) *
                        ((total - s).toDouble() / total).coerceIn(0.0, 1.0)
                }
            }
        }
    }

    private val standbyPcm: ByteArray by lazy {
        synth(270) { i, n ->
            when {
                i < ms(85) -> tone(i, 880.0, 0.25, 1760.0, attackMs = 6, decayMs = 30)
                i < ms(105) -> 0.0
                else -> {
                    val s = i - ms(105)
                    val total = n - ms(105)
                    tone(s, 587.33, 0.2, 1174.66, attackMs = 6, decayMs = (total * 0.7).toInt()) *
                        ((total - s).toDouble() / total).coerceIn(0.0, 1.0)
                }
            }
        }
    }

    private val actionPcm: ByteArray by lazy {
        synth(95) { i, n ->
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 760.0 + 360.0 * (i.toDouble() / n)
            val env = envelope(i, n, 4, 40)
            (sin(2 * PI * freq * t) * env * 0.8)
        }
    }

    private val successPcm: ByteArray by lazy {
        synth(240) { i, n ->
            when {
                i < ms(80) -> tone(i, 659.25, 0.25, 1318.5, attackMs = 5, decayMs = 28)
                i < ms(105) -> 0.0
                else -> {
                    val s = i - ms(105)
                    val total = n - ms(105)
                    tone(s, 987.77, 0.3, 1975.5, attackMs = 5, decayMs = (total * 0.65).toInt()) *
                        ((total - s).toDouble() / total).coerceIn(0.0, 1.0)
                }
            }
        }
    }

    private val errorPcm: ByteArray by lazy {
        synth(240) { i, n ->
            when {
                i < ms(105) -> tone(i, 311.13, 0.35, 155.56, attackMs = 5, decayMs = 40)
                i < ms(125) -> 0.0
                else -> {
                    val s = i - ms(125)
                    val total = n - ms(125)
                    tone(s, 207.65, 0.3, 103.83, attackMs = 5, decayMs = (total * 0.7).toInt()) *
                        ((total - s).toDouble() / total).coerceIn(0.0, 1.0)
                }
            }
        }
    }

    fun wake(context: Context) = play(context, wakePcm)
    fun standby(context: Context) = play(context, standbyPcm)
    fun action(context: Context) = play(context, actionPcm)
    fun success(context: Context) = play(context, successPcm)
    fun error(context: Context) = play(context, errorPcm)

    private fun enabled(context: Context): Boolean = try {
        SettingsRepository(context.applicationContext).load().soundFx
    } catch (_: Exception) {
        true
    }

    private fun play(context: Context, pcm: ByteArray) {
        if (!enabled(context)) return
        Thread {
            var track: AudioTrack? = null
            try {
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
                track = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(pcm.size)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                val durationMs = (pcm.size / 2 * 1000L) / SAMPLE_RATE
                Thread.sleep(durationMs + 60)
            } catch (_: Exception) {
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Exception) {
                }
            }
        }.start()
    }

    private fun ms(v: Int): Int = (SAMPLE_RATE * v) / 1000

    private fun envelope(i: Int, n: Int, attackMs: Int, decayMs: Int): Double {
        val attack = (i.toDouble() / ms(attackMs).coerceAtLeast(1)).coerceAtMost(1.0)
        val decay = ((n - i).toDouble() / ms(decayMs).coerceAtLeast(1)).coerceIn(0.0, 1.0)
        return attack * decay
    }

    private fun tone(
        sampleIndex: Int,
        freq: Double,
        overtone: Double,
        overtoneFreq: Double,
        attackMs: Int,
        decayMs: Int,
    ): Double {
        val t = sampleIndex.toDouble() / SAMPLE_RATE
        val attack = (sampleIndex.toDouble() / ms(attackMs).coerceAtLeast(1)).coerceAtMost(1.0)
        val decay = (1.0 - sampleIndex.toDouble() / ms(decayMs).coerceAtLeast(1)).coerceIn(0.0, 1.0)
        val env = attack * decay
        val wave = sin(2 * PI * freq * t) + overtone * sin(2 * PI * overtoneFreq * t)
        return wave * env * 0.55
    }

    private fun synth(durationMs: Int, sample: (Int, Int) -> Double): ByteArray {
        val total = ms(durationMs)
        val buffer = ByteArray(total * 2)
        var idx = 0
        for (i in 0 until total) {
            val v = (sample(i, total) * 16000.0).toInt().coerceIn(-32767, 32767)
            buffer[idx++] = (v and 0xFF).toByte()
            buffer[idx++] = ((v shr 8) and 0xFF).toByte()
        }
        return buffer
    }
}
