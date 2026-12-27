package ly.anoma.hex.speech

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import javax.net.ssl.HttpsURLConnection

/** Whether the phone's network costs nothing per byte, as Android judges it: true on most Wi-Fi, false on mobile data or a
 * metered Wi-Fi (a phone's hotspot), null with no network. Android leaves the network's name and other location details
 * out of what it returns here; this is all Hex asks about the network (ACCESS_NETWORK_STATE). */
internal fun unmeteredNetwork(context: Context): Boolean? {
    val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return null
    return connectivity.getNetworkCapabilities(connectivity.activeNetwork ?: return null)?.let(::unmetered)
}
private fun unmetered(capabilities: NetworkCapabilities) = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)

/** A Wi-Fi-first download waits on a network that charges for data, unless the person chose mobile data for it. With
 * no network at all it goes ahead and fails as before, saying there's no connection. */
internal fun waitsForWifi(mobileDataChosen: Boolean, unmetered: Boolean?) = !mobileDataChosen && unmetered == false

/** A Hex screen in front of another app that must make no network request: a model download in progress does not
 * resume while it shows (Labs › Dictate from Quick Settings' sheet). */
internal interface OfflineScreen

/** Hex's network operation: an explicit, fixed model GET from Hex's own screens, each file pinned by revision, size and
 * SHA-256 ([small] from setup or Dictation settings, [english] from Labs or, with Labs › Pick the English model for this
 * phone, when Hex is opened). The keyboard never calls it. A wifiFirst download (both models, whoever asked) waits for
 * an unmetered network ([State.WaitingForWifi]) unless the person chooses mobile data. */
internal class ModelStore private constructor(private val name: String, private val size: Long, private val hash: String,
                                              private val url: String, private val extension: String,
                                              internal val wifiFirst: Boolean = false,
                                              private val gunzip: Boolean = false,
                                              private val downloadSize: Long = size,
                                              private val downloadHash: String = hash) {
    companion object {
        private const val HF_TINYASR_REV = "7a22af6ecb5b28aab96afb92be6b528b079a4d7d"
        /** Whisper small, the default speech model. */
        val small = ModelStore("whisper-small", 190085487L, "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/ggml-small-q5_1.bin", "bin",
            wifiFirst = true)
        /** Labs › Faster English dictation: NVIDIA's Parakeet TDT-CTC 110M, as transcribe.cpp's authors converted it. */
        val english = ModelStore("parakeet-tdt_ctc-110m", 135373280L, "7dd44c74a331d788a4e5f8b16913b3feb29ced22cf5613aad0e0f6cd30516296",
            "https://huggingface.co/handy-computer/parakeet-tdt_ctc-110m-gguf/resolve/1c3f0d5378fdd358905cc410a93ed9e64f52d170/parakeet-tdt_ctc-110m-Q8_0.gguf",
            "gguf", wifiFirst = true)
        /** Primary speech model of Hex+: Cohere Transcribe 2 Nano (456M, Apache-2.0, Q8_0 GGUF). */
        val cohere = ModelStore("cohere-transcribe-2.0-nano", 527797280L, "2afb16bce03e75f2c25aefc3dbc0eaba8734a98a6ddb3bba50147d6b6fcbcd89",
            "https://huggingface.co/handy-computer/cohere-transcribe-2.0-nano-gguf/resolve/e964315c3683c5c767418452ccce0819f455ac11/cohere-transcribe-2.0-nano-Q8_0.gguf",
            "gguf", wifiFirst = true)
        /** TinyASR Arabic recognizer (dkaraush/tinyasr, GPL-3.0), gzipped download -> verified unpacked .tzf. */
        val tinyAsrAr = ModelStore("tinyasr-ar", 47732701L, "9d7104277ee5cb5e6e2b66ad135ea1eea841ea43b1eb4108227e1ad47bcfaf41",
            "https://huggingface.co/dkaraush/tinyasr/resolve/$HF_TINYASR_REV/ar.tzf.gz", "tzf",
            wifiFirst = true, gunzip = true, downloadSize = 31288180L,
            downloadHash = "ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3")
        /** Silero VAD v5/v6 model required by TinyASR and TinyLID, gzipped download -> verified unpacked .onnx. */
        val tinyAsrVad = ModelStore("tinyasr-vad", 2204103L, "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31",
            "https://huggingface.co/dkaraush/tinyasr/resolve/$HF_TINYASR_REV/silero_vad.onnx.gz", "onnx",
            wifiFirst = true, gunzip = true, downloadSize = 1936861L,
            downloadHash = "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13")
        /** TinyASR English recognizer (en-es-it-pt.tzf, optional), gzipped download -> verified unpacked .tzf. */
        val tinyAsrEn = ModelStore("tinyasr-en", 36923569L, "93d31b5893148bc52012611ad0075fd84d1b51eee5b32bac8fca39fa1c8afdf3",
            "https://huggingface.co/dkaraush/tinyasr/resolve/$HF_TINYASR_REV/en-es-it-pt.tzf.gz", "tzf",
            wifiFirst = true, gunzip = true, downloadSize = 32201841L,
            downloadHash = "7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20")
        /** TinyLID spoken language detector for Automatic AR/EN routing in TinyASR, gzipped download -> verified unpacked .bin. */
        val tinyAsrLid = ModelStore("tinylid", 4443098L, "fd4535843d26625a3267b5ca269e145007c62188da718672930bb409653e64bc",
            "https://huggingface.co/dkaraush/tinyasr/resolve/$HF_TINYASR_REV/tinylid.bin.gz", "bin",
            wifiFirst = true, gunzip = true, downloadSize = 3877996L,
            downloadHash = "40237963d6012b31ac8a62a3efe887f0a1a1a07ed6dd99bf0b3e48b739029876")
        internal fun forGzipTest(name: String, size: Long, hash: String, downloadSize: Long, downloadHash: String, ext: String) =
            ModelStore(name, size, hash, "https://huggingface.co/test/$name.gz", ext, wifiFirst = true,
                gunzip = true, downloadSize = downloadSize, downloadHash = downloadHash)
    }

    enum class Problem { Connection, Server, Space }
    sealed interface State {
        data object Available : State
        data object Ready : State
        data class Retry(val problem: Problem) : State
        data class Loading(val percent: Int) : State
        /** On a network that charges for data: it starts by itself on Wi-Fi, or now with [useMobileData]. */
        data object WaitingForWifi : State
    }
    private class Failure(val problem: Problem) : Exception()
    internal class Deleted : Exception()
    private val progress = MutableStateFlow<State>(State.Available)
    val state = progress.asStateFlow()
    private var running = false
    private var waiting = false
    private var watching = false
    private var started = 0
    private var stops = 0
    /** Bumped by [delete], so a transfer in progress stops and leaves nothing behind. */
    @Volatile private var generation = 0
    /** The [generation] of the last transfer started: one stopping after [delete] cleans up only while no newer one began. */
    private var transferring = -1
    /** The installed file's name, after its SHA-256. */
    internal val fileName get() = "$name-$hash.$extension"
    private fun path(context: Context) = File(context.noBackupFilesDir, fileName)
    private fun part(context: Context) = partIn(context.noBackupFilesDir)
    private fun unpackedIn(dir: File) = File(dir, "$name-$hash.unpacked")
    private fun partIn(dir: File) = File(dir, "$name-$downloadHash.part")
    fun installed(context: Context) = installedIn(context.noBackupFilesDir)
    internal fun installedIn(dir: File) = File(dir, fileName).takeIf { it.isFile && it.length() == size }
    /** The download's size, said before it starts. */
    val megabytes get() = ((downloadSize + 500_000) / 1_000_000).toInt()
    /** The file checked against its SHA-256 in this process, so it is hashed once, not at every load. */
    @Volatile private var checked: File? = null

    /** [installed], once its contents match the pinned SHA-256 (hashed the first time in each process, on the caller's
     * thread). A file that doesn't is deleted, so its row offers the download again. */
    fun verified(context: Context) = verifiedIn(context.noBackupFilesDir)
    internal fun verifiedIn(dir: File): File? {
        val file = installedIn(dir) ?: return null
        if (checked == file) return file
        val digest = MessageDigest.getInstance("SHA-256")
        val ok = runCatching { file.inputStream().use { input -> pump(input) { buffer, count -> digest.update(buffer, 0, count) } } }.isSuccess &&
            digest.digest().joinToString("") { "%02x".format(it) } == hash
        if (ok) { checked = file; return file }
        synchronized(this) { file.delete(); if (!running) progress.value = State.Available }
        return null
    }

    /** Removes the file and any partial download, stopping a transfer in progress; [state] is Available again. */
    @Synchronized fun delete(context: Context) {
        val app = context.applicationContext
        deleteIn(app.noBackupFilesDir)
        forgetMobileData(app)
    }
    @Synchronized internal fun deleteIn(dir: File) {
        generation++
        // The transfer in progress no longer counts: a download asked for now starts at once, and the old one stops at its
        // next touch of the part file ([owned]), so it never touches the new one's.
        running = false
        waiting = false
        checked = null
        File(dir, fileName).delete(); partIn(dir).delete(); unpackedIn(dir).delete()
        progress.value = State.Available
    }
    /** Whether a transfer of the current generation runs. */
    internal val downloading: Boolean
        @Synchronized get() = running

    /** Marks a transfer started, returning the [generation] it belongs to. */
    @Synchronized internal fun begin(): Int {
        running = true; waiting = false
        transferring = generation
        return generation
    }

    /** Runs [action] on the part file only while [mine] is still the current download, checked under the same lock as
     * [delete]: a transfer it stopped throws [Deleted] here instead, so it never deletes, truncates or writes a newer
     * download's part file. */
    internal fun <T> owned(mine: Int, action: () -> T): T = synchronized(this) {
        if (generation != mine) throw Deleted()
        action()
    }

    /** Whether a transfer of [mine] that just ended was stopped by [delete]. Its own end frees the store; a stopped one
     * clears whatever it wrote last, unless a download asked for since owns the files and the state now. */
    @Synchronized internal fun endedStopped(mine: Int, dir: File): Boolean {
        if (generation == mine) { running = false; return false }
        if (transferring == mine && !waiting) { partIn(dir).delete(); unpackedIn(dir).delete(); File(dir, fileName).delete(); progress.value = State.Available }
        return true
    }

    /** Imports a locally staged model file from [uri] (e.g. a desktop `.gguf`), verifying exact size and SHA-256
     * before atomically replacing the active model. Never leaves unverified bytes behind. */
    @Synchronized fun importUri(context: Context, uri: Uri, onResult: (Boolean) -> Unit = {}) {
        val app = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        if (installed(app) != null) {
            progress.value = State.Ready
            main.post { onResult(true) }
            return
        }
        if (running) return
        val mine = begin()
        progress.value = State.Loading(0)
        Thread({
            val ok = try {
                if (app.noBackupFilesDir.usableSpace <= size + 8_000_000) throw Failure(Problem.Space)
                app.contentResolver.openInputStream(uri)?.use { input -> importStreamIn(app.noBackupFilesDir, input, mine) }
                    ?: throw Failure(Problem.Server)
            } catch (_: Deleted) {
                null
            } catch (_: Throwable) {
                false
            }
            var delivered: Boolean? = null
            synchronized(this) {
                if (endedStopped(mine, app.noBackupFilesDir)) {
                    // Cancelled while copying: leave state to delete().
                } else if (ok == true) {
                    running = false
                    waiting = false
                    checked = File(app.noBackupFilesDir, fileName)
                    forgetMobileData(app)
                    progress.value = State.Ready
                    delivered = true
                } else if (ok == false) {
                    progress.value = State.Available
                    delivered = false
                } else {
                    progress.value = State.Available
                }
            }
            delivered?.let { result -> main.post { onResult(result) } }
        }, "Hex $name import").start()
    }

    /** Copies [input] into [dir]'s part file, verifying exact [size] and [hash]; moves into place on match. */
    internal fun importStreamIn(dir: File, input: InputStream, mine: Int): Boolean {
        val part = partIn(dir)
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        owned(mine) { part.delete() }
        input.use { stream ->
            owned(mine) { FileOutputStream(part, false) }.use { output ->
                val buf = ByteArray(128 * 1024)
                while (true) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    if (n == 0) continue
                    total += n
                    if (total > size) {
                        output.close()
                        owned(mine) { part.delete() }
                        return false
                    }
                    digest.update(buf, 0, n)
                    owned(mine) {
                        output.write(buf, 0, n)
                        progress.value = State.Loading((total * 100 / size).toInt().coerceAtMost(99))
                    }
                }
                owned(mine) { output.fd.sync() }
            }
        }
        if (total != size) {
            owned(mine) { part.delete() }
            return false
        }
        if (digest.digest().joinToString("") { "%02x".format(it) } != hash) {
            owned(mine) { part.delete() }
            return false
        }
        synchronized(this) {
            if (generation != mine) throw Deleted()
            Files.move(part.toPath(), File(dir, fileName).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }
        return true
    }

    /** The person's choice to download on mobile data, kept until this file is installed or deleted, so a download that
     * resumes later doesn't wait for Wi-Fi again. */
    private fun choices(app: Context) = app.getSharedPreferences("models", Context.MODE_PRIVATE)
    private fun mobileDataChosen(app: Context) = choices(app).getBoolean("$name.mobileData", false)
    private fun forgetMobileData(app: Context) = choices(app).edit().remove("$name.mobileData").apply()

    /** Downloads now on mobile data too (the waiting row's action). */
    @Synchronized fun useMobileData(context: Context) {
        val app = context.applicationContext
        choices(app).edit().putBoolean("$name.mobileData", true).apply()
        download(app)
    }

    private var network: ConnectivityManager.NetworkCallback? = null
    /** While it waits for Wi-Fi, an unmetered network starts it if a Hex screen is in front (Android closes a backgrounded
     * app's connections; a screen coming to the front checks again). */
    private fun watchNetwork(app: Context) {
        if (network != null) return
        val connectivity = app.getSystemService(ConnectivityManager::class.java) ?: return
        network = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(changed: Network, capabilities: NetworkCapabilities) {
                if (unmetered(capabilities)) synchronized(this@ModelStore) {
                    if (progress.value == State.WaitingForWifi && started > 0) download(app)
                }
            }
        }.also { connectivity.registerDefaultNetworkCallback(it) }
    }

    @Synchronized fun refresh(context: Context) {
        val app = context.applicationContext as Application
        if (!watching) { watching = true; app.registerActivityLifecycleCallbacks(foreground) }
        if (installed(app) != null) progress.value = State.Ready
        else if (progress.value == State.Ready) progress.value = State.Available
    }

    // Android closes a backgrounded app's connections, and a swipe from recents or a reboot ends the process.
    // A started download keeps its partial file and carries on whenever a Hex screen is in front again.
    private val foreground = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (activity is OfflineScreen) return
            synchronized(this@ModelStore) {
                if (started++ == 0 && !running && (waiting || part(activity).exists()) && installed(activity) == null) download(activity)
            }
        }
        override fun onActivityStopped(activity: Activity) {
            if (activity is OfflineScreen) return
            synchronized(this@ModelStore) { if (--started == 0) stops++ }
        }
        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    /** Whether a download asked for now starts at once: always for a file that isn't Wi-Fi-first, else unless the network
     * charges for data ([unmetered] false) and the person didn't choose mobile data. A tap and Labs › Pick the English model
     * for this phone ask the same way ([download]); only Use mobile data ([useMobileData]) chooses it. */
    internal fun startsNow(mobileDataChosen: Boolean, unmetered: Boolean?) = !wifiFirst || !waitsForWifi(mobileDataChosen, unmetered)

    @Synchronized fun download(context: Context) {
        val app = context.applicationContext
        if (installed(app) != null) { progress.value = State.Ready; return }
        if (running) return
        if (!startsNow(mobileDataChosen(app), unmeteredNetwork(app))) {
            waiting = true; progress.value = State.WaitingForWifi; watchNetwork(app); return
        }
        val mine = begin()
        val part = part(app)
        progress.value = State.Loading((part.length().coerceIn(0, downloadSize) * 100 / downloadSize).toInt().coerceAtMost(99))
        val since = stops
        Thread({
            val result = try {
                val resumed = part.length() > 0
                // A resumed file that fails the checksum is discarded and fetched once more from the start.
                if (transfer(app, part, mine) || resumed && transfer(app, part, mine)) State.Ready else State.Retry(Problem.Server)
            } catch (_: Deleted) { null }
            catch (e: Failure) { State.Retry(e.problem) }
            catch (_: IOException) { State.Retry(if (app.noBackupFilesDir.usableSpace < 8_000_000) Problem.Space else Problem.Connection) }
            catch (_: Exception) { State.Retry(Problem.Server) }
            synchronized(this) {
                if (endedStopped(mine, app.noBackupFilesDir)) {
                    // Deleted while it ran: a download asked for since says how it goes.
                } else if (result == null) {
                    progress.value = State.Available
                // A Wi-Fi-first download whose Wi-Fi went away waits for it again rather than saying there's no connection.
                } else if (result == State.Retry(Problem.Connection) && (started == 0 || stops != since ||
                        !startsNow(mobileDataChosen(app), unmeteredNetwork(app)))) {
                    waiting = true
                    if (started > 0) download(app)
                } else progress.value = result
            }
        }, "Hex $name download").start()
    }

    /** Returns false, after deleting the partial file, when the finished file fails the checksum. */
    private fun transfer(app: Context, part: File, mine: Int): Boolean {
        owned(mine) { if (part.length() > downloadSize) part.delete() }
        if (app.noBackupFilesDir.usableSpace <= downloadSize - part.length() + 8_000_000) throw Failure(Problem.Space)
        val digest = MessageDigest.getInstance("SHA-256")
        var total = part.length()
        if (total > 0) part.inputStream().use { input -> pump(input) { buffer, count -> digest.update(buffer, 0, count) } }
        var http = open(total)
        if (total > 0 && if (http == null) total < downloadSize else http.responseCode == 206 && !resumes(http, total)) {
            http?.disconnect(); owned(mine) { part.delete() }; total = 0; digest.reset()
            http = open(0) ?: throw Failure(Problem.Server)
        }
        if (http != null) try {
            if (http.responseCode == 200) { total = 0; digest.reset() }
            http.inputStream.use { input ->
                owned(mine) { FileOutputStream(part, total > 0) }.use { output ->
                    pump(input) { buffer, count ->
                        total += count
                        if (total > downloadSize) throw Failure(Problem.Server)
                        digest.update(buffer, 0, count)
                        owned(mine) {
                            output.write(buffer, 0, count)
                            progress.value = State.Loading((total * 100 / downloadSize).toInt().coerceAtMost(99))
                        }
                    }
                    output.fd.sync()
                }
            }
        } finally { http.disconnect() }
        if (total < downloadSize) throw IOException("Model download ended early")
        if (digest.digest().joinToString("") { "%02x".format(it) } != downloadHash) { owned(mine) { part.delete() }; return false }
        if (gunzip) {
            if (!unpackGzipIn(app.noBackupFilesDir, part, mine)) { owned(mine) { part.delete() }; return false }
            forgetMobileData(app)
        } else {
            synchronized(this) {
                if (generation != mine) throw Deleted()
                Files.move(part.toPath(), path(app).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                forgetMobileData(app)
            }
        }
        return true
    }

    /** Decompresses gzipped [part] into the final verified file [fileName] (checking uncompressed [size] and [hash]).
     * Pure file+stream logic so it is unit-testable in JVM. Returns false if stream/size/hash mismatch. */
    internal fun unpackGzipIn(dir: File, part: File, mine: Int): Boolean {
        val unpacked = unpackedIn(dir)
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        owned(mine) { unpacked.delete() }
        val ok = try {
            GZIPInputStream(part.inputStream().buffered(128 * 1024), 64 * 1024).use { gz ->
                owned(mine) { FileOutputStream(unpacked, false) }.use { output ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val n = gz.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        total += n
                        if (total > size) return false
                        digest.update(buf, 0, n)
                        owned(mine) {
                            output.write(buf, 0, n)
                            progress.value = State.Loading((total * 100 / size).toInt().coerceAtMost(99))
                        }
                    }
                    owned(mine) { output.fd.sync() }
                }
            }
            total == size && digest.digest().joinToString("") { "%02x".format(it) } == hash
        } catch (_: Exception) {
            false
        }
        if (!ok) {
            owned(mine) { unpacked.delete() }
            return false
        }
        synchronized(this) {
            if (generation != mine) throw Deleted()
            Files.move(unpacked.toPath(), File(dir, fileName).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            part.delete()
        }
        return true
    }

    private inline fun pump(input: InputStream, each: (ByteArray, Int) -> Unit) {
        val buffer = ByteArray(128 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            each(buffer, count)
        }
    }

    private fun resumes(http: HttpsURLConnection, from: Long) =
        http.getHeaderField("Content-Range") == "bytes $from-${downloadSize - 1}/$downloadSize"

    /** Opens the model at [from] bytes; null when the server says nothing is left to send. */
    private fun open(from: Long): HttpsURLConnection? {
        var target = URL(url)
        repeat(6) {
            val host = target.host.lowercase(java.util.Locale.ROOT)
            if (target.protocol != "https" || target.userInfo != null || target.port !in listOf(-1, 443) ||
                !(host == "huggingface.co" || host.endsWith(".cdn.hf.co") || host == "cas-bridge.xethub.hf.co")) throw Failure(Problem.Server)
            val http = target.openConnection() as HttpsURLConnection
            try {
                http.instanceFollowRedirects = false
                http.connectTimeout = 15_000; http.readTimeout = 45_000
                // Android's default user agent includes the phone model and OS build.
                http.setRequestProperty("User-Agent", "HexModelDownloader/1")
                http.setRequestProperty("Accept-Encoding", "identity")
                if (from > 0) http.setRequestProperty("Range", "bytes=$from-")
                when (http.responseCode) {
                    200, 206 -> return http
                    416 -> { http.disconnect(); return null }
                    301, 302, 303, 307, 308 -> target = URL(target, http.getHeaderField("Location") ?: throw Failure(Problem.Server))
                    else -> throw Failure(Problem.Server)
                }
            } catch (e: Exception) { http.disconnect(); throw e }
            http.disconnect()
        }
        throw Failure(Problem.Server)
    }
}
