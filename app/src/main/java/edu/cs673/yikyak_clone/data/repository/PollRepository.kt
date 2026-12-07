package edu.cs673.yikyak_clone.data.repository

import edu.cs673.yikyak_clone.data.model.PollOption
import edu.cs673.yikyak_clone.data.remote.SupabaseClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

interface PollRepository {
    suspend fun createPoll(
        question: String,
        options: List<String>,
        latitude: Double,
        longitude: Double,
        channelId: String?,
    ): Result<Unit>
    suspend fun getPoll(postId: String): Result<List<PollOption>>
    suspend fun castPollVote(postId: String, optionId: String): Result<Unit>
}

class SupabasePollRepository(
    private val supabase: SupabaseClient = SupabaseClientProvider.client
) : PollRepository {

    override suspend fun createPoll(
        question: String,
        options: List<String>,
        latitude: Double,
        longitude: Double,
        channelId: String?,
    ): Result<Unit> = runCatching {
        supabase.postgrest.rpc(
            function = "create_poll",
            parameters = buildJsonObject {
                put("p_question", question)
                putJsonArray("p_options") {
                    options.forEach { add(it) }
                }
                put("p_lat", latitude)
                put("p_lng", longitude)
                put("p_channel_id", channelId)
            },
        )
        Unit
    }

    override suspend fun getPoll(postId: String): Result<List<PollOption>> = runCatching {
        supabase.postgrest
            .rpc(
                function = "get_poll",
                parameters = buildJsonObject { put("p_post_id", postId) },
            )
            .decodeList<PollOption>()
    }

    override suspend fun castPollVote(postId: String, optionId: String): Result<Unit> = runCatching {
        supabase.postgrest.rpc(
            function = "cast_poll_vote",
            parameters = buildJsonObject {
                put("p_post_id", postId)
                put("p_option_id", optionId)
            },
        )
        Unit
    }
}
