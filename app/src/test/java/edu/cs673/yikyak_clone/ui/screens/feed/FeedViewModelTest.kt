package edu.cs673.yikyak_clone.ui.screens.feed
import edu.cs673.yikyak_clone.data.model.PollOption
import edu.cs673.yikyak_clone.data.model.FeedSortMode
import edu.cs673.yikyak_clone.data.model.SocialPost
import edu.cs673.yikyak_clone.data.repository.FakePollRepository
import edu.cs673.yikyak_clone.data.repository.FakePostRepository
import edu.cs673.yikyak_clone.data.repository.FakeVoteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.After
import org.junit.Before
import kotlin.String

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun testPost(
        id: String = "post-1",
        content: String = "Test post",
        score: Int = 5,
        userVote: Int = 0,
        latitude: Double = 0.0,
        longitude: Double = 0.0,
        postType: String = "post",
    ) = SocialPost(
        id = id,
        user_id = "user-1",
        content = content,
        latitude = latitude,
        longitude = longitude,
        userVote = userVote,
        post_type = postType,
        score = score,
        comment_count = 0,
        is_removed = false,
        created_at = Instant.parse("2026-06-01T12:00:00Z"),
        username = "Username",
        event_start_at = null,
        event_end_at = null
    )

    private fun createLoadedViewModel(
        post: SocialPost,
        voteRepository: FakeVoteRepository
    ): FeedViewModel {
        val postRepository = FakePostRepository(posts = listOf(post))
        val viewModel = FeedViewModel(postRepository, voteRepository, FakePollRepository())
        viewModel.onUiAction(FeedUiAction.UpdateLocation(37.421, -122.084))
        assertEquals(1, viewModel.uiState.posts.size)
        return viewModel
    }

    // --- Voting ---
    @Test
    fun `upvote updates score and vote and calls repository`() {
        val voteRepository = FakeVoteRepository()
        val viewModel = createLoadedViewModel(
            testPost(id = "post-1", score = 5, userVote = 0),
            voteRepository
        )

        viewModel.onVote("post-1", 1)

        val result = viewModel.uiState.posts.first { it.id == "post-1" }
        assertEquals(1, result.userVote)
        assertEquals(6, result.score)
        assertEquals(1, voteRepository.callCount)
        assertNull(viewModel.uiState.errorMessage)
    }

    @Test
    fun `same arrow twice removes vote`() {
        val voteRepository = FakeVoteRepository()
        val viewModel = createLoadedViewModel(
            testPost(id = "post-1", score = 5, userVote = 0),
            voteRepository
        )

        viewModel.onVote("post-1", 1)
        viewModel.onVote("post-1", 1)

        val result = viewModel.uiState.posts.first { it.id == "post-1" }
        assertEquals(0, result.userVote)
        assertEquals(5, result.score)
        assertEquals(2, voteRepository.callCount)
    }

    @Test
    fun `vote repository failure rolls back and shows error`() {
        val voteRepository = FakeVoteRepository(
            result = Result.failure(Exception("Network error"))
        )
        val viewModel = createLoadedViewModel(
            testPost(id = "post-1", score = 5, userVote = 0),
            voteRepository
        )
        viewModel.onVote("post-1", 1)

        val result = viewModel.uiState.posts.first { it.id == "post-1" }

        assertEquals(0, result.userVote)
        assertEquals(5, result.score)
        assertNotNull(viewModel.uiState.errorMessage)
        assertEquals(1, voteRepository.callCount)
    }

    @Test
    fun `post removed from feed when downvote threshold reached`() {
        val voteRepository = FakeVoteRepository()
        val viewModel = createLoadedViewModel(
            testPost(id = "post-1", score = -2, userVote = 0),
            voteRepository
        )

        viewModel.onVote("post-1", -1)
        assertTrue(viewModel.uiState.posts.none { it.id == "post-1" })
        assertEquals(1, voteRepository.callCount)
    }

    // --- Poll voting ---
    @Test
    fun `poll vote calls repository and reloads poll`() {
        val options = listOf(
            PollOption(optionId = "opt-1", label = "Sushi", position = 1, voteCount = 0, isMyChoice = false),
            PollOption(optionId = "opt-2", label = "Pizza", position = 2, voteCount = 1, isMyChoice = true),
        )
        val pollRepository = FakePollRepository(pollOptions = options)
        val viewModel = FeedViewModel(
            FakePostRepository(posts = listOf(testPost(id = "poll-1", postType = "poll"))),
            FakeVoteRepository(),
            pollRepository,
        )
        viewModel.onUiAction(FeedUiAction.UpdateLocation(37.421, -122.084))
        assertEquals(1, pollRepository.getPollCallCount) // loaded with the feed

        viewModel.onPollVote("poll-1", "opt-2")

        assertEquals("poll-1" to "opt-2", pollRepository.lastVote)
        assertEquals(2, pollRepository.getPollCallCount) // reloaded after the vote
        assertEquals(options, viewModel.uiState.pollOptions["poll-1"])
    }

    @Test
    fun `failed poll vote shows error and does not reload`() {
        val pollRepository = FakePollRepository(voteResult = Result.failure(Exception("network")))
        val viewModel = FeedViewModel(
            FakePostRepository(posts = listOf(testPost(id = "poll-1", postType = "poll"))),
            FakeVoteRepository(),
            pollRepository,
        )
        viewModel.onUiAction(FeedUiAction.UpdateLocation(37.421, -122.084))

        viewModel.onPollVote("poll-1", "opt-1")

        assertEquals(1, pollRepository.getPollCallCount) // no reload
        assertNotNull(viewModel.uiState.errorMessage)
    }

    // --- Location-based feed tests ---
    @Test
    fun `location loads feed with correct coordinates`() {
        // Define test values
        val latTest = 37.421
        val lngTest = -122.084
        val deltaTest = 0.000001

        // Create a fake repository with a single post
        val voteRepository = FakeVoteRepository()
        val postRepository = FakePostRepository(
            posts = listOf(testPost())
        )

        // Create a view model with the fake repository
        val viewModel = FeedViewModel(
            postRepository,
            voteRepository,
            FakePollRepository()
        )

        // Update the location in the view model
        viewModel.onUiAction(
            FeedUiAction.UpdateLocation(latTest, lngTest)
        )

        // Verify that the repository was called only once
        assertEquals(1, postRepository.getPostsCallCount)

        // Verify correct latitude was passed
        assertEquals(
            latTest,
            postRepository.lastFeedLatitude!!,
            deltaTest
        )

        // Verify correct longitude was passed
        assertEquals(
            lngTest,
            postRepository.lastFeedLongitude!!,
            deltaTest
        )

        // Verify location was saved
        assertEquals(latTest, viewModel.uiState.latitude!!, deltaTest)
        assertEquals(lngTest, viewModel.uiState.longitude!!, deltaTest)

        // Verify post was loaded
        assertEquals(1, viewModel.uiState.posts.size)
    }

    @Test
    fun `location update with same coordinates does not reload feed`() {
        // Define test values
        val latTest = 37.421
        val lngTest = -122.084
        val deltaTest = 0.000001

        // Create a fake repository with a single post
        val voteRepository = FakeVoteRepository()
        val postRepository = FakePostRepository(
            posts = listOf(testPost())
        )

        // Create a view model with the fake repository
        val viewModel = FeedViewModel(
            postRepository,
            voteRepository,
            FakePollRepository()
        )

        // Update the location in the view model
        viewModel.onUiAction(
            FeedUiAction.UpdateLocation(latTest, lngTest)
        )

        // Update the location in the view model with the same location
        viewModel.onUiAction(
            FeedUiAction.UpdateLocation(latTest, lngTest)
        )

        // Verify that the repository was called only once
        assertEquals(1, postRepository.getPostsCallCount)

        // Verify location was saved
        assertEquals(latTest, viewModel.uiState.latitude!!, deltaTest)
        assertEquals(lngTest, viewModel.uiState.longitude!!, deltaTest)
    }

    // --- Feed sorting tests ---

    @Test
    fun `switching to hot feed loads hot feed`() {
        // Initialize fake post parameters
        val postIDs = listOf("post-1", "post-2")
        val postScores = listOf(20, 10)
        val latTest = 37.421
        val lngTest = -122.084

        // Create a fake repository with two posts
        val voteRepository = FakeVoteRepository()
        val postRepository = FakePostRepository(
            posts = listOf(
                testPost(id = postIDs[0], score = postScores[0]),
                testPost(id = postIDs[1], score = postScores[1])
            )
        )

        // Create a view model with the fake repository
        val viewModel = FeedViewModel(postRepository, voteRepository, FakePollRepository())

        // Update the location in the view model
        viewModel.onUiAction(
            FeedUiAction.UpdateLocation(latTest, lngTest)
        )

        // Sort by Hot
        viewModel.onUiAction(
            FeedUiAction.SetSortMode(FeedSortMode.HOT)
        )

        // Verify two getPosts calls were made
        assertEquals(2, postRepository.getPostsCallCount)

        // Verify hot sorting
        assertEquals(FeedSortMode.HOT, postRepository.lastFeedSortMode)
        assertEquals(FeedSortMode.HOT, viewModel.uiState.sortMode)

        // Verify two posts were loaded
        assertEquals(2, viewModel.uiState.posts.size)
    }

    @Test
    fun `switching to new feed loads new feed`() {
        // Initialize fake post parameters
        val postIDs = listOf("post-1", "post-2")
        val postScores = listOf(20, 10)
        val latTest = 37.421
        val lngTest = -122.084

        // Create a fake repository with two posts
        val voteRepository = FakeVoteRepository()
        val postRepository = FakePostRepository(
            posts = listOf(
                testPost(id = postIDs[0], score = postScores[0]),
                testPost(id = postIDs[1], score = postScores[1])
            )
        )

        // Create a view model with the fake repository
        val viewModel = FeedViewModel(postRepository, voteRepository, FakePollRepository())

        // Update the location in the view model
        viewModel.onUiAction(
            FeedUiAction.UpdateLocation(latTest, lngTest)
        )

        // Sort by Hot
        viewModel.onUiAction(
            FeedUiAction.SetSortMode(FeedSortMode.HOT)
        )

        // Sort by New
        viewModel.onUiAction(
            FeedUiAction.SetSortMode(FeedSortMode.NEW)
        )

        // Verify three getPosts calls were made
        assertEquals(3, postRepository.getPostsCallCount)

        // Verify new sorting
        assertEquals(FeedSortMode.NEW, postRepository.lastFeedSortMode)
        assertEquals(FeedSortMode.NEW, viewModel.uiState.sortMode)

        // Verify two posts were loaded
        assertEquals(2, viewModel.uiState.posts.size)
    }
}
