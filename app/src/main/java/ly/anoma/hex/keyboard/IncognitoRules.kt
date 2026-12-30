package ly.anoma.hex.keyboard

/** Pure-JVM rules for temporary session Incognito mode (Strict PRIVACY toggle in the Services Hub).
 * When active, pauses ALL persistent learning, clipboard saving, screenshot importing, app-profile updates and AI requests. */
internal object IncognitoRules {
    fun effectiveLearnsTyping(fieldLearns: Boolean, incognito: Boolean): Boolean = fieldLearns && !incognito

    fun allowsClipboardSave(historyEnabled: Boolean, incognito: Boolean): Boolean = historyEnabled && !incognito

    fun allowsScreenshots(screenshotsEnabled: Boolean, incognito: Boolean): Boolean = screenshotsEnabled && !incognito

    fun allowsAppProfiles(profilesEnabled: Boolean, incognito: Boolean): Boolean = profilesEnabled && !incognito

    fun allowsAi(fieldAiAllowed: Boolean, incognito: Boolean): Boolean = fieldAiAllowed && !incognito

    /** Incognito indicator badge in the strip: shown in normal fields when active, hidden in password/secure fields. */
    fun showStripBadge(incognito: Boolean, secure: Boolean, idle: Boolean, choosing: Boolean, compact: Boolean): Boolean =
        incognito && !secure && idle && !choosing && !compact
}
