package edu.cs673.yikyak_clone.data.repository

import edu.cs673.yikyak_clone.data.model.BlockedUser
import edu.cs673.yikyak_clone.data.model.User
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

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
    val onboardingCompleted: Boolean = false,

    @SerialName("avatar_path")
    val avatarPath: String? = null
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
                onboardingCompleted = profile.onboardingCompleted,
                avatarPath = profile.avatarPath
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

    override suspend fun updateProfile(
        userId: String,
        username: String,
        avatarBytes: ByteArray?
    ): Result<User> {

        return try {

            check(
                supabase.auth.currentUserOrNull()?.id == userId
            ) {
                "User ID does not match authenticated session"
            }

            val normalizedUsername = username.trim()

            require(normalizedUsername.length in 1..30) {
                "Username must contain 1-30 characters"
            }

            val existingUser = getUser(userId)
                ?: error("Profile not found")

            val bucket = supabase.storage.from("avatars")

            var newAvatarPath: String? = null

            if (avatarBytes != null) {

                require(
                    avatarBytes.isNotEmpty() &&
                            avatarBytes.size <= 1048576
                ) {
                    "Profile picture must be smaller than 1 MB"
                }

                val path = "$userId/${UUID.randomUUID()}.jpg"

                bucket.upload(path, avatarBytes) {
                    contentType = ContentType.Image.JPEG
                    upsert = false
                }

                newAvatarPath = path
            }

            supabase.postgrest.rpc(
                function = "update_my_profile",
                parameters = buildJsonObject {
                    put("p_username", normalizedUsername)

                    newAvatarPath?.let {
                        put("p_avatar_path", it)
                    }
                }
            )

            val updatedUser = getUser(userId)
                ?: error("Unable to retrieve updated profile")

            // Delete the previous avatar only after the
            // updated profile has been confirmed.

            val previousPath = existingUser.avatarPath

            if (
                newAvatarPath != null &&
                updatedUser.avatarPath == newAvatarPath &&
                previousPath != null &&
                previousPath != newAvatarPath
            ) {
                try {
                    bucket.delete(previousPath)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // Cleanup failure should not invalidate
                    // an otherwise successful profile update.
                }
            }

            Result.success(updatedUser)

        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
}