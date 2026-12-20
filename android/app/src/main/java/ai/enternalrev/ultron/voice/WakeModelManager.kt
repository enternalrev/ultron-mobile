package ai.enternalrev.ultron.voice

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

sealed class WakeModelState {
    data object Missing : WakeModelState()
    data class Downloading(val progress: Float, val mb: Float) : WakeModelState()
    data object Ready : WakeModelState()
    data class Failed(val message: String) : WakeModelState()
}

/**
 * Manages the small offline Vosk English model used by the continuous
 * [VoskWakeListener]. The model (~41 MB download, ~70 MB unpacked) lives in the
 * app's private files directory and is downloaded once on demand.
 */
object WakeModelManager {
    private const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
    private const val MODEL_DIR_NAME = "vosk-model-en-us"

    private val _state = MutableStateFlow<WakeModelState>(WakeModelState.Missing)
    val state: StateFlow<WakeModelState> = _state

    @Volatile
    private var downloading = false

    @Volatile
    private var cachedModel: Model? = null

    private val lock = Any()
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun modelDir(context: Context): File = File(context.filesDir, MODEL_DIR_NAME)

    fun isReady(context: Context): Boolean = File(modelDir(context), "conf/model.conf").isFile

    fun refresh(context: Context) {
        if (downloading) return
        if (isReady(context)) {
            _state.value = WakeModelState.Ready
        } else if (_state.value !is WakeModelState.Failed) {
            _state.value = WakeModelState.Missing
        }
    }

    fun loadModel(context: Context): Model? {
        cachedModel?.let { return it }
        synchronized(lock) {
            cachedModel?.let { return it }
            if (!isReady(context)) return null
            return try {
                runCatching { LibVosk.setLogLevel(LogLevel.WARNINGS) }
                val m = Model(modelDir(context).absolutePath)
                cachedModel = m
                m
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun download(context: Context) {
        synchronized(lock) {
            if (downloading) return
            if (isReady(context)) {
                _state.value = WakeModelState.Ready
                return
            }
            downloading = true
        }
        val app = context.applicationContext
        _state.value = WakeModelState.Downloading(0f, 0f)
        Thread({
            val tmpZip = File(app.cacheDir, "wake-model.zip.part")
            val tmpDir = File(app.filesDir, "wake-model-tmp")
            try {
                tmpDir.deleteRecursively()
                tmpDir.mkdirs()
                val req = Request.Builder().url(MODEL_URL).header("User-Agent", "UltronMobile").build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IllegalStateException("Empty response")
                    val total = body.contentLength().takeIf { it > 0 } ?: 41_205_931L
                    body.byteStream().use { input ->
                        FileOutputStream(tmpZip).use { out ->
                            val buf = ByteArray(64 * 1024)
                            var readTotal = 0L
                            var lastUpdate = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                readTotal += n
                                val now = System.currentTimeMillis()
                                if (now - lastUpdate > 180L) {
                                    lastUpdate = now
                                    val frac = (readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                    _state.value = WakeModelState.Downloading(frac, readTotal / 1_048_576f)
                                }
                            }
                        }
                    }
                }
                _state.value = WakeModelState.Downloading(1f, tmpZip.length() / 1_048_576f)
                ZipInputStream(tmpZip.inputStream().buffered()).use { zis ->
                    val canonicalTmp = tmpDir.canonicalFile
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        val outFile = File(tmpDir, entry.name)
                        val canon = outFile.canonicalFile
                        if (canon != canonicalTmp && !canon.path.startsWith(canonicalTmp.path + File.separator)) {
                            throw IllegalStateException("Unsafe archive entry")
                        }
                        if (entry.isDirectory) {
                            canon.mkdirs()
                        } else {
                            canon.parentFile?.mkdirs()
                            canon.outputStream().buffered().use { os -> zis.copyTo(os) }
                        }
                    }
                }
                val root = findModelRoot(tmpDir) ?: throw IllegalStateException("Model archive was incomplete")
                val dest = modelDir(app)
                cachedModel = null
                if (dest.exists()) dest.deleteRecursively()
                if (!root.renameTo(dest)) {
                    root.copyRecursively(dest, overwrite = true)
                    root.deleteRecursively()
                }
                if (!isReady(app)) throw IllegalStateException("Model files missing after extraction")
                _state.value = WakeModelState.Ready
            } catch (e: Throwable) {
                _state.value = WakeModelState.Failed(e.message ?: "Download failed")
            } finally {
                runCatching { tmpZip.delete() }
                runCatching { tmpDir.deleteRecursively() }
                downloading = false
            }
        }, "ultron-wake-model").start()
    }

    private fun findModelRoot(dir: File): File? {
        if (File(dir, "conf/model.conf").isFile) return dir
        val children = dir.listFiles() ?: return null
        for (c in children) {
            if (!c.isDirectory) continue
            if (File(c, "conf/model.conf").isFile) return c
            val nested = c.listFiles()?.firstOrNull { it.isDirectory && File(it, "conf/model.conf").isFile }
            if (nested != null) return nested
        }
        return null
    }
}
