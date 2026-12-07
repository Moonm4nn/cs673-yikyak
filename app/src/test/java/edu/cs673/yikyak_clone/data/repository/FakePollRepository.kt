package edu.cs673.yikyak_clone.data.repository

import edu.cs673.yikyak_clone.data.model.PollOption

class FakePollRepository(
    private val result: Result<Unit> = Result.success(Unit),
) : PollRepository {
    var createPollCallCount: Int = 0
    var lastOptions: List<String>? = null

    override suspend fun createPoll(
        question: String,
        options: List<String>,
        latitude: Double,
        longitude: Double,
        channelId: String?,
    ): Result<Unit> {
        createPollCallCount += 1
        lastOptions = options
        return result
    }

    override suspend fun getPoll(postId: String): Result<List<PollOption>> =
        Result.success(emptyList())

    override suspend fun castPollVote(postId: String, optionId: String): Result<Unit> =
        Result.success(Unit)
}