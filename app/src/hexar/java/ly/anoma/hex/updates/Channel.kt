package ly.anoma.hex.updates

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection
import ly.anoma.hex.R
import ly.anoma.hex.speech.AiJson
import ly.anoma.hex.speech.arr
import ly.anoma.hex.speech.long
import ly.anoma.hex.speech.obj
import ly.anoma.hex.speech.str
import ly.anoma.hex.words.Json

/** One published Hex+ build, as latest.json describes it. */
internal data class Release(
    val code: Long,
    val name: String,
    val version: String,
    val url: String,
    val size: Long,
    val sha256: String,
    val minSdk: Int,
    val date: String,
    val notes: List<String>,
) {
    fun json(): String = AiJson.encode(
        AiJson.obj(
            "versionCode" to Json.Num(code.toString()),
            "versionName" to AiJson.str(name),
            "version" to AiJson.str(version),
            "minSdk" to Json.Num(minSdk.toString()),
            "published" to AiJson.str(date),
            "notes" to AiJson.arr(notes.map { AiJson.str(it) }),
            "apk" to AiJson.obj(
                "url" to AiJson.str(url),
                "size" to Json.Num(size.toString()),
                "sha256" to AiJson.str(sha256),
            ),
        )
    )

    companion object {
        const val DEFAULT_MIN_SDK = 31L
        const val MIN_SDK_MIN = 1L
        const val MIN_SDK_MAX = 1000L

        /** Null for anything that isn't a sane release from [channel]: one of its release files, a SHA-256, a size. */
        fun parse(text: String, channel: String): Release? = runCatching {
            val o = AiJson.parseObject(text) ?: return null
            val apk = o.obj("apk") ?: return null
            val notes = o.arr("notes").orEmpty()
                .mapNotNull { (it as? Json.Str)?.value?.take(200) }
                .take(8)
            val rawMinSdk: Long = o.long("minSdk") ?: DEFAULT_MIN_SDK
            if (rawMinSdk !in MIN_SDK_MIN..MIN_SDK_MAX) return null
            Release(
                code = o.long("versionCode") ?: return null,
                name = o.str("versionName") ?: return null,
                version = o.str("version") ?: o.str("versionName") ?: return null,
                url = apk.str("url") ?: return null,
                size = apk.long("size") ?: return null,
                sha256 = apk.str("sha256")?.lowercase() ?: return null,
                minSdk = rawMinSdk.toInt(),
                date = o.str("published") ?: "",
                notes = notes,
            )
        }.getOrNull()?.takeIf {
            it.code > 0 && it.size in 1..400_000_000 && it.sha256.matches(Regex("[0-9a-f]{64}")) &&
                isSafeReleaseVersion(it.version) && isSafeReleaseVersion(it.name) &&
                isAllowedReleaseUrl(it.url, channel)
        }
    }
}

/** Tracks cancellation for an active download and closes/disconnects its HTTP resources off the caller thread. */
internal class DownloadCancel(
    private val abortRunner: (() -> Unit) -> Unit = { task -> abortExecutor.execute(task) },
) {
    private val cancelled = AtomicBoolean(false)
    @Volatile private var connection: HttpsURLConnection? = null
    @Volatile private var stream: InputStream? = null

    fun isCancelled(): Boolean = cancelled.get()

    fun attach(conn: HttpsURLConnection) {
        connection = conn
        if (cancelled.get()) abortAsync(conn, null)
    }

    fun attachStream(input: InputStream) {
        stream = input
        if (cancelled.get()) abortAsync(connection, input)
    }

    fun detach() {
        stream = null
        connection = null
    }

    fun cancel() {
        cancelled.set(true)
        val conn = connection
        val input = stream
        if (conn != null || input != null) {
            abortAsync(conn, input)
        }
    }

    private fun abortAsync(conn: HttpsURLConnection?, input: InputStream?) {
        abortRunner {
            runCatching { input?.close() }
            runCatching { conn?.disconnect() }
        }
    }

    companion object {
        private val abortExecutor = Executors.newSingleThreadExecutor { task ->
            Thread(task, "Hex+ updates cancel").apply { isDaemon = true }
        }
    }
}

/** Fetches and verifies Hex+ updates directly over HTTPS from GitHub Releases (no browser hand-off).
 * Requests carry nothing about the person: no identifiers, no settings, fixed user agent. */
internal object Channel {
    class Failure(val problem: Updates.Problem) : Exception()

    fun latest(context: Context): Release {
        val channel = context.getString(R.string.update_channel)
        val text = try {
            open(URL(channel)).use { http -> http.inputStream.use { it.readLimited(64 * 1024) } }
        } catch (e: IOException) {
            throw Failure(Updates.Problem.Connection)
        }
        return parseLatest(text, channel) ?: throw Failure(Updates.Problem.Server)
    }

    internal fun parseLatest(text: String, channel: String): Release? =
        Release.parse(text.removePrefix("\uFEFF"), channel)

    /** Streams [release] into [target] with live progress, verifies exact byte size and SHA-256, and cleans old APKs. */
    fun download(
        release: Release,
        target: File,
        cancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
        cancelHandle: DownloadCancel? = null,
        cacheRoot: File? = null,
    ) {
        var dir: File? = null
        var part: File? = null
        val isCancelled = { cancelled() || cancelHandle?.isCancelled() == true }
        try {
            if (!isSafeReleaseVersion(release.version)) throw Failure(Updates.Problem.Server)
            val parent = target.parentFile ?: throw Failure(Updates.Problem.Server)
            if (target.name.contains('/') || target.name.contains('\\') || ".." in target.name || !target.name.endsWith(".apk")) {
                throw Failure(Updates.Problem.Server)
            }
            if (cacheRoot != null && !isContainedIn(target, cacheRoot)) throw Failure(Updates.Problem.Server)
            if (!isContainedIn(target, parent)) throw Failure(Updates.Problem.Server)
            dir = parent
            if (!parent.isDirectory && !parent.mkdirs()) throw Failure(Updates.Problem.Server)
            val partFile = File(parent, "${target.name}.part")
            if (!isContainedIn(partFile, parent)) throw Failure(Updates.Problem.Server)
            part = partFile
            if (isCancelled()) throw Failure(Updates.Problem.Connection)
            partFile.delete()
            open(URL(release.url), cancelHandle, isCancelled).use { http ->
                val expectedLength = http.contentLengthLong
                if (expectedLength > 0L && expectedLength != release.size) throw Failure(Updates.Problem.Verify)
                http.inputStream.use { input ->
                    cancelHandle?.attachStream(input)
                    try {
                        streamVerifiedToFile(
                            release = release,
                            dir = parent,
                            target = target,
                            part = partFile,
                            input = input,
                            cancelled = isCancelled,
                            onProgress = onProgress,
                        )
                    } finally {
                        cancelHandle?.detach()
                    }
                }
            }
        } catch (e: Failure) {
            val d = dir
            if (d != null) part?.let { p -> if (isContainedIn(p, d)) p.delete() }
            throw e
        } catch (e: Exception) {
            val d = dir
            if (d != null) part?.let { p -> if (isContainedIn(p, d)) p.delete() }
            throw Failure(Updates.Problem.Connection)
        }
    }

    internal fun streamVerifiedToFile(
        release: Release,
        dir: File,
        target: File,
        part: File,
        input: InputStream,
        cancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
        beforeSync: (() -> Unit)? = null,
        beforeRename: (() -> Unit)? = null,
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        var lastPct = -1
        try {
            if (!isContainedIn(target, dir) || !isContainedIn(part, dir)) throw Failure(Updates.Problem.Server)
            FileOutputStream(part).use { out ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    if (cancelled()) throw Failure(Updates.Problem.Connection)
                    val n = input.read(buffer)
                    if (cancelled()) throw Failure(Updates.Problem.Connection)
                    if (n < 0) break
                    total += n
                    if (total > release.size + 4096L) throw Failure(Updates.Problem.Verify)
                    out.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                    val pct = ((total * 100L) / release.size.coerceAtLeast(1L)).coerceIn(0, 99).toInt()
                    if (pct != lastPct) {
                        lastPct = pct
                        onProgress(pct)
                    }
                }
                beforeSync?.invoke()
                if (cancelled()) throw Failure(Updates.Problem.Connection)
                out.fd.sync()
            }
            if (cancelled()) throw Failure(Updates.Problem.Connection)
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (total != release.size || actualSha != release.sha256) {
                part.delete()
                throw Failure(Updates.Problem.Verify)
            }
            beforeRename?.invoke()
            if (cancelled()) throw Failure(Updates.Problem.Connection)
            // Remove previous APK files in the updates cache before atomically replacing target.
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f != part && f != target && f.name.endsWith(".apk")) f.delete()
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                throw Failure(Updates.Problem.Server)
            }
            onProgress(100)
        } catch (e: Failure) {
            if (isContainedIn(part, dir)) part.delete()
            throw e
        } catch (e: Exception) {
            if (isContainedIn(part, dir)) part.delete()
            throw Failure(Updates.Problem.Connection)
        }
    }

    fun hasVerifiedApk(file: File, release: Release): Boolean = runCatching {
        if (!file.isFile || file.length() != release.size) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) } == release.sha256
    }.getOrDefault(false)

    internal fun cleanCacheDir(dir: File, keep: File?) {
        val keepCanonical = keep?.let { runCatching { it.canonicalFile }.getOrNull() }
        dir.listFiles()?.forEach { f ->
            if (!f.isFile) return@forEach
            val isApkOrPart = f.name.endsWith(".apk") || f.name.endsWith(".part")
            if (!isApkOrPart) return@forEach
            val sameAsKeep = keepCanonical != null && runCatching { f.canonicalFile }.getOrNull() == keepCanonical
            if (!sameAsKeep) f.delete()
        }
    }

    private fun open(
        start: URL,
        cancelHandle: DownloadCancel? = null,
        cancelled: () -> Boolean = { false },
    ): HttpsURLConnection {
        var target = start
        repeat(6) {
            if (cancelled()) throw Failure(Updates.Problem.Connection)
            if (!allowed(target)) throw Failure(Updates.Problem.Server)
            val http = target.openConnection() as HttpsURLConnection
            cancelHandle?.attach(http)
            try {
                http.instanceFollowRedirects = false
                http.connectTimeout = 15_000; http.readTimeout = 45_000
                http.useCaches = false
                http.setRequestProperty("User-Agent", "HexARUpdater/1")
                http.setRequestProperty("Accept-Encoding", "identity")
                when (http.responseCode) {
                    200 -> {
                        if (cancelled()) {
                            cancelHandle?.detach()
                            http.disconnect()
                            throw Failure(Updates.Problem.Connection)
                        }
                        return http
                    }
                    301, 302, 303, 307, 308 -> target = URL(target, http.getHeaderField("Location") ?: throw Failure(Updates.Problem.Server))
                    else -> throw Failure(Updates.Problem.Server)
                }
            } catch (e: IOException) {
                cancelHandle?.detach(); http.disconnect(); throw Failure(Updates.Problem.Connection)
            } catch (e: Failure) {
                cancelHandle?.detach(); http.disconnect(); throw e
            }
            cancelHandle?.detach()
            http.disconnect()
        }
        throw Failure(Updates.Problem.Server)
    }

    private fun InputStream.readLimited(limit: Int): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = read(buffer); if (n < 0) break
            out.write(buffer, 0, n); if (out.size() > limit) throw Failure(Updates.Problem.Server)
        }
        return out.toString("UTF-8")
    }
}

private val safeVersion = Regex("[A-Za-z0-9][A-Za-z0-9._+-]{0,31}")

internal fun isSafeReleaseVersion(value: String): Boolean =
    safeVersion.matches(value) && ".." !in value

internal fun isContainedIn(file: File, dir: File): Boolean = runCatching {
    file.canonicalFile.parentFile == dir.canonicalFile
}.getOrDefault(false)

internal fun isAllowedReleaseUrl(address: String, channel: String): Boolean = releaseFile(address, channel)

private val hosts = setOf("github.com", "raw.githubusercontent.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")

private fun allowed(url: URL) =
    url.protocol == "https" && url.userInfo == null && url.port in listOf(-1, 443) && url.host.lowercase() in hosts

private fun releaseFile(address: String, channel: String) = runCatching {
    val url = URL(address); val from = URL(channel)
    val repo = Regex("/([^/]+/[^/]+)/").find(from.path)!!.groupValues[1]
    from.host.lowercase() == "raw.githubusercontent.com" && url.protocol == "https" && url.host.lowercase() == "github.com" &&
        url.port in listOf(-1, 443) && url.userInfo == null && url.query == null && url.ref == null &&
        Regex("/" + Regex.escape(repo) + "/releases/download/[A-Za-z0-9][\\w.-]*/[A-Za-z0-9][\\w.-]*\\.apk").matches(url.path)
}.getOrDefault(false)

private inline fun <T : HttpURLConnection, R> T.use(block: (T) -> R): R = try { block(this) } finally { disconnect() }
