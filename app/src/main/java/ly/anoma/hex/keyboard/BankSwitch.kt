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
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Icon
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import ly.anoma.hex.R

internal data class BankEntry(
    val packagePrefixes: List<String>,
    val aliases: List<String>,
)

internal enum class SafeOpenOutcome {
    OpenBank,
    AbortNotSwitched,
}

/** Pure rules for the banking-app keyboard switch, kept Android-free so JVM tests can exercise them. */
internal object BankSwitchRules {
    const val COOLDOWN_MS = 3_000L
    private val DIACRITICS = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val TOKEN_SPLIT = Regex("[^\\p{L}\\p{N}]+")
    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

    private val BANK_CATALOG = listOf(
        BankEntry(listOf("com.alrajhiretailapp", "com.alrajhibank"), listOf("alrajhi", "rajhi", "الراجحي", "مصرف الراجحي", "بنك الراجحي")),
        BankEntry(listOf("com.urpay"), listOf("urpay", "يورباي", "يور باي")),
        BankEntry(listOf("com.stc.pay", "com.stcpay", "sa.com.stcbank"), listOf("stcpay", "stc pay", "stc bank", "stcbank", "اس تي سي باي", "بنك اس تي سي")),
        BankEntry(listOf("com.alahli", "com.snb", "com.ncb"), listOf("snb", "alahli", "ahli", "البنك الاهلي")),
        BankEntry(listOf("com.alinma"), listOf("alinma", "inma", "الانماء", "مصرف الانماء")),
        BankEntry(listOf("com.riyadbank"), listOf("riyadbank", "riyad bank", "بنك الرياض")),
        BankEntry(listOf("com.sabb", "com.sab"), listOf("sabb", "sab", "ساب", "البنك الاول")),
        BankEntry(listOf("com.albilad", "com.bankalbilad", "com.enjaz"), listOf("albilad", "bilad", "enjaz", "البلاد", "بنك البلاد", "انجاز")),
        BankEntry(listOf("com.anb", "sa.com.anb"), listOf("anb", "arab national", "البنك العربي")),
        BankEntry(listOf("com.alfransi", "com.bsf"), listOf("bsf", "alfransi", "fransi", "الفرنسي", "السعودي الفرنسي")),
        BankEntry(listOf("com.aljazira", "com.bjaz"), listOf("aljazira", "bjaz", "الجزيره", "بنك الجزيره")),
        BankEntry(listOf("com.saib"), listOf("saib", "الاستثمار", "السعودي للاستثمار")),
        BankEntry(listOf("sa.d360", "com.d360"), listOf("d360", "دي 360", "د360")),
        BankEntry(listOf("com.barq", "sa.barq"), listOf("barq", "برق")),
        BankEntry(listOf("com.tiqmo"), listOf("tiqmo", "تيكمو", "تيقمو")),
        BankEntry(listOf("com.mobilypay"), listOf("mobilypay", "mobily pay", "موبايلي باي")),
        BankEntry(listOf("com.tamara"), listOf("tamara", "تمارا")),
        BankEntry(listOf("com.tabby"), listOf("tabby", "تابي")),
        BankEntry(listOf("com.madapay", "sa.mada"), listOf("madapay", "mada pay", "مدى", "مدى باي")),
        BankEntry(listOf("com.meem", "com.gib.meem"), listOf("meem", "ميم", "بنك ميم")),
    )

    private val EXACT_BANK_TOKENS = setOf(
        "bank", "banking", "wallet", "finance", "rajhi", "alrajhi", "urpay", "stcpay", "stcbank",
        "sabb", "sab", "snb", "anb", "bsf", "bjaz", "saib", "d360", "barq", "meem", "mada",
        "madapay", "mobilypay", "tiqmo", "enjaz", "tamara", "tabby", "alinma", "albilad", "aljazira", "alfransi",
    )

    private val UNAMBIGUOUS_STEMS = listOf(
        "bank", "rajhi", "alinma", "albilad", "aljazira", "alfransi",
        "riyadbank", "madapay", "stcpay", "stcbank", "mobilypay", "urpay",
        "بنك", "مصرف", "محفظ", "الراجحي", "الانماء", "البلاد", "الجزيره", "الفرنسي", "تمارا", "تابي", "يورباي",
    )

    fun normalizeSearch(text: String): String {
        val stripped = DIACRITICS.replace(text, "")
        val sb = StringBuilder(stripped.length)
        for (ch in stripped) {
            sb.append(
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ة' -> 'ه'
                    'ى' -> 'ي'
                    in '٠'..'٩' -> ('0'.code + (ch.code - '٠'.code)).toChar()
                    in '۰'..'۹' -> ('0'.code + (ch.code - '۰'.code)).toChar()
                    else -> ch.lowercaseChar()
                }
            )
        }
        return sb.toString().trim()
    }

    fun tokenize(normalized: String): Set<String> =
        TOKEN_SPLIT.split(normalized).filter { it.isNotEmpty() }.toSet()

    private fun matchingCatalogEntries(label: String, packageName: String): List<BankEntry> {
        val pkg = packageName.lowercase(Locale.ROOT)
        val normLabel = normalizeSearch(label)
        val tokens = tokenize("$normLabel $pkg")
        return BANK_CATALOG.filter { entry ->
            entry.packagePrefixes.any { pkg == it || pkg.startsWith("$it.") } ||
                entry.aliases.any { alias ->
                    val na = normalizeSearch(alias)
                    if (na.contains(' ')) normLabel.contains(na) else na in tokens
                }
        }
    }

    fun isLikelyBank(label: String, packageName: String): Boolean {
        if (matchingCatalogEntries(label, packageName).isNotEmpty()) return true
        val normLabel = normalizeSearch(label)
        val normPkg = packageName.lowercase(Locale.ROOT)
        val tokens = tokenize("$normLabel $normPkg")
        if (tokens.any { it in EXACT_BANK_TOKENS }) return true
        return UNAMBIGUOUS_STEMS.any { normLabel.contains(it) || normPkg.contains(it) }
    }

    fun matchesQuery(label: String, packageName: String, rawQuery: String): Boolean {
        val q = normalizeSearch(rawQuery)
        if (q.isEmpty()) return true
        val haystack = buildString {
            append(normalizeSearch(label)).append(' ')
            append(packageName.lowercase(Locale.ROOT)).append(' ')
            for (entry in matchingCatalogEntries(label, packageName)) {
                for (alias in entry.aliases) append(normalizeSearch(alias)).append(' ')
            }
        }
        val queryTokens = TOKEN_SPLIT.split(q).filter { it.isNotEmpty() }
        return queryTokens.all { haystack.contains(it) }
    }

    fun validManualPackageName(raw: String?, selfPackage: String): String? {
        val pkg = raw?.trim().orEmpty()
        if (pkg.isEmpty() || pkg == selfPackage) return null
        return pkg.takeIf { PACKAGE_REGEX.matches(it) }
    }

    fun pinnedSafeOpenPackages(pinnedIds: Iterable<String>): Set<String> =
        pinnedIds.mapNotNull { id ->
            if (id.startsWith(BankSwitch.SAFE_OPEN_PREFIX)) {
                id.removePrefix(BankSwitch.SAFE_OPEN_PREFIX).takeIf { it.isNotEmpty() }
            } else null
        }.toSet()

    fun shortShortcutLabel(appLabel: String, suffix: String, maxChars: Int = 18): String {
        val clean = appLabel.trim()
        val combined = "$clean $suffix".trim()
        return if (combined.length <= maxChars) combined else clean.take(maxChars)
    }

    fun decideSafeOpenOutcome(hexStillDefault: Boolean): SafeOpenOutcome =
        if (hexStillDefault) SafeOpenOutcome.AbortNotSwitched else SafeOpenOutcome.OpenBank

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
        pinned.filter { (id, enabled) -> (id.startsWith("safe_open_") || id == BankSwitch.RETURN_SHORTCUT_ID) && !enabled }.map { it.first }

    fun isReturnShortcutPinned(pinnedIds: Iterable<String>): Boolean =
        pinnedIds.any { it == BankSwitch.RETURN_SHORTCUT_ID }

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
    const val CHANNEL_RETURN = "back_to_hex_v2"
    private const val LEGACY_CHANNEL_RETURN = "back_to_hex"
    const val NOTIFICATION_RETURN = 7301
    const val SAFE_OPEN_PREFIX = "safe_open_"
    const val RETURN_SHORTCUT_ID = "return_to_hex_ime"

    private var liveImeRef: WeakReference<HexKeyboard>? = null
    private var liveImeReady: Boolean = false
    private val liveImeWaiters = CopyOnWriteArrayList<(HexKeyboard) -> Unit>()

    @Synchronized
    fun registerLiveIme(ime: HexKeyboard) {
        liveImeRef = WeakReference(ime)
        liveImeReady = false
    }

    fun markLiveImeReady(ime: HexKeyboard) {
        val waiting: List<(HexKeyboard) -> Unit>
        synchronized(this) {
            if (liveImeRef?.get() !== ime) return
            liveImeReady = true
            waiting = liveImeWaiters.toList()
            liveImeWaiters.clear()
        }
        for (waiter in waiting) runCatching { waiter(ime) }
    }

    @Synchronized
    fun unregisterLiveIme(ime: HexKeyboard) {
        if (liveImeRef?.get() === ime || liveImeRef?.get() == null) {
            liveImeRef = null
            liveImeReady = false
        }
    }

    @Synchronized
    fun liveImeIfReady(): HexKeyboard? {
        if (!liveImeReady) return null
        val ime = liveImeRef?.get()
        if (ime == null) {
            liveImeRef = null
            liveImeReady = false
        }
        return ime
    }

    fun awaitLiveIme(onReady: (HexKeyboard) -> Unit): () -> Unit {
        val existing = liveImeIfReady()
        if (existing != null) {
            onReady(existing)
            return {}
        }
        val waiter: (HexKeyboard) -> Unit = { ime -> onReady(ime) }
        liveImeWaiters.add(waiter)
        val now = liveImeIfReady()
        if (now != null) {
            liveImeWaiters.remove(waiter)
            onReady(now)
            return {}
        }
        return { liveImeWaiters.remove(waiter) }
    }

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
        if (!runCatching { nm.areNotificationsEnabled() }.getOrDefault(false)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = nm.getNotificationChannel(CHANNEL_RETURN) ?: return true
            if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    fun openNotificationSettings(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val channelMuted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            nm?.getNotificationChannel(CHANNEL_RETURN)?.importance == NotificationManager.IMPORTANCE_NONE
        val intent = if (channelMuted) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_RETURN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun notifyBackToHex(context: Context, bankLabel: String? = null) {
        if (!notificationsEnabled(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_RETURN) }
                val channel = NotificationChannel(
                    CHANNEL_RETURN,
                    context.getString(R.string.bank_notification_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                    description = context.getString(R.string.bank_notification_text)
                }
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
            val text = bankLabel?.takeIf { it.isNotBlank() }?.let {
                context.getString(R.string.bank_notification_text_for_app, it)
            } ?: context.getString(R.string.bank_notification_text)
            val notification = builder
                .setSmallIcon(R.drawable.ic_launcher_ar_mono)
                .setContentTitle(context.getString(R.string.bank_notification_title))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .addAction(
                    Notification.Action.Builder(
                        null,
                        context.getString(R.string.bank_notification_action),
                        pi,
                    ).build(),
                )
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setOngoing(false)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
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

    fun pinnedSafeOpenPackages(context: Context): Set<String> = runCatching {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return emptySet()
        BankSwitchRules.pinnedSafeOpenPackages(manager.pinnedShortcuts.map { it.id })
    }.getOrDefault(emptySet())

    fun isReturnShortcutPinned(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
        BankSwitchRules.isReturnShortcutPinned(manager.pinnedShortcuts.map { it.id })
    }.getOrDefault(false)

    fun pinReturnToHexShortcut(context: Context): Boolean {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!manager.isRequestPinShortcutSupported) return false
        val intent = Intent(context, ReturnToHexActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(ReturnToHexActivity.EXTRA_ALLOW_WHEN_HEX, true)
        val info = ShortcutInfo.Builder(context, RETURN_SHORTCUT_ID)
            .setShortLabel(context.getString(R.string.banking_return_shortcut_short))
            .setLongLabel(context.getString(R.string.banking_return_shortcut_label))
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        val alreadyPinned = runCatching { manager.pinnedShortcuts.any { it.id == RETURN_SHORTCUT_ID } }.getOrDefault(false)
        return if (alreadyPinned) {
            runCatching {
                manager.enableShortcuts(listOf(RETURN_SHORTCUT_ID))
                manager.updateShortcuts(listOf(info))
            }.isSuccess
        } else {
            runCatching { manager.requestPinShortcut(info, null) }.getOrDefault(false)
        }
    }

    fun appIconBitmap(context: Context, packageName: String, size: Int): Bitmap? = runCatching {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        bitmap
    }.getOrNull()

    private fun addSafeOpenBadge(bitmap: Bitmap, badgeColor: Int, ringColor: Int) {
        val canvas = Canvas(bitmap)
        val size = bitmap.width.toFloat()
        val radius = size * 0.26f
        val cx = size - radius - size * 0.04f
        val cy = size - radius - size * 0.04f
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ringColor }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeColor }
        canvas.drawCircle(cx, cy, radius + size * 0.045f, ringPaint)
        canvas.drawCircle(cx, cy, radius, fillPaint)
        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ringColor
            style = Paint.Style.STROKE
            strokeWidth = size * 0.065f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path().apply {
            moveTo(cx - radius * 0.42f, cy + radius * 0.02f)
            lineTo(cx - radius * 0.1f, cy + radius * 0.34f)
            lineTo(cx + radius * 0.46f, cy - radius * 0.34f)
        }
        canvas.drawPath(path, checkPaint)
    }

    fun safeOpenIconBitmap(context: Context, packageName: String, size: Int): Bitmap? =
        appIconBitmap(context, packageName, size)?.also {
            runCatching { addSafeOpenBadge(it, 0xFF059669.toInt(), 0xFFFFFFFF.toInt()) }
        }

    fun pinOrUpdateSafeOpenShortcut(context: Context, packageName: String, label: String): Boolean {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!manager.isRequestPinShortcutSupported) return false
        val bitmap = safeOpenIconBitmap(context, packageName, 192) ?: return false
        val intent = Intent(context, SafeOpenActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(SafeOpenActivity.EXTRA_APP, packageName)
        val shortcutId = SAFE_OPEN_PREFIX + packageName
        val shortLabel = BankSwitchRules.shortShortcutLabel(label, context.getString(R.string.banking_shortcut_short_suffix))
        val longLabel = context.getString(R.string.banking_shortcut_label, label)
        val info = ShortcutInfo.Builder(context, shortcutId)
            .setShortLabel(shortLabel)
            .setLongLabel(longLabel)
            .setIcon(Icon.createWithBitmap(bitmap))
            .setIntent(intent)
            .build()
        val alreadyPinned = runCatching { manager.pinnedShortcuts.any { it.id == shortcutId } }.getOrDefault(false)
        return if (alreadyPinned) {
            runCatching {
                manager.enableShortcuts(listOf(shortcutId))
                manager.updateShortcuts(listOf(info))
            }.isSuccess
        } else {
            runCatching { manager.requestPinShortcut(info, null) }.getOrDefault(false)
        }
    }

    fun pinSafeOpenShortcut(context: Context, packageName: String, label: String): Boolean =
        pinOrUpdateSafeOpenShortcut(context, packageName, label)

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
