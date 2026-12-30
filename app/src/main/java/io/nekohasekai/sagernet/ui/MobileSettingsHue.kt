package app.rawline.mobile.ui

import android.graphics.Color

/** The settings root in Material You: groups and coloured icons, in the fixed colours of the system settings. */
enum class MobileSettingsHue(private val day: String, private val night: String, ink: String) {
    BLUE("#d0e4ff", "#a1c9ff", "#04409f"),
    SKY("#bde9ff", "#67d4ff", "#004d68"),
    TEAL("#acedff", "#60d5f3", "#004e5d"),
    PINK("#ffd8ef", "#ffaee4", "#8d0053"),
    PURPLE("#eedcfe", "#d9bafd", "#5629a4"),
    ORANGE("#ffdcc3", "#ffb683", "#753403"),
    YELLOW("#ffe07c", "#fcbd00", "#6d3a01"),
    GREY("#e3e3e3", "#c7c7c7", "#474747");

    val ink = Color.parseColor(ink)
    val plate get() = Color.parseColor(if (MobilePalette.light) day else night)

    companion object {
        private val byKey = mapOf(
            "qmobileGeneral" to BLUE, "qmobileTun" to SKY, "qmobileCore" to SKY,
            "qmobileDns" to TEAL, "qmobileRouting" to TEAL, "qmobileSubscription" to PINK,
            "qmobileAccountLab" to PURPLE, "qmobileVkRelay" to PURPLE,
            "qmobileAppearance" to ORANGE, "settingsBackup" to YELLOW,
            "qmobileUpdates" to GREY, "qmobileLogs" to GREY, "qmobileAbout" to GREY,
        )
        private val firstKeys = setOf("qmobileDns", "qmobileAccountLab", "qmobileAppearance", "qmobileUpdates")
        fun of(key: String?) = byKey[key]
        /** A row that opens a new group of the root. */
        fun starts(key: String?) = key in firstKeys
    }
}
