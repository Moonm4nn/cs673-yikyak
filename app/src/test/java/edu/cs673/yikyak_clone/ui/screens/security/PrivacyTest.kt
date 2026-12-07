package edu.cs673.yikyak_clone.ui.screens.security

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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrivacyTest {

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
    fun blockingUserB_fromAccountA_blocks_feed() = runTest {
        val repo = FakePostRepository(currentUserId = "Hacker_Account")

        val createVm = CreatePostViewModel(repo, pollRepository = FakePollRepository())
        createVm.onUiAction(CreatePostUiAction.UpdateLocation(40.7357, -74.1724))
        createVm.onUiAction(CreatePostUiAction.UpdatePostContent("Hello from Hacker_Account"))
        createVm.onUiAction(CreatePostUiAction.CreatePost())
        advanceUntilIdle()

        repo.currentUserId = "Hackie_Account"
        val feedVm = FeedViewModel(repo, dummyVoteRepo, FakePollRepository())
        feedVm.onUiAction(FeedUiAction.UpdateLocation(40.7357, -74.1724))
        advanceUntilIdle()

        assertEquals(1, feedVm.uiState.posts.size)
        val postFromB = feedVm.uiState.posts.first()
        assertEquals("Hacker_Account", postFromB.user_id)

        feedVm.onUiAction(FeedUiAction.RequestBlockUser(postFromB))
        feedVm.onUiAction(FeedUiAction.ConfirmBlockUser)
        advanceUntilIdle()

        assertTrue(feedVm.uiState.posts.isEmpty())
    }
}
