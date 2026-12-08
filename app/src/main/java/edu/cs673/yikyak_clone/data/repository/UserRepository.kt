package edu.cs673.yikyak_clone.data.repository

import edu.cs673.yikyak_clone.data.model.BlockedUser
import edu.cs673.yikyak_clone.data.model.User

interface UserRepository {
    suspend fun updateUsername(
        userId: String,
        username: String
    ): Result<Unit>

    suspend fun getUser(
        userId: String
    ): User?

    suspend fun completeOnboarding(
        userId: String,
        username: String
    ): Result<Unit>

    suspend fun getBlockedUsers(): List<BlockedUser>

    suspend fun unblockUser(blockedUserId: String)

    suspend fun ensureProfile(userId: String)

    suspend fun updateProfile(
        userId: String,
        username: String,
        avatarBytes: ByteArray? = null
    ): Result<User>
}

class InMemoryUserRepository(
    initialUsers: List<User> = emptyList()
) : UserRepository {

    private val users = initialUsers
        .associateBy { it.id }
        .toMutableMap()

    private val blockedUsers = mutableListOf<BlockedUser>()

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

        val existingUser = users[userId]
            ?: error("User not found")

        users[userId] = existingUser.copy(
            username = username.trim()
        )
    }

    override suspend fun getUser(userId: String): User? {
        return users[userId]
    }

    override suspend fun completeOnboarding(
        userId: String,
        username: String
    ): Result<Unit> = runCatching {

        require(username.isNotBlank())

        val existingUser = users[userId]
            ?: error("User not found")

        users[userId] = existingUser.copy(
            username = username.trim(),
            onboardingCompleted = true
        )
    }

    override suspend fun ensureProfile(userId: String) {

        require(userId.isNotBlank())

        if (!users.containsKey(userId)) {

            users[userId] = User(
                id = userId,
                username = null,
                karma = 0,
                isBanned = false,
                creationTime = "2026-01-01T00:00:00Z",
                onboardingCompleted = false
            )
        }
    }

    override suspend fun getBlockedUsers(): List<BlockedUser> {
        return blockedUsers.toList()
    }

    override suspend fun unblockUser(blockedUserId: String) {
        blockedUsers.removeAll { it.blocked_id == blockedUserId }
    }

    override suspend fun updateProfile(
        userId: String,
        username: String,
        avatarBytes: ByteArray?
    ): Result<User> = runCatching {

        val normalizedUsername = username.trim()

        require(normalizedUsername.length in 1..30) {
            "Username must contain 1-30 characters"
        }

        val existingUser = users[userId]
            ?: error("User not found")

        val updatedUser = existingUser.copy(
            username = normalizedUsername,
            avatarPath = if (avatarBytes != null) {
                "$userId/test-avatar.jpg"
            } else {
                existingUser.avatarPath
            }
        )

        users[userId] = updatedUser

        updatedUser
    }
}