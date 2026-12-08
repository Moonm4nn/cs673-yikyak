package edu.cs673.yikyak_clone.ui.screens.createpost

import edu.cs673.yikyak_clone.data.repository.FakePollRepository
import edu.cs673.yikyak_clone.data.repository.FakePostRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreatePostViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `blank content shows validation error and does not call repository`() = runTest {
        val repository = FakePostRepository()
        val viewModel = CreatePostViewModel(repository, pollRepository = FakePollRepository())

        viewModel.onUiAction(CreatePostUiAction.UpdatePostContent("   "))
        viewModel.onUiAction(CreatePostUiAction.UpdateLocation(37.421, -122.084))
        viewModel.onUiAction(CreatePostUiAction.CreatePost())

        assertEquals("Post cannot be empty", viewModel.uiState.errorMessage)
        assertFalse(viewModel.uiState.isLoading)
        assertEquals(0, repository.createCallCount)
    }

    @Test
    fun `valid content calls repository and marks post created`() = runTest {
        val repository = FakePostRepository()
        val viewModel = CreatePostViewModel(repository, pollRepository = FakePollRepository())

        viewModel.onUiAction(CreatePostUiAction.UpdatePostContent("Testing testing"))
        viewModel.onUiAction(CreatePostUiAction.UpdateLocation(37.421, -122.084))
        viewModel.onUiAction(CreatePostUiAction.CreatePost())

        advanceUntilIdle()

        assertEquals("Testing testing", repository.lastPostContent)
        assertFalse(viewModel.uiState.isLoading)
        assertTrue(viewModel.uiState.postCreated)
        assertEquals(1, repository.createCallCount)
    }

    @Test
    fun `too long content shows validation error`() = runTest {
        val repository = FakePostRepository()
        val viewModel = CreatePostViewModel(repository, pollRepository = FakePollRepository())

        val tooLongText = "a".repeat(201)
        viewModel.onUiAction(CreatePostUiAction.UpdatePostContent(tooLongText))
        viewModel.onUiAction(CreatePostUiAction.UpdateLocation(37.421, -122.084))
        viewModel.onUiAction(CreatePostUiAction.CreatePost())

        assertEquals("Post cannot exceed 200 characters", viewModel.uiState.errorMessage)
        assertEquals(0, repository.createCallCount)
    }

    @Test
    fun `repository failure shows error message`() = runTest {
        val repository = FakePostRepository(
            result = Result.failure(Exception("Network error"))
        )
        val viewModel = CreatePostViewModel(repository, pollRepository = FakePollRepository())

        viewModel.onUiAction(CreatePostUiAction.UpdatePostContent("Test post"))
        viewModel.onUiAction(CreatePostUiAction.UpdateLocation(37.421, -122.084))
        viewModel.onUiAction(CreatePostUiAction.CreatePost())

        advanceUntilIdle()

        assertEquals("Network error", viewModel.uiState.errorMessage)
        assertFalse(viewModel.uiState.isLoading)
        assertFalse(viewModel.uiState.postCreated)
        assertEquals(1, repository.createCallCount)
    }

    private val fixedNow =
        Instant.parse("2026-12-10T12:00:00Z")

    @Test
    fun `event with missing dates is rejected`() {
        assertEquals(
            "Please select an event start date and time",
            validateEventDates(null, null, fixedNow)
        )

        assertEquals(
            "Please select an event end date and time",
            validateEventDates(
                "2026-12-10T14:00:00Z",
                null,
                fixedNow
            )
        )
    }

    @Test
    fun `event with invalid timestamp is rejected`() {
        assertEquals(
            "Invalid event start date or time",
            validateEventDates(
                "invalid-date",
                "2026-12-10T16:00:00Z",
                fixedNow
            )
        )
    }

    @Test
    fun `event ending before start is rejected`() {
        assertEquals(
            "Event end time must be after the start time",
            validateEventDates(
                "2026-12-10T16:00:00Z",
                "2026-12-10T14:00:00Z",
                fixedNow
            )
        )
    }

    @Test
    fun `event with identical dates is rejected`() {
        assertEquals(
            "Event end time must be after the start time",
            validateEventDates(
                "2026-12-10T14:00:00Z",
                "2026-12-10T14:00:00Z",
                fixedNow
            )
        )
    }

    @Test
    fun `expired event is rejected`() {
        assertEquals(
            "Event end time must be in the future",
            validateEventDates(
                "2026-12-10T08:00:00Z",
                "2026-12-10T10:00:00Z",
                fixedNow
            )
        )
    }

    @Test
    fun `ongoing event is accepted`() {
        assertNull(
            validateEventDates(
                "2026-12-10T10:00:00Z",
                "2026-12-10T14:00:00Z",
                fixedNow
            )
        )
    }

    @Test
    fun `future event is accepted`() {
        assertNull(
            validateEventDates(
                "2026-12-10T14:00:00Z",
                "2026-12-10T16:00:00Z",
                fixedNow
            )
        )
    }

    @Test
    fun `invalid event does not call repository`() = runTest {
        val repository = FakePostRepository()

        val viewModel = CreatePostViewModel(
            repository,
            pollRepository = FakePollRepository(),
            now = { fixedNow }
        )

        viewModel.onUiAction(
            CreatePostUiAction.UpdatePostType("event")
        )

        viewModel.onUiAction(
            CreatePostUiAction.UpdateLocation(40.7357, -74.1724)
        )

        viewModel.onUiAction(
            CreatePostUiAction.UpdatePostContent("Study session")
        )

        viewModel.onUiAction(
            CreatePostUiAction.UpdatePostEventStartDateTime(
                "2026-12-10T16:00:00Z"
            )
        )

        viewModel.onUiAction(
            CreatePostUiAction.UpdatePostEventEndDateTime(
                "2026-12-10T14:00:00Z"
            )
        )

        viewModel.onUiAction(
            CreatePostUiAction.CreatePost()
        )

        advanceUntilIdle()

        assertEquals(
            "Event end time must be after the start time",
            viewModel.uiState.errorMessage
        )

        assertEquals(0, repository.createCallCount)
        assertFalse(viewModel.uiState.postCreated)
        assertFalse(viewModel.uiState.isLoading)
    }
}