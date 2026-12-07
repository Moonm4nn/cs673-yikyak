package edu.cs673.yikyak_clone.data.repository

import edu.cs673.yikyak_clone.data.model.BlockedUser
import edu.cs673.yikyak_clone.data.model.User
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import io.github.jan.supabase.auth.auth

/** New User Insert
 *
 */
@Serializable
private data class NewProfile(
    @SerialName("id")
    val id: String,

    @SerialName("username")
    val username: String,

)

/** Profile row builder
 *
 */
@Serializable
private data class ProfileRow(
    @SerialName("id")
    val id: String,

    @SerialName("username")
    val username: String?,

    @SerialName("karma")
    val karma: Int,

    @SerialName("is_banned")
    val isBanned: Boolean,

    @SerialName("created_at")
    val creationTime: String,

    @SerialName("onboarding_completed")
    val onboardingCompleted: Boolean = false

)


class SupabaseUserRepository(
    private val supabase: SupabaseClient
) : UserRepository {

    override suspend fun updateUsername(
        userId: String,
        username: String
    ): Result<Unit> = runCatching {
        require(userId.isNotBlank()) {
            "User ID cannot be empty"
        }

        require(username.isNotBlank()) {
            "Username cannot be empty"
        }

        supabase.from("profiles").update({
            set("username", username.trim())
        }) {
            filter {
                eq("id", userId)
            }
        }
    }

    override suspend fun getUser(userId: String): User? {
        require(userId.isNotBlank()) {
            "User ID cannot be empty"
        }

        check(
            supabase.auth.currentUserOrNull()?.id == userId
        ) {
            "User ID does not match authenticated session"
        }

        val profiles = supabase.postgrest
            .rpc("get_my_profile")
            .decodeList<ProfileRow>()

        return profiles.firstOrNull()?.let { profile ->
            User(
                id = profile.id,
                username = profile.username,
                karma = profile.karma,
                isBanned = profile.isBanned,
                creationTime = profile.creationTime,
                onboardingCompleted = profile.onboardingCompleted
            )
        }
    }

    override suspend fun completeOnboarding(
        userId: String,
        username: String
    ): Result<Unit> = runCatching {
        require(userId.isNotBlank()) {
            "User ID cannot be empty"
        }
        require(username.isNotBlank()) {
            "Username cannot be empty"
        }

        supabase.from("profiles").update({
            set("username", username.trim())
            set("onboarding_completed", true)
        }) {
            filter {
                eq("id", userId)
            }
        }
    }

    override suspend fun ensureProfile(userId: String) {

        require(userId.isNotBlank())

        check(
            supabase.auth.currentUserOrNull()?.id == userId
        ) {
            "User ID does not match authenticated session"
        }

        supabase.postgrest.rpc("ensure_my_profile")
    }

    override suspend fun getBlockedUsers(): List<BlockedUser> {
        return supabase.postgrest
            .rpc("get_blocked_users")
            .decodeList<BlockedUser>()
    }

    override suspend fun unblockUser(blockedUserId: String) {
        supabase.postgrest.rpc(
            function = "unblock_user",
            parameters = buildJsonObject {
                put("p_blocked_user_id", blockedUserId)
            }
        )
    }
}