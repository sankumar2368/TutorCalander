package com.example.model

import com.example.BuildConfig

data class AppReleaseNote(
    val versionName: String,
    val versionCode: Int,
    val releaseDate: String,
    val highlights: List<String>
)

/**
 * Centralized release metadata with a unique semantic version number for every build.
 * Bump versionCode & versionName in app/build.gradle.kts and append a note here on every update.
 */
object AppReleaseInfo {
    val currentVersionName: String = BuildConfig.VERSION_NAME
    val currentVersionCode: Int = BuildConfig.VERSION_CODE
    val currentVersionLabel: String = "v$currentVersionName (Build $currentVersionCode)"

    val changelog: List<AppReleaseNote> = listOf(
        AppReleaseNote(
            versionName = "2.2.0",
            versionCode = 3,
            releaseDate = "Dec 2026",
            highlights = listOf(
                "Instant class block cleanup whenever an iCal (.ics) link is removed, paused, or added",
                "Automatic removal of orphaned blocks left behind by previously deleted calendar links",
                "Race-condition guard prevents background or foreground syncs from restoring deleted links",
                "Exact link-ownership matching prevents legacy calendar links from colliding with new links",
                "Installed-app Update Details & What's New popup showing version number, build, and release notes",
                "Live remote update metadata check for notifying users when a newer version is published"
            )
        ),
        AppReleaseNote(
            versionName = "2.1.0",
            versionCode = 2,
            releaseDate = "Dec 2026",
            highlights = listOf(
                "Live & Upcoming badges on active and next scheduled sessions",
                "Notification log bell icon in top-right with reminder and alarm history",
                "Lock-screen popups showing student details, company, tutor & student time zones",
                "Configurable week start day (Monday, Sunday, or any weekday)",
                "Quick active time-zone switcher inside Week Calendar view",
                "Tablet adaptive layout with Navigation Rail and split Month view",
                "Date stamp on every session block and smoother grid performance",
                "Release & Update Manager with manual check and auto-update toggle"
            )
        ),
        AppReleaseNote(
            versionName = "1.0",
            versionCode = 1,
            releaseDate = "Dec 2026",
            highlights = listOf(
                "Initial release with multi-timezone DST availability, split working hours, Google Calendar & iCal sync, Week Grid, Stats, clash highlighting, and First-Class Alarm."
            )
        )
    )
}
