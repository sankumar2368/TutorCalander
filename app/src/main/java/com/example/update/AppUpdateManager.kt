package com.example.update

import android.content.Context
import android.util.Log
import com.example.model.AppReleaseInfo
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Release metadata for either an installed update ("What's New") or a newer remote version.
 * Strictly informational — never downloads or executes external code (Play Policy compliant).
 */
data class RemoteReleaseInfo(
    val versionName: String,
    val versionCode: Int,
    val releaseDate: String,
    val title: String,
    val highlights: List<String>,
    val updateUrl: String = ""
) {
    val versionLabel: String get() = "v$versionName (Build $versionCode)"
}

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val remote: RemoteReleaseInfo) : UpdateCheckResult
    data class CheckFailed(val message: String) : UpdateCheckResult
}

/**
 * Tracks installed version history locally so upgrading devices immediately see
 * the new version details, and checks the read-only Firestore doc `app_meta/latest_release`
 * for newer releases when signed in.
 */
object AppUpdateManager {

    private const val TAG = "AppUpdateManager"
    private const val PREFS_NAME = "tutor_calendar_update_prefs"
    private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
    private const val META_COLLECTION = "app_meta"
    private const val LATEST_RELEASE_DOC = "latest_release"

    fun hasPendingWhatsNew(context: Context, currentVersionCode: Int = AppReleaseInfo.currentVersionCode): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSeen = prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, 0)
        return currentVersionCode > lastSeen
    }

    fun getLastSeenVersionCode(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, 0)
    }

    fun markVersionSeen(context: Context, versionCode: Int = AppReleaseInfo.currentVersionCode) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_LAST_SEEN_VERSION_CODE, versionCode).apply()
    }

    fun currentInstalledReleaseInfo(): RemoteReleaseInfo {
        val latest = AppReleaseInfo.changelog.firstOrNull { it.versionCode == AppReleaseInfo.currentVersionCode }
            ?: AppReleaseInfo.changelog.firstOrNull()
        return RemoteReleaseInfo(
            versionName = latest?.versionName ?: AppReleaseInfo.currentVersionName,
            versionCode = latest?.versionCode ?: AppReleaseInfo.currentVersionCode,
            releaseDate = latest?.releaseDate ?: "Dec 2026",
            title = "Updated to ${AppReleaseInfo.currentVersionLabel}",
            highlights = latest?.highlights ?: listOf("Performance and stability improvements.")
        )
    }

    fun isSafeUpdateUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length <= 512
    }

    /**
     * Checks read-only `app_meta/latest_release` in Firestore for a newer version than the installed build.
     * Gracefully returns [UpdateCheckResult.UpToDate] when no remote release document exists yet.
     */
    suspend fun checkRemoteRelease(
        db: FirebaseFirestore,
        installedVersionCode: Int = AppReleaseInfo.currentVersionCode
    ): UpdateCheckResult {
        return try {
            val snap = db.collection(META_COLLECTION)
                .document(LATEST_RELEASE_DOC)
                .get()
                .await()

            if (!snap.exists()) {
                return UpdateCheckResult.UpToDate
            }

            val remoteCode = snap.getLong("versionCode")?.toInt() ?: return UpdateCheckResult.UpToDate
            val remoteName = snap.getString("versionName")?.trim().orEmpty()
            if (remoteName.isBlank() || remoteCode <= installedVersionCode) {
                return UpdateCheckResult.UpToDate
            }

            val releaseDate = snap.getString("releaseDate")?.trim().orEmpty().ifBlank { "Latest" }
            val title = snap.getString("title")?.trim().orEmpty()
                .ifBlank { "New Update Available: v$remoteName" }
            val rawHighlights = snap.get("highlights") as? List<*>
            val highlights = rawHighlights
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.take(12)
                .orEmpty()
                .ifEmpty { listOf("Bug fixes and improvements are available in v$remoteName.") }
            val rawUrl = snap.getString("updateUrl")?.trim().orEmpty()
            val safeUrl = if (isSafeUpdateUrl(rawUrl)) rawUrl else ""

            UpdateCheckResult.UpdateAvailable(
                RemoteReleaseInfo(
                    versionName = remoteName.take(32),
                    versionCode = remoteCode,
                    releaseDate = releaseDate.take(32),
                    title = title.take(80),
                    highlights = highlights,
                    updateUrl = safeUrl
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Remote release check skipped/failed", e)
            UpdateCheckResult.CheckFailed(e.localizedMessage ?: "Unable to check for updates right now.")
        }
    }
}
