package ly.anoma.hex.keyboard

import android.content.Context
import ly.anoma.hex.R

/** Progressive one-time learning tips shown occasionally in the keyboard strip. */
internal enum class CoachTip(val key: String, val messageRes: Int) {
    SpaceLanguage("space_language", R.string.coach_tip_space_language),
    SpaceCursor("space_cursor", R.string.coach_tip_space_cursor),
    SpaceVertical("space_vertical", R.string.coach_tip_space_vertical),
    ShapeGestures("shape_gestures", R.string.coach_tip_shape_gestures),
    ServicesHub("services_hub", R.string.coach_tip_services_hub),
    HoldKeyHints("hold_key_hints", R.string.coach_tip_hold_key_hints),
    InlineCalc("inline_calc", R.string.coach_tip_inline_calc);

    companion object {
        fun of(key: String?): CoachTip? = entries.firstOrNull { it.key == key }
    }
}

internal data class CoachTipState(
    val shownCount: Int = 0,
    val used: Boolean = false,
    val dismissed: Boolean = false,
)

/** Pure-JVM rules for progressive coach tips: max 3 impressions, 24h cooldown, never in secure/compact fields,
 * stops permanently once used or dismissed. */
internal object CoachRules {
    const val MAX_IMPRESSIONS = 3
    const val COOLDOWN_MS = 24L * 60 * 60 * 1000L
    const val MIN_OPENS = 3

    fun pickNext(
        enabled: Boolean,
        secure: Boolean,
        compact: Boolean,
        openCount: Int,
        lastShownAt: Long,
        now: Long,
        states: Map<CoachTip, CoachTipState>,
    ): CoachTip? {
        if (!enabled || secure || compact) return null
        if (openCount < MIN_OPENS) return null
        if (lastShownAt > 0L && now - lastShownAt < COOLDOWN_MS) return null
        return CoachTip.entries.firstOrNull { tip ->
            val st = states[tip] ?: CoachTipState()
            !st.used && !st.dismissed && st.shownCount < MAX_IMPRESSIONS
        }
    }
}

/** Local persistence for progressive coach tips in SharedPreferences("coach_tips"). Nothing leaves the phone. */
internal object CoachTips {
    private const val PREFS = "coach_tips"
    private const val KEY_OPENS = "opens"
    private const val KEY_LAST_SHOWN = "last_shown"
    private fun shownKey(t: CoachTip) = "shown_${t.key}"
    private fun usedKey(t: CoachTip) = "used_${t.key}"
    private fun dismissedKey(t: CoachTip) = "dismissed_${t.key}"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recordOpen(context: Context) {
        val p = prefs(context)
        val n = p.getInt(KEY_OPENS, 0).coerceAtMost(10_000) + 1
        p.edit().putInt(KEY_OPENS, n).apply()
    }

    fun nextTip(context: Context, enabled: Boolean, secure: Boolean, compact: Boolean, now: Long = System.currentTimeMillis()): CoachTip? {
        val p = prefs(context)
        val openCount = p.getInt(KEY_OPENS, 0)
        val lastShownAt = p.getLong(KEY_LAST_SHOWN, 0L)
        val states = CoachTip.entries.associateWith { tip ->
            CoachTipState(
                shownCount = p.getInt(shownKey(tip), 0),
                used = p.getBoolean(usedKey(tip), false),
                dismissed = p.getBoolean(dismissedKey(tip), false),
            )
        }
        return CoachRules.pickNext(enabled, secure, compact, openCount, lastShownAt, now, states)
    }

    fun markShown(context: Context, tip: CoachTip, now: Long = System.currentTimeMillis()) {
        val p = prefs(context)
        val count = p.getInt(shownKey(tip), 0)
        p.edit()
            .putInt(shownKey(tip), count + 1)
            .putLong(KEY_LAST_SHOWN, now)
            .apply()
    }

    fun markUsed(context: Context, tip: CoachTip) {
        prefs(context).edit().putBoolean(usedKey(tip), true).apply()
    }

    fun dismiss(context: Context, tip: CoachTip) {
        prefs(context).edit().putBoolean(dismissedKey(tip), true).apply()
    }

    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
