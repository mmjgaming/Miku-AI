package com.example.data.auth

import android.content.Context
import android.net.Uri
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

class MikuAuthClient {
    private val secureRandom = SecureRandom()

    fun generateState(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun buildAuthorizeUrl(state: String): String {
        return Uri.parse(AuthConfig.MIKU_OPEN_APP_URL)
            .buildUpon()
            .appendQueryParameter("app_state", state)
            .build()
            .toString()
    }

    fun openCustomTab(context: Context, url: String): Boolean =
        CustomTabHelper.openUrl(context, url, httpsOnly = true)

    fun isAllowedCallbackUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        val path = uri.path?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        return scheme == "com.aistudio.mikuai.qrvkzt" &&
            (path == "/oauth2redirect" || path == "oauth2redirect" || host == "oauth2redirect")
    }

    fun handleCallback(
        callbackUri: Uri,
        expectedState: String
    ): AuthResult {
        if (!isAllowedCallbackUri(callbackUri)) {
            return AuthResult.Error("Unexpected sign-in callback link.")
        }

        val returnedState = callbackUri.getQueryParameter("state").orEmpty()
        if (returnedState.isBlank() || !constantTimeEquals(expectedState, returnedState)) {
            return AuthResult.Error("Sign-in verification failed (invalid state).")
        }

        val errorParam = callbackUri.getQueryParameter("error")
        if (!errorParam.isNullOrBlank()) {
            return AuthResult.Error(errorParam)
        }

        val sub = callbackUri.getQueryParameter("sub").orEmpty().trim()
        if (sub.isBlank()) {
            return AuthResult.Error("Miku Account response was missing user ID (sub).")
        }
        val token = callbackUri.getQueryParameter("token").orEmpty().trim()
        if (token.isBlank()) {
            return AuthResult.Error("Miku Account response was missing account token.")
        }
        val name = callbackUri.getQueryParameter("name").orEmpty().trim().ifBlank { "Miku User" }

        return AuthResult.Success(
            account = AuthAccount(
                provider = AuthProvider.MIKU,
                userId = sub,
                name = name,
                email = ""
            ),
            accountToken = token
        )
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }
}
