package ly.anoma.hex.updates

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class HexArUpdatesChannelTest {
    private val channel = "https://raw.githubusercontent.com/SMSMy/Hex-Plus/main/latest.json"
    private val validUrl = "https://github.com/SMSMy/Hex-Plus/releases/download/v0.3.0-plus/Hex-Plus-0.3.0-plus.apk"
    private val validSha = "a".repeat(64)

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun json(
        url: String = validUrl,
        sha: String = validSha,
        size: Long = 76_000_000L,
        code: Long = 9L,
        minSdk: Long = 31L,
        versionName: String = "0.3.1-plus",
        version: String = "0.3.1-plus",
        includeMinSdk: Boolean = true,
    ): String = """
        {
          "versionCode": $code,
          "versionName": "$versionName",
          "version": "$version",
          "minSdk": $minSdk,
          "published": "2026-12-24T21:00:00Z",
          "notes": ["Arabic predictive improvements", "In-app updater"],
          "apk": {
            "url": "$url",
            "size": $size,
            "sha256": "$sha"
          }
        }
    """.trimIndent().let { body ->
        if (includeMinSdk) body else body.lines().filterNot { it.contains("\"minSdk\"") }.joinToString("\n")
    }

    private fun release(
        code: Long = 9L,
        version: String = "0.3.1-plus",
        bytes: ByteArray = "signed-apk-bytes".toByteArray(),
    ): Release = Release(
        code = code,
        name = version,
        version = version,
        url = validUrl,
        size = bytes.size.toLong(),
        sha256 = sha256Hex(bytes),
        minSdk = 31,
        date = "2026-12-24",
        notes = emptyList(),
    )

    @Test fun parsesValidHexPlusReleaseAndRoundTripsJson() {
        val parsed = Release.parse(json(), channel)
        assertNotNull(parsed)
        parsed!!
        assertEquals(9L, parsed.code)
        assertEquals("0.3.1-plus", parsed.name)
        assertEquals("0.3.1-plus", parsed.version)
        assertEquals(validUrl, parsed.url)
        assertEquals(76_000_000L, parsed.size)
        assertEquals(validSha, parsed.sha256)
        assertEquals(2, parsed.notes.size)
        assertTrue(isAllowedReleaseUrl(parsed.url, channel))

        val roundTrip = Release.parse(parsed.json(), channel)
        assertNotNull(roundTrip)
        assertEquals(parsed.code, roundTrip!!.code)
        assertEquals(parsed.url, roundTrip.url)
        assertEquals(parsed.sha256, roundTrip.sha256)
    }

    @Test fun installPlanNeverFallsBackToExternalBrowserOnUriFailure() {
        assertEquals(
            UpdateLogic.InstallPlan.RequestInstallerPermission,
            UpdateLogic.installPlan(canRequestInstall = false, packageUriAvailable = true),
        )
        assertEquals(
            UpdateLogic.InstallPlan.InstallPackage,
            UpdateLogic.installPlan(canRequestInstall = true, packageUriAvailable = true),
        )
        assertEquals(
            UpdateLogic.InstallPlan.FailInstall,
            UpdateLogic.installPlan(canRequestInstall = true, packageUriAvailable = false),
        )
    }

    @Test fun resumesPendingInstallOnlyWhenPermissionGrantedAndSameReadyRelease() {
        val r11 = release(code = 11L, version = "0.3.3-plus")
        val r12 = release(code = 12L, version = "0.3.4-plus")
        val apk = File("Hex-Plus-0.3.3-plus.apk")
        val ready11 = Updates.State.ReadyToInstall(r11, apk)
        val ready12 = Updates.State.ReadyToInstall(r12, apk)

        assertTrue(UpdateLogic.shouldResumePendingInstall(11L, canRequestInstall = true, currentState = ready11))
        assertFalse(UpdateLogic.shouldResumePendingInstall(11L, canRequestInstall = false, currentState = ready11))
        assertFalse(UpdateLogic.shouldResumePendingInstall(null, canRequestInstall = true, currentState = ready11))
        assertFalse(UpdateLogic.shouldResumePendingInstall(11L, canRequestInstall = true, currentState = ready12))
        assertFalse(UpdateLogic.shouldResumePendingInstall(11L, canRequestInstall = true, currentState = Updates.State.Available(r11)))
    }

    @Test fun rejectsWrongRepoHttpQueryAndInvalidFields() {
        assertNull(Release.parse(json(url = "https://github.com/other/Hex-Plus/releases/download/v0.3.1-plus/Hex-Plus.apk"), channel))
        assertNull(Release.parse(json(url = "http://github.com/SMSMy/Hex-Plus/releases/download/v0.3.1-plus/Hex-Plus.apk"), channel))
        assertNull(Release.parse(json(url = "$validUrl?token=abc"), channel))
        assertNull(Release.parse(json(sha = "not-sha256"), channel))
        assertNull(Release.parse(json(size = 0L), channel))
        assertNull(Release.parse(json(code = 0L), channel))
        assertFalse(isAllowedReleaseUrl("https://github.com/SMSMy/other/releases/download/v1/a.apk", channel))
    }

    @Test fun validatesMinSdkBoundsAndDefaultsWhenMissing() {
        assertEquals(31, Release.parse(json(minSdk = 31), channel)?.minSdk)
        assertEquals(1, Release.parse(json(minSdk = 1), channel)?.minSdk)
        assertEquals(1000, Release.parse(json(minSdk = 1000), channel)?.minSdk)

        // Out-of-range and overflow values are rejected instead of truncating via toInt().
        assertNull(Release.parse(json(minSdk = 0), channel))
        assertNull(Release.parse(json(minSdk = -1), channel))
        assertNull(Release.parse(json(minSdk = 1001), channel))
        assertNull(Release.parse(json(minSdk = 4294967327L), channel))
        assertNull(Release.parse(json(minSdk = 2147483648L), channel))

        // Missing minSdk falls back to Android 12 (API 31).
        val withoutMinSdk = json(includeMinSdk = false)
        assertFalse(withoutMinSdk.contains("minSdk"))
        assertEquals(31, Release.parse(withoutMinSdk, channel)?.minSdk)
    }

    @Test fun rejectsPathTraversalVersionAndNameAndAllowsValidVersions() {
        assertTrue(isSafeReleaseVersion("0.3.0-plus"))
        assertTrue(isSafeReleaseVersion("1.2.3+build.4"))
        assertFalse(isSafeReleaseVersion(""))
        assertFalse(isSafeReleaseVersion("v/../../../evil"))
        assertFalse(isSafeReleaseVersion("0.3\\..\\evil"))
        assertFalse(isSafeReleaseVersion("0.3..1"))
        assertFalse(isSafeReleaseVersion("a".repeat(33)))

        assertNull(Release.parse(json(version = "v/../../../evil"), channel))
        assertNull(Release.parse(json(versionName = "v/../../../evil"), channel))
        assertNull(Release.parse(json(version = "0.3..1"), channel))
        assertNull(Release.parse(json(version = "0.3\\evil"), channel))
        assertNull(Release.parse(json(version = ""), channel))
        assertNull(Release.parse(json(version = "v" + "1".repeat(32)), channel))
        assertNotNull(Release.parse(json(version = "0.3.2-plus", versionName = "0.3.2-plus"), channel))
    }

    @Test fun parsesBomPrefixedLatestJson() {
        val withBom = "\uFEFF" + json()
        assertNull(Release.parse(withBom, channel))
        val parsed = Channel.parseLatest(withBom, channel)
        assertNotNull(parsed)
        assertEquals(9L, parsed!!.code)
        assertEquals("0.3.1-plus", parsed.version)
    }

    @Test fun verifiesCachedApkSha256AndSize() {
        val dir = Files.createTempDirectory("hexplus-updater-test").toFile()
        try {
            val apk = File(dir, "Hex-Plus-0.3.0-plus.apk")
            val bytes = "signed-apk-bytes".toByteArray()
            apk.writeBytes(bytes)
            val r = release(code = 8L, version = "0.3.0-plus", bytes = bytes)
            assertTrue(Channel.hasVerifiedApk(apk, r))

            // A single changed byte must fail verification.
            apk.writeBytes("signed-apk-bytez".toByteArray())
            assertFalse(Channel.hasVerifiedApk(apk, r))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun cancelBeforeRenameDoesNotReplaceTargetAndDeletesPart() {
        val dir = Files.createTempDirectory("hexplus-updater-cancel").toFile()
        try {
            val target = File(dir, "Hex-Plus-0.3.1-plus.apk")
            val part = File(dir, "Hex-Plus-0.3.1-plus.apk.part")
            val oldBytes = "previous-valid-apk".toByteArray()
            val newBytes = "new-verified-apk-bytes".toByteArray()
            target.writeBytes(oldBytes)
            val r = release(bytes = newBytes)
            val cancelled = AtomicBoolean(false)
            val progress = mutableListOf<Int>()

            try {
                Channel.streamVerifiedToFile(
                    release = r,
                    dir = dir,
                    target = target,
                    part = part,
                    input = ByteArrayInputStream(newBytes),
                    cancelled = { cancelled.get() },
                    onProgress = { progress.add(it) },
                    beforeRename = { cancelled.set(true) },
                )
                fail("Expected cancellation failure")
            } catch (e: Channel.Failure) {
                assertEquals(Updates.Problem.Connection, e.problem)
            }

            assertFalse(part.exists())
            assertEquals("previous-valid-apk", target.readText())
            assertFalse(100 in progress)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun cancelHandleUnblocksBlockedInputStream() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val closed = AtomicBoolean(false)
        val blocking = object : InputStream() {
            override fun read(): Int {
                started.countDown()
                try {
                    release.await(5, TimeUnit.SECONDS)
                } catch (_: InterruptedException) {
                    throw IOException("interrupted")
                }
                throw IOException("closed")
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int = read()

            override fun close() {
                closed.set(true)
                release.countDown()
            }
        }
        val handle = DownloadCancel()
        val dir = Files.createTempDirectory("hexplus-updater-unblock").toFile()
        val exec = Executors.newSingleThreadExecutor()
        try {
            val done = CountDownLatch(1)
            val target = File(dir, "Hex-Plus-0.3.1-plus.apk")
            val part = File(dir, "Hex-Plus-0.3.1-plus.apk.part")
            val r = release(bytes = "hello".toByteArray())
            handle.attachStream(blocking)
            exec.execute {
                try {
                    Channel.streamVerifiedToFile(
                        release = r,
                        dir = dir,
                        target = target,
                        part = part,
                        input = blocking,
                        cancelled = { handle.isCancelled() },
                        onProgress = {},
                    )
                } catch (_: Channel.Failure) {
                    // Expected cancellation.
                } finally {
                    handle.detach()
                    done.countDown()
                }
            }
            assertTrue(started.await(2, TimeUnit.SECONDS))
            handle.cancel()
            assertTrue(done.await(2, TimeUnit.SECONDS))
            assertTrue(closed.get())
            assertFalse(part.exists())
            assertFalse(target.exists())
        } finally {
            exec.shutdownNow()
            dir.deleteRecursively()
        }
    }

    @Test fun checkCompletionDoesNotClobberDownloadingOrReadyToInstall() {
        val r9 = release(code = 9L, version = "0.3.1-plus")
        val r10 = release(code = 10L, version = "0.3.2-plus")
        val apk9 = File("Hex-Plus-0.3.1-plus.apk")

        // Check finishing while downloading is ignored completely.
        val whileDownloading = UpdateLogic.onCheckCompleted(
            current = Updates.State.Downloading(r9, 42),
            downloading = true,
            manual = true,
            outcome = UpdateLogic.CheckOutcome(r10, compatible = true, verifiedApk = null),
        )
        assertTrue(whileDownloading.ignore)
        assertTrue(whileDownloading.state is Updates.State.Downloading)

        // Manual check failure with ReadyToInstall preserves ReadyToInstall and surfaces feedback.
        val failedWithReady = UpdateLogic.onCheckCompleted(
            current = Updates.State.ReadyToInstall(r9, apk9),
            downloading = false,
            manual = true,
            outcome = UpdateLogic.CheckOutcome(null, compatible = false, verifiedApk = null, failureProblem = Updates.Problem.Connection),
        )
        assertFalse(failedWithReady.ignore)
        assertTrue(failedWithReady.state is Updates.State.ReadyToInstall)
        assertEquals(UpdateLogic.CheckFeedback.Failed, failedWithReady.feedback)

        // Check returning same release while ReadyToInstall preserves ReadyToInstall.
        val sameWhileReady = UpdateLogic.onCheckCompleted(
            current = Updates.State.ReadyToInstall(r9, apk9),
            downloading = false,
            manual = false,
            outcome = UpdateLogic.CheckOutcome(r9, compatible = true, verifiedApk = null),
        )
        assertTrue(sameWhileReady.state is Updates.State.ReadyToInstall)

        // Manual check start keeps ReadyToInstall visible while marking feedback Checking.
        val (startState, startFb) = UpdateLogic.onCheckStarted(
            current = Updates.State.ReadyToInstall(r9, apk9),
            currentFeedback = UpdateLogic.CheckFeedback.None,
            manual = true,
        )
        assertTrue(startState is Updates.State.ReadyToInstall)
        assertEquals(UpdateLogic.CheckFeedback.Checking, startFb)
    }

    @Test fun badgeDismissAppliesAcrossAllActiveStates() {
        val r9 = release(code = 9L, version = "0.3.1-plus")
        val r10 = release(code = 10L, version = "0.3.2-plus")
        val apk9 = File("Hex-Plus-0.3.1-plus.apk")

        assertEquals(9L, UpdateLogic.releaseCodeOf(Updates.State.Available(r9)))
        assertEquals(9L, UpdateLogic.releaseCodeOf(Updates.State.Downloading(r9, 50)))
        assertEquals(9L, UpdateLogic.releaseCodeOf(Updates.State.ReadyToInstall(r9, apk9)))

        assertNull(UpdateLogic.badgeFor(Updates.State.Available(r9), dismissedCode = 9L, "Update", "Install"))
        assertNull(UpdateLogic.badgeFor(Updates.State.Downloading(r9, 50), dismissedCode = 9L, "Update", "Install"))
        assertNull(UpdateLogic.badgeFor(Updates.State.ReadyToInstall(r9, apk9), dismissedCode = 9L, "Update", "Install"))

        // A newer release shows again even after dismissing the earlier code.
        assertNotNull(UpdateLogic.badgeFor(Updates.State.Available(r10), dismissedCode = 9L, "Update", "Install"))
        assertNotNull(UpdateLogic.badgeFor(Updates.State.Downloading(r10, 25), dismissedCode = 9L, "Update", "Install"))
        assertNotNull(UpdateLogic.badgeFor(Updates.State.ReadyToInstall(r10, apk9), dismissedCode = 9L, "Update", "Install"))
    }

    @Test fun cleanCacheDirRemovesStaleAndPartFilesOnly() {
        val dir = Files.createTempDirectory("hexplus-updater-clean").toFile()
        try {
            val keep = File(dir, "Hex-Plus-0.3.1-plus.apk").apply { writeText("new") }
            val oldApk = File(dir, "Hex-Plus-0.3.0-plus.apk").apply { writeText("old") }
            val stalePart = File(dir, "Hex-Plus-0.3.1-plus.apk.part").apply { writeText("part") }
            val unrelated = File(dir, "note.txt").apply { writeText("keep") }

            Channel.cleanCacheDir(dir, keep = keep)

            assertTrue(keep.exists())
            assertFalse(oldApk.exists())
            assertFalse(stalePart.exists())
            assertTrue(unrelated.exists())

            Channel.cleanCacheDir(dir, keep = null)
            assertFalse(keep.exists())
            assertTrue(unrelated.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun downloadRejectsPathTraversalTargetBeforeCreatingDirs() {
        val dir = Files.createTempDirectory("hexplus-updater-traversal").toFile()
        try {
            val escaped = File(dir, "sub/../../escaped.apk")
            val r = release(version = "0.3.1-plus", bytes = "abc".toByteArray())
            try {
                Channel.download(r, escaped, cancelled = { false }, onProgress = {}, cacheRoot = dir)
                fail("Expected Server failure for path traversal target")
            } catch (e: Channel.Failure) {
                assertEquals(Updates.Problem.Server, e.problem)
            }
            assertFalse(File(dir, "sub").exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
