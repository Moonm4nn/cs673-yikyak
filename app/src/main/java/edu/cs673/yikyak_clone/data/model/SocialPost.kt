package edu.cs673.yikyak_clone.data.model

import kotlinx.datetime.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SocialPost(
    // Filled with default values so that empty posts can be ready from the server
    val id: String,
    val user_id: String,
    val username: String,
    val content: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    @SerialName("my_vote") val userVote: Int = 0,
    val score: Int = 0,
    val comment_count: Int = 0,
    val post_type: String,
    val event_start_at: Instant? = null,
    val event_end_at: Instant? = null,
    val is_removed: Boolean = false,
    val created_at: Instant,
    @SerialName("image_path")
    val imagePath: String? = null,
    @SerialName("is_trending")
    val isTrending: Boolean = false,
    @SerialName("avatar_path")
    val avatarPath: String? = null
)