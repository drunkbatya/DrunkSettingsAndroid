package com.drunkbatya.drunksettings.data

enum class NotifDetectMode(val storageValue: String, val label: String) {
    DIRECT("direct", "Direct (report real state)"),
    FAKE_ON("fake_on", "Fake on (always report enabled)"),
    FAKE_OFF("fake_off", "Fake off (always report disabled)");

    companion object {
        val DEFAULT = DIRECT

        fun fromStorage(value: String?): NotifDetectMode {
            return entries.firstOrNull { it.storageValue == value } ?: DEFAULT
        }
    }
}
