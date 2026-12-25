package com.example.data.auth

enum class AuthProvider(val label: String) {
    MIKU("Miku Account"),
    GOOGLE("Google")
}

/**
 * Signed-in user identity stored locally.
 * [userId] holds the permanent provider subject (`sub`), never email.
 */
data class AuthAccount(
    val provider: AuthProvider,
    val userId: String,
    val name: String,
    val email: String,
    val photoUrl: String? = null,
    val signedInAt: Long = System.currentTimeMillis()
)

sealed interface AuthResult {
    data class Success(
        val account: AuthAccount,
        val accountToken: String? = null
    ) : AuthResult
    data object Cancelled : AuthResult
    data class Error(val message: String) : AuthResult
}
