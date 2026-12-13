package com.amala.app.model

/** How Amla decides whether its background service should run. */
enum class BackgroundMode(val label: String) {
    ALWAYS("Always on"),
    SMART("While music plays"),
    MANUAL("Only while the app is open");

    companion object {
        fun fromKey(key: String?): BackgroundMode = entries.firstOrNull { it.name == key } ?: ALWAYS
    }
}
