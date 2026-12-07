package edu.cs673.yikyak_clone.data.model

import kotlinx.serialization.Serializable

@Serializable
data class BlockedUser(
    val blocked_id: String,
    val username: String = "anonymous"
)