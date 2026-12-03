
package edu.cs673.yikyak_clone.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class SupabaseAuthRepository(
    private val supabase: SupabaseClient
) {

    private val sessionMutex = Mutex()

    private val invalidSessionErrors = setOf(
        "user_not_found",
        "session_not_found",
        "refresh_token_not_found",
        "refresh_token_already_used",
        "session_expired"
    )

    fun currentUserId(): String? {
        return supabase.auth.currentUserOrNull()?.id
    }

    fun hasSession(): Boolean {
        return currentUserId() != null
    }

    private fun isInvalidSession(
        error: RestException
    ): Boolean {
        return error is AuthRestException &&
                error.error in invalidSessionErrors
    }

    private suspend fun createAnonymousSession(): String {

        supabase.auth.signInAnonymously()

        return currentUserId()
            ?: error("Anonymous sign-in returned no user")
    }

    suspend fun signInAnonymously(): String {
        return ensureAnonymousSession()
    }

    suspend fun ensureAnonymousSession(): String =
        sessionMutex.withLock {

            val status = supabase.auth.sessionStatus.first {
                it !is SessionStatus.Initializing
            }

            // A failed refresh is not proof that an account
            // has been deleted.
            if (status is SessionStatus.RefreshFailure) {
                error("Unable to restore session. Please retry.")
            }

            if (supabase.auth.currentSessionOrNull() == null) {
                return@withLock createAnonymousSession()
            }

            try {

                val user = supabase.auth
                    .retrieveUserForCurrentSession(
                        updateSession = true
                    )

                return@withLock user.id

            } catch (error: RestException) {

                if (isInvalidSession(error)) {

                    supabase.auth.clearSession()

                    return@withLock createAnonymousSession()
                }

                // An expired access token may still be
                // recoverable using the refresh token.
                if (error.statusCode != 401) {
                    throw error
                }

                try {

                    supabase.auth.refreshCurrentSession()

                    val user = supabase.auth
                        .retrieveUserForCurrentSession(
                            updateSession = true
                        )

                    return@withLock user.id

                } catch (refreshError: RestException) {

                    if (!isInvalidSession(refreshError)) {
                        throw refreshError
                    }

                    supabase.auth.clearSession()

                    return@withLock createAnonymousSession()
                }
            }
        }

    /** Delete user account info from remote db
     *
     */
    suspend fun deleteAccount() =
        sessionMutex.withLock {

            check(currentUserId() != null) {
                "No authenticated account to delete"
            }

            // Permanently delete the remote account.
            supabase.postgrest.rpc("delete_my_account")

            // The account has been deleted.
            // Remove its local authentication session.
            withContext(NonCancellable) {
                supabase.auth.clearSession()
            }
        }

    /** Remove local session data
    *
    */
    suspend fun clearLocalSession() =
        sessionMutex.withLock {
            supabase.auth.clearSession()
        }
}
