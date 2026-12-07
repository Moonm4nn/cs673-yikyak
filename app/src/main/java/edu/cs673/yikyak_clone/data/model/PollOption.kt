package edu.cs673.yikyak_clone.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PollOption(
    @SerialName("option_id") val optionId: String,
    val label: String,
    val position: Int,
    @SerialName("vote_count") val voteCount: Int,
    @SerialName("is_my_choice") val isMyChoice: Boolean,
)