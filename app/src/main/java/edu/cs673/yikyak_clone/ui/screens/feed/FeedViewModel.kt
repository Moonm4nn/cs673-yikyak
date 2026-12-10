package edu.cs673.yikyak_clone.ui.screens.feed

import androidx.lifecycle.ViewModel
import edu.cs673.yikyak_clone.data.model.PollOption
import edu.cs673.yikyak_clone.data.model.SocialPost
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import edu.cs673.yikyak_clone.data.repository.PollRepository
import edu.cs673.yikyak_clone.data.model.FeedSortMode
import edu.cs673.yikyak_clone.data.repository.PostRepository
import edu.cs673.yikyak_clone.data.repository.VoteRepository
import kotlinx.coroutines.launch

// Values for the UI state of the feed screen.

private const val REMOVAL_SCORE_THRESHOLD = -3
data class FeedUiState(
    val posts: List<SocialPost> = emptyList(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    val sortMode: FeedSortMode = FeedSortMode.NEW,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val endReached: Boolean = false,
    val postToBlockUser: SocialPost? = null,
    val pollOptions: Map<String, List<PollOption>> = emptyMap(),
)

// Create interface for feed screen actions
sealed interface FeedUiAction {
    data class UpdateLocation(val lat: Double, val lng: Double) : FeedUiAction
    data class SetSortMode(val mode: FeedSortMode) : FeedUiAction
    object LoadNextPage : FeedUiAction
    object RefreshFeed : FeedUiAction
    data class RequestBlockUser(val post: SocialPost) : FeedUiAction
    object ConfirmBlockUser : FeedUiAction
    object DismissBlockDialog : FeedUiAction
}

class FeedViewModel(
    private val repository: PostRepository,
    private val voteRepository: VoteRepository,
    private val pollRepository: PollRepository,
    private val channelId: String? = null
) : ViewModel() {
    var uiState by mutableStateOf(FeedUiState())
        private set

    // Values for pagination
    private val pageSize = 15
    private var currPage = 0
    private var isFetchLocked = false

    // Post ids with a vote request currently in flight (ignore rapid repeat taps)
    private val votesInFlight = mutableSetOf<String>()

    fun onVote(postId: String, tapped: Int) {
        val post = uiState.posts.firstOrNull { it.id == postId } ?: return
        if (!votesInFlight.add(postId)) return

        // Tapping the same arrow again removes the vote
        val newVote = if (post.userVote == tapped) 0 else tapped
        val delta = newVote - post.userVote

        updatePost(postId) { it.copy(userVote = newVote, score = it.score + delta) }

        viewModelScope.launch {
            try {
                voteRepository.castVote("post", postId, newVote)
                    .onSuccess {
                        uiState = uiState.copy(
                            posts = uiState.posts.filterNot { it.id == postId && it.score <= REMOVAL_SCORE_THRESHOLD }
                        )
                    }
                    .onFailure {
                        // Roll back to what it was before this tap
                        updatePost(postId) { it.copy(userVote = post.userVote, score = post.score) }
                        uiState = uiState.copy(
                            errorMessage = "Couldn't register your vote. Please try again."
                        )
                      }
            } finally {
                votesInFlight.remove(postId)
            }
        }
    }

    // Vote on a poll option, then reload that poll so the counts and ✓ update
    fun onPollVote(postId: String, optionId: String) {
        viewModelScope.launch {
            pollRepository.castPollVote(postId, optionId)
                .onSuccess { loadPoll(postId) }
                .onFailure {
                    uiState = uiState.copy(
                        errorMessage = "Couldn't register your vote. Please try again."
                    )
                }
        }
    }

    private fun updatePost(postId: String, transform: (SocialPost) -> SocialPost) {
        uiState = uiState.copy(
            posts = uiState.posts.map { if (it.id == postId) transform(it) else it }
        )
    }

    // Load one poll's options and vote counts into pollOptions
    private fun loadPoll(postId: String) {
        viewModelScope.launch {
            pollRepository.getPoll(postId)
                .onSuccess { options ->
                    uiState = uiState.copy(
                        pollOptions = uiState.pollOptions + (postId to options)
                    )
                }
        }
    }

    // Handle UI actions
    fun onUiAction(action: FeedUiAction) {
        when (action) {
            is FeedUiAction.UpdateLocation -> {
                //  Copy latitude and longitude if updated and not null
                if (uiState.latitude == null || uiState.longitude == null) {
                    uiState = uiState.copy(
                        latitude = action.lat,
                        longitude = action.lng,
                        errorMessage = null
                    )

                    currPage = 0
                    loadPosts(isRefresh = false, isNextPage = false)
                }
            }
            is FeedUiAction.SetSortMode -> {
                //  Copy sort order if updated
                if (uiState.sortMode != action.mode) {
                    uiState = uiState.copy(
                        sortMode = action.mode,
                        posts = emptyList(),
                        endReached = false,
                        errorMessage = null
                    )

                    currPage = 0
                    loadPosts(isRefresh = false, isNextPage = false)
                }
            }
            is FeedUiAction.RefreshFeed -> loadPosts(isRefresh = true, isNextPage = false)
            is FeedUiAction.LoadNextPage -> loadPosts(isRefresh = false, isNextPage = true)
            is FeedUiAction.RequestBlockUser -> {
                uiState = uiState.copy(postToBlockUser = action.post)
            }
            is FeedUiAction.DismissBlockDialog -> {
                uiState = uiState.copy(postToBlockUser = null)
            }
            is FeedUiAction.ConfirmBlockUser -> {

                val targetPost =
                    uiState.postToBlockUser ?: return

                uiState = uiState.copy(
                    postToBlockUser = null
                )

                viewModelScope.launch {

                    try {

                        repository.blockUser(
                            targetPost.user_id
                        )

                        uiState = uiState.copy(
                            posts = uiState.posts.filterNot {
                                it.user_id == targetPost.user_id
                            }
                        )

                        loadPosts(
                            isRefresh = true,
                            isNextPage = false
                        )

                    } catch (e: Exception) {

                        uiState = uiState.copy(
                            errorMessage =
                                e.localizedMessage
                                    ?: "Failed to block user"
                        )
                    }
                }
            }
        }
    }

    // Load posts from the repository
    private fun loadPosts(isRefresh: Boolean, isNextPage: Boolean) {
        // Ignore if no location available
        val latitude = uiState.latitude ?: return
        val longitude = uiState.longitude ?: return
        val sortMode = uiState.sortMode

        // Ignore if already loading
        if (isFetchLocked || (isNextPage && uiState.endReached)) return

        // Lock to prevent multiple loads at once
        isFetchLocked = true

        // Set loading state
        if (!isNextPage) {
            uiState = uiState.copy(
                isLoading = !isRefresh,
                isRefreshing = isRefresh,
                errorMessage = null
            )
        }

        // Reset pagination values
        val targetPage = if (isNextPage) currPage + 1 else 0

        viewModelScope.launch {

            // Attempt to load posts from the repository
            try {
                // Use the repository to load posts
                val newPosts = repository.getPosts(
                    pageNum = targetPage,
                    pageSize = pageSize,
                    latitude = latitude,
                    longitude = longitude,
                    sortMode = sortMode,
                    channelId = channelId
                )

                currPage = targetPage
                uiState = uiState.copy(
                    posts = if (isNextPage) uiState.posts + newPosts else newPosts,
                    endReached = newPosts.size < pageSize,
                    isLoading = false,
                    isRefreshing = false
                )

                newPosts
                    .filter { it.post_type == "poll" }
                    .forEach { loadPoll(it.id) }

            // Handle errors
            } catch (e: Exception) {
                uiState = uiState.copy(
                    errorMessage = e.localizedMessage ?: "Failed to load posts",
                    isLoading = false,
                    isRefreshing = false
                )

            // Handle cancellation
            } finally {
                isFetchLocked = false
            }
        }
    }
}
