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
        /** Null for anything that isn't a sane release from [channel]: one of its release files, a SHA-256, a size. */
        fun parse(text: String, channel: String): Release? = runCatching {
            val o = AiJson.parseObject(text) ?: return null
            val apk = o.obj("apk") ?: return null
            val notes = o.arr("notes").orEmpty()
                .mapNotNull { (it as? Json.Str)?.value?.take(200) }
                .take(8)
            Release(
                code = o.long("versionCode") ?: return null,
                name = o.str("versionName") ?: return null,
                version = o.str("version") ?: o.str("versionName") ?: return null,
                url = apk.str("url") ?: return null,
                size = apk.long("size") ?: return null,
                sha256 = apk.str("sha256")?.lowercase() ?: return null,
                minSdk = (o.long("minSdk") ?: 31L).toInt(),
                date = o.str("published") ?: "",
                notes = notes,
            )
        }.getOrNull()?.takeIf {
            it.code > 0 && it.size in 1..400_000_000 && it.sha256.matches(Regex("[0-9a-f]{64}")) &&
                isAllowedReleaseUrl(it.url, channel)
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
        return Release.parse(text, channel) ?: throw Failure(Updates.Problem.Server)
    }

    /** Streams [release] into [target] with live progress, verifies exact byte size and SHA-256, and cleans old APKs. */
    fun download(release: Release, target: File, cancelled: () -> Boolean, onProgress: (Int) -> Unit) {
        val dir = target.parentFile ?: throw Failure(Updates.Problem.Server)
        if (!dir.isDirectory && !dir.mkdirs()) throw Failure(Updates.Problem.Server)
        val part = File(dir, "${target.name}.part")
        part.delete()
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        var lastPct = -1
        try {
            open(URL(release.url)).use { http ->
                val expectedLength = http.contentLengthLong
                if (expectedLength > 0L && expectedLength != release.size) throw Failure(Updates.Problem.Verify)
                http.inputStream.use { input ->
                    FileOutputStream(part).use { out ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            if (cancelled()) throw Failure(Updates.Problem.Connection)
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > release.size + 4096L) throw Failure(Updates.Problem.Verify)
                            out.write(buffer, 0, n)
                            digest.update(buffer, 0, n)
                            val pct = ((total * 100L) / release.size.coerceAtLeast(1L)).coerceIn(0, 100).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                        out.fd.sync()
                    }
                }
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (total != release.size || actualSha != release.sha256) {
                part.delete()
                throw Failure(Updates.Problem.Verify)
            }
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
            part.delete()
            throw e
        } catch (e: Exception) {
            part.delete()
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

    private fun open(start: URL): HttpsURLConnection {
        var target = start
        repeat(6) {
            if (!allowed(target)) throw Failure(Updates.Problem.Server)
            val http = target.openConnection() as HttpsURLConnection
            try {
                http.instanceFollowRedirects = false
                http.connectTimeout = 15_000; http.readTimeout = 45_000
                http.useCaches = false
                http.setRequestProperty("User-Agent", "HexARUpdater/1")
                http.setRequestProperty("Accept-Encoding", "identity")
                when (http.responseCode) {
                    200 -> return http
                    301, 302, 303, 307, 308 -> target = URL(target, http.getHeaderField("Location") ?: throw Failure(Updates.Problem.Server))
                    else -> throw Failure(Updates.Problem.Server)
                }
            } catch (e: IOException) {
                http.disconnect(); throw Failure(Updates.Problem.Connection)
            } catch (e: Failure) {
                http.disconnect(); throw e
            }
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
