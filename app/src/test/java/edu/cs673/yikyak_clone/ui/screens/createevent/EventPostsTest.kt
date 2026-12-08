package edu.cs673.yikyak_clone.ui.screens.createevent

import edu.cs673.yikyak_clone.data.repository.FakePollRepository
import edu.cs673.yikyak_clone.data.repository.FakePostRepository
import edu.cs673.yikyak_clone.data.repository.VoteRepository
import edu.cs673.yikyak_clone.ui.screens.createpost.CreatePostUiAction
import edu.cs673.yikyak_clone.ui.screens.createpost.CreatePostViewModel
import edu.cs673.yikyak_clone.ui.screens.feed.FeedUiAction
import edu.cs673.yikyak_clone.ui.screens.feed.FeedViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventPostsTest {

    private val testDispatcher = StandardTestDispatcher()

    private val dummyVoteRepo = object : VoteRepository {
        override suspend fun castVote(
            targetType: String,
            targetId: String,
            value: Int
        ): Result<Unit> {
            return Result.success(Unit)
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun eventPost_visible_thenHide() = runTest {
        val startTime = Instant.parse("2026-12-25T18:00:00Z")
        val endTime = Instant.parse("2026-12-25T20:00:00Z")
        val beforeEnd = Instant.parse("2026-12-25T19:00:00Z")
        val afterEnd = Instant.parse("2026-12-25T20:05:00Z")

        val eventLat = 40.7357
        val eventLng = -74.1724
        val farLat = 34.0522
        val farLng = -118.2437

        val repo = FakePostRepository(
            currentUserId = "Test_Creator",
            currentTime = beforeEnd,
            filterByVicinityAndExpiration = true
        )

        val createVm = CreatePostViewModel(
            repo,
            pollRepository = FakePollRepository(),
            now = { beforeEnd }
        )

        createVm.onUiAction(CreatePostUiAction.UpdatePostType("event"))
        createVm.onUiAction(CreatePostUiAction.UpdateLocation(eventLat, eventLng))
        createVm.onUiAction(CreatePostUiAction.UpdatePostContent("Festive Final Celebration"))
        createVm.onUiAction(CreatePostUiAction.UpdatePostEventStartDateTime(startTime.toString()))
        createVm.onUiAction(CreatePostUiAction.UpdatePostEventEndDateTime(endTime.toString()))
        createVm.onUiAction(CreatePostUiAction.CreatePost())
        advanceUntilIdle()

        repo.currentUserId = "Test_Saint_Nick"
        val feedVmA = FeedViewModel(repo, dummyVoteRepo, FakePollRepository())
        feedVmA.onUiAction(FeedUiAction.UpdateLocation(eventLat, eventLng))
        advanceUntilIdle()
        assertEquals(1, feedVmA.uiState.posts.size)
        assertEquals("Festive Final Celebration", feedVmA.uiState.posts.first().content)

        repo.currentUserId = "Jack_Frost"
        val feedVmB = FeedViewModel(repo, dummyVoteRepo, FakePollRepository())
        feedVmB.onUiAction(FeedUiAction.UpdateLocation(farLat, farLng))
        advanceUntilIdle()
        assertTrue(feedVmB.uiState.posts.isEmpty())

        repo.currentTime = afterEnd
        repo.currentUserId = "Test_Saint_Nick"
        val feedVmAAfter = FeedViewModel(repo, dummyVoteRepo, FakePollRepository())
        feedVmAAfter.onUiAction(FeedUiAction.UpdateLocation(eventLat, eventLng))
        advanceUntilIdle()
        assertTrue(feedVmAAfter.uiState.posts.isEmpty())
    }
}
