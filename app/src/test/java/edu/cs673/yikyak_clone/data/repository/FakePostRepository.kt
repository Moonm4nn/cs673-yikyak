package edu.cs673.yikyak_clone.data.repository

import android.net.Uri
import edu.cs673.yikyak_clone.data.model.FeedSortMode
import edu.cs673.yikyak_clone.data.model.SocialPost
import edu.cs673.yikyak_clone.data.repository.PostRepository
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.math.abs


class FakePostRepository(
    private var result: Result<Unit> = Result.success(Unit),
    private var posts: List<SocialPost> = emptyList(),
    var currentUserId: String = "test-user",
    var currentTime: Instant = Clock.System.now(),
    var filterByVicinityAndExpiration: Boolean = false

) : PostRepository {
    var createCallCount: Int = 0
    var lastPostContent: String? = null
    var lastImageUri: Uri? = null
    var lastLatitude: Double? = null
    var lastLongitude: Double? = null
    var getPostsCallCount: Int = 0
    var lastPageNum: Int? = null
    var lastPageSize: Int? = null
    var lastFeedLatitude: Double? = null
    var lastFeedLongitude: Double? = null
    var lastFeedSortMode: FeedSortMode? = null
    var lastChannelId: String? = null
    var lastGetPostsChannelId: String? = null
    val blockedUsersByBlocker = mutableMapOf<String, MutableSet<String>>()
    val reportedTargets = mutableListOf<Triple<String, String, String>>()

    override suspend fun createPost(
        postContent: String,
        latitude: Double,
        longitude: Double,
        imageUri: Uri?,
        channelId: String?,
        postType: String,
        startDateTime: String?,
        endDateTime: String?
    ): Result<Unit> {
        createCallCount += 1
        lastPostContent = postContent
        lastImageUri = imageUri
        lastLatitude = latitude
        lastLongitude = longitude
        lastChannelId = channelId

        if (result.isSuccess) {
            posts = posts + SocialPost(
                id = "post-${posts.size + 1}",
                user_id = currentUserId,
                username = "user-$currentUserId",
                content = postContent,
                latitude = latitude,
                longitude = longitude,
                score = 0,
                userVote = 0,
                comment_count = 0,
                post_type = postType,
                is_removed = false,
                created_at = currentTime,
                event_start_at = startDateTime?.takeIf { it.isNotBlank() }?.let { Instant.parse(it) },
                event_end_at = endDateTime?.takeIf { it.isNotBlank() }?.let { Instant.parse(it) }
            )
        }

        return result
    }

    override suspend fun getPosts(
        pageNum: Int,
        pageSize: Int,
        latitude: Double,
        longitude: Double,
        sortMode: FeedSortMode,
        channelId: String?
    ): List<SocialPost> {
        getPostsCallCount++
        lastPageNum = pageNum
        lastPageSize = pageSize
        lastFeedLatitude = latitude
        lastFeedLongitude = longitude
        lastFeedSortMode = sortMode
        lastGetPostsChannelId = channelId

        val blocked = blockedUsersByBlocker[currentUserId].orEmpty()
        return posts.filter { post ->
            val notBlocked = post.user_id !in blocked
            val inVicinity = !filterByVicinityAndExpiration ||
                    (abs(post.latitude - latitude) <= 0.05 && abs(post.longitude - longitude) <= 0.05)
            val notExpiredEvent = !filterByVicinityAndExpiration ||
                    post.post_type != "event" ||
                    (post.event_end_at != null && post.event_end_at > currentTime)

            !post.is_removed && notBlocked && inVicinity && notExpiredEvent
        }
    }

    var getPostCallCount: Int = 0

    override suspend fun getPost(postId: String): Result<SocialPost> {
        getPostCallCount++
        val post = posts.firstOrNull { it.id == postId }
        return if (post != null) {
            Result.success(post)
        } else {
            Result.failure(NoSuchElementException("Post $postId not found"))
        }
    }

    override suspend fun getUserPosts(userId: String): List<SocialPost> {
        return posts.filter { it.user_id == userId && !it.is_removed }
    }

    override suspend fun blockUser(blockedUserId: String) {
        blockedUsersByBlocker
            .getOrPut(currentUserId) { mutableSetOf() }
            .add(blockedUserId)
    }

    override suspend fun reportContent(targetType: String, targetId: String, reason: String) {
        reportedTargets.add(Triple(targetType, targetId, reason))
    }
}