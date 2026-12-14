package com.example.jarvis.core.network

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

enum class WorkspaceService(
    val displayName: String,
    val readOnlyScope: String
) {
    GMAIL(
        displayName = "Gmail",
        readOnlyScope = "https://www.googleapis.com/auth/gmail.readonly"
    ),
    CALENDAR(
        displayName = "Google Calendar",
        readOnlyScope = "https://www.googleapis.com/auth/calendar.readonly"
    )
}

sealed interface OAuthStartOutcome {
    data class AlreadyAuthorized(val accessToken: String, val accountEmail: String) : OAuthStartOutcome
    data class NeedsConsent(val intentSenderRequest: IntentSenderRequest) : OAuthStartOutcome
    data class Error(val message: String) : OAuthStartOutcome
}

/**
 * Native Google Play Services Identity AuthorizationClient wrapper for
 * read-only Gmail and Google Calendar OAuth2 consent.
 */
object GoogleOAuthManager {
    // Public, non-secret OAuth client ID provisioned for project gen-lang-client-0300085659
    const val PROVISIONED_OAUTH_CLIENT_ID =
        "1053941890074-5rgk8u5usbtvs2gcvsoro0tc49rn87fp.apps.googleusercontent.com"

    fun requestReadOnlyAuthorization(
        context: Context,
        service: WorkspaceService,
        onResult: (OAuthStartOutcome) -> Unit
    ) {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(service.readOnlyScope)))
            .build()

        Identity.getAuthorizationClient(context)
            .authorize(request)
            .addOnSuccessListener { authResult ->
                if (authResult.hasResolution()) {
                    val pendingIntent = authResult.pendingIntent
                    if (pendingIntent != null) {
                        onResult(
                            OAuthStartOutcome.NeedsConsent(
                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                            )
                        )
                    } else {
                        onResult(OAuthStartOutcome.Error("Google OAuth consent intent was unavailable."))
                    }
                } else {
                    val token = authResult.accessToken
                    val email = authResult.toGoogleSignInAccount()?.email ?: "Google Account"
                    if (!token.isNullOrBlank()) {
                        onResult(OAuthStartOutcome.AlreadyAuthorized(token, email))
                    } else {
                        onResult(OAuthStartOutcome.Error("No OAuth access token returned for ${service.displayName}."))
                    }
                }
            }
            .addOnFailureListener { err ->
                onResult(
                    OAuthStartOutcome.Error(
                        err.localizedMessage ?: "Google OAuth unavailable on this device. Sign in to a Google account or use Manual Token."
                    )
                )
            }
    }

    fun parseConsentResult(
        context: Context,
        resultCode: Int,
        data: Intent?
    ): Result<Pair<String, String>> {
        if (resultCode != Activity.RESULT_OK || data == null) {
            return Result.failure(IllegalStateException("Google OAuth consent was cancelled or denied."))
        }
        return runCatching {
            val authResult = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
            val token = authResult.accessToken
                ?: error("OAuth consent completed without an access token.")
            val email = authResult.toGoogleSignInAccount()?.email ?: "Google Account"
            email to token
        }
    }
}
