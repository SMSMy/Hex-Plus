package ly.anoma.hex.keyboard

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import java.util.Locale
import ly.anoma.hex.R

/** Pure rules for the banking-app keyboard switch, kept Android-free so JVM tests can exercise them. */
internal object BankSwitchRules {
    const val COOLDOWN_MS = 3_000L
    private val BANK_WORDS = listOf(
        "bank", "rajhi", "urpay", "pay", "wallet", "finance", "sabb", "riyad", "ahli", "inma", "stc",
        "mada", "meem", "barq", "d360", "amwal", "alinma", "saib", "anb", "bsf", "bjaz",
        "بنك", "مصرف", "راجحي", "الأهلي", "الاهلي", "الرياض", "محفظ", "تمارا", "تابي",
    )

    fun isLikelyBank(label: String, packageName: String): Boolean {
        val hay = (label + " " + packageName).lowercase(Locale.ROOT)
        return BANK_WORDS.any { hay.contains(it) }
    }

    fun shouldAutoSwitch(
        packageName: String?,
        selfPackage: String,
        selected: Set<String>,
        now: Long,
        lastPackage: String?,
        lastAttemptAt: Long,
        cooldownMs: Long = COOLDOWN_MS,
    ): Boolean {
        if (packageName.isNullOrBlank() || packageName == selfPackage) return false
        if (packageName !in selected) return false
        if (lastPackage == packageName && now - lastAttemptAt < cooldownMs) return false
        return true
    }

    fun shouldExcludeTarget(selfPackage: String, packageName: String, subtypeModes: List<String?>): Boolean {
        if (packageName == selfPackage) return true
        if (packageName == "com.samsung.android.svoiceime") return true
        val modes = subtypeModes.filterNotNull()
        return modes.isNotEmpty() && modes.all { it == "voice" }
    }

    fun chooseTargetId(candidateIds: List<String>, saved: String?): String? =
        if (!saved.isNullOrBlank() && saved in candidateIds) saved else candidateIds.firstOrNull()

    fun disabledSafeOpenShortcutIds(pinned: List<Pair<String, Boolean>>): List<String> =
        pinned.filter { (id, enabled) -> id.startsWith("safe_open_") && !enabled }.map { it.first }

    fun safeOpenPackage(raw: String?, selfPackage: String): String? {
        val pkg = raw?.trim().orEmpty()
        if (pkg.isEmpty() || pkg == selfPackage) return null
        if (pkg.any { it.isWhitespace() || it == '/' }) return null
        return pkg
    }
}

internal data class TargetIme(val id: String, val packageName: String, val label: String, val system: Boolean)

internal data class LaunchableApp(val packageName: String, val label: String)

/** Phone-keyboard hand-off used when a selected banking app refuses third-party keyboards (OneSpan/Knox checks). */
internal object BankSwitch {
    const val CHANNEL_RETURN = "back_to_hex"
    const val NOTIFICATION_RETURN = 7301
    const val SAFE_OPEN_PREFIX = "safe_open_"

    fun isVoiceOnlyIme(imi: InputMethodInfo): Boolean {
        val modes = runCatching { (0 until imi.subtypeCount).map { imi.getSubtypeAt(it).mode } }.getOrDefault(emptyList())
        return modes.isNotEmpty() && modes.all { it == "voice" }
    }

    fun availableTargetImes(context: Context, selfPackage: String): List<TargetIme> {
        val imm = context.getSystemService(InputMethodManager::class.java) ?: return emptyList()
        val imes = runCatching { imm.enabledInputMethodList }.getOrDefault(emptyList())
        val pm = context.packageManager
        return imes.asSequence()
            .mapNotNull { imi ->
                val modes = runCatching { (0 until imi.subtypeCount).map { imi.getSubtypeAt(it).mode } }.getOrDefault(emptyList())
                if (BankSwitchRules.shouldExcludeTarget(selfPackage, imi.packageName, modes)) null
                else TargetIme(
                    id = imi.id,
                    packageName = imi.packageName,
                    label = runCatching { imi.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: imi.packageName,
                    system = runCatching { (imi.serviceInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }.getOrDefault(false),
                )
            }
            .filterNotNull()
            .distinctBy { it.id }
            .sortedWith(compareBy<TargetIme> { !it.system }.thenBy { it.label.lowercase(Locale.ROOT) })
            .toList()
    }

    fun findTargetIme(context: Context, selfPackage: String, savedId: String?): TargetIme? {
        val list = availableTargetImes(context, selfPackage)
        val chosen = BankSwitchRules.chooseTargetId(list.map { it.id }, savedId)
        return list.firstOrNull { it.id == chosen }
    }

    fun switchToIme(ime: InputMethodService, id: String): Boolean =
        runCatching {
            ime.switchInputMethod(id)
            true
        }.getOrDefault(false)

    fun isHexDefault(context: Context): Boolean {
        val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        return current?.substringBefore('/') == context.packageName
    }

    fun notificationsEnabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching { nm.areNotificationsEnabled() }.getOrDefault(false)
    }

    fun notifyBackToHex(context: Context) {
        if (!notificationsEnabled(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_RETURN,
                    context.getString(R.string.bank_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                )
                nm.createNotificationChannel(channel)
            }
            val intent = Intent(context, ReturnToHexActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(
                context,
                NOTIFICATION_RETURN,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(context, CHANNEL_RETURN)
            else @Suppress("DEPRECATION") Notification.Builder(context)
            val notification = builder
                .setSmallIcon(R.drawable.ic_launcher_ar_mono)
                .setContentTitle(context.getString(R.string.bank_notification_title))
                .setContentText(context.getString(R.string.bank_notification_text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setShowWhen(false)
                .build()
            nm.notify(NOTIFICATION_RETURN, notification)
        }
    }

    fun cancelReturnNotification(context: Context) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_RETURN)
        }
    }

    fun canPinShortcuts(context: Context): Boolean =
        runCatching {
            context.getSystemService(ShortcutManager::class.java)?.isRequestPinShortcutSupported == true
        }.getOrDefault(false)

    fun appIconBitmap(context: Context, packageName: String, size: Int): Bitmap? = runCatching {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        bitmap
    }.getOrNull()

    fun pinSafeOpenShortcut(context: Context, packageName: String, label: String): Boolean {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!manager.isRequestPinShortcutSupported) return false
        val bitmap = appIconBitmap(context, packageName, 192) ?: return false
        val intent = Intent(context, SafeOpenActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(SafeOpenActivity.EXTRA_APP, packageName)
        val info = ShortcutInfo.Builder(context, SAFE_OPEN_PREFIX + packageName)
            .setShortLabel(context.getString(R.string.banking_shortcut_label, label))
            .setLongLabel(context.getString(R.string.banking_shortcut_label, label))
            .setIcon(Icon.createWithBitmap(bitmap))
            .setIntent(intent)
            .build()
        return runCatching { manager.requestPinShortcut(info, null) }.getOrDefault(false)
    }

    /** Re-enables pinned Safe Open icons after an app update disabled its shortcuts (no boot permission needed). */
    fun restorePinnedShortcuts(context: Context) {
        runCatching {
            val manager = context.getSystemService(ShortcutManager::class.java) ?: return
            val pinned = manager.pinnedShortcuts.map { it.id to it.isEnabled }
            val ids = BankSwitchRules.disabledSafeOpenShortcutIds(pinned)
            if (ids.isNotEmpty()) manager.enableShortcuts(ids)
        }
    }

    fun launchableApps(context: Context): List<LaunchableApp> {
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(query, 0)
            }
        }.getOrDefault(emptyList())
        return resolved.asSequence()
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg
                LaunchableApp(pkg, label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
            .toList()
    }

    fun appLabel(context: Context, packageName: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName
}
