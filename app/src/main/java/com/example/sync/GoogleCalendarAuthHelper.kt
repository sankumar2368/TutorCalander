package com.example.sync

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

const val GOOGLE_CALENDAR_EVENTS_SCOPE = "https://www.googleapis.com/auth/calendar.events"

sealed interface CalendarAuthOutcome {
    data class Authorized(val accessToken: String) : CalendarAuthOutcome
    data class NeedsResolution(val intentSender: IntentSender) : CalendarAuthOutcome
    data class Failed(val message: String) : CalendarAuthOutcome
}

object GoogleCalendarAuthHelper {

    suspend fun requestCalendarAuthorization(activity: Activity): CalendarAuthOutcome {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(GOOGLE_CALENDAR_EVENTS_SCOPE)))
                .build()
            val result = Identity.getAuthorizationClient(activity)
                .authorize(request)
                .await()
            val pendingIntent = result.pendingIntent
            val token = result.accessToken
            when {
                result.hasResolution() && pendingIntent != null -> {
                    CalendarAuthOutcome.NeedsResolution(pendingIntent.intentSender)
                }
                !token.isNullOrBlank() -> {
                    CalendarAuthOutcome.Authorized(token)
                }
                else -> {
                    CalendarAuthOutcome.Failed("Google Calendar authorization did not return an access token.")
                }
            }
        } catch (e: Exception) {
            CalendarAuthOutcome.Failed(
                e.localizedMessage ?: "Unable to request Google Calendar permission."
            )
        }
    }

    /**
     * Attempts to silently retrieve an already-granted access token without showing UI.
     * Returns null if user consent is still required.
     */
    suspend fun tryGetSilentAccessToken(context: Context): String? {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(GOOGLE_CALENDAR_EVENTS_SCOPE)))
                .build()
            val result = Identity.getAuthorizationClient(context)
                .authorize(request)
                .await()
            if (!result.hasResolution()) result.accessToken?.takeIf { it.isNotBlank() } else null
        } catch (_: Exception) {
            null
        }
    }

    fun extractTokenFromResolutionIntent(context: Context, data: Intent?): Result<String> {
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                Result.success(token)
            } else {
                Result.failure(IllegalStateException("Google Calendar access was not granted."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
