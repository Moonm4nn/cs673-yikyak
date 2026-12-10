package edu.cs673.yikyak_clone.ui.screens.viewpost

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.cs673.yikyak_clone.data.model.Comment
import edu.cs673.yikyak_clone.data.model.SocialPost
import edu.cs673.yikyak_clone.data.repository.CommentRepository
import edu.cs673.yikyak_clone.data.repository.PostRepository
import edu.cs673.yikyak_clone.data.repository.VoteRepository
import kotlinx.coroutines.launch

data class ViewPostUiState(
    val comments: List<Comment> = emptyList(),
    val commentText: String = "",
    val replyingTo: Comment? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val post: SocialPost? = null,
    val isVoting: Boolean = false,
)

class ViewPostViewModel(
    private val postId: String,
    private val postRepository: PostRepository,
    private val commentRepository: CommentRepository,
    private val voteRepository: VoteRepository,
) : ViewModel() {
    var uiState by mutableStateOf(ViewPostUiState())
        private set

    init {
        loadPost()
        loadComments()
    }

    private fun loadComments() {
        uiState = uiState.copy(isLoading = true, errorMessage = null)
        viewModelScope.launch {
            commentRepository.getComments(postId)
                .onSuccess { comments ->
                    uiState = uiState.copy(comments = comments, isLoading = false)
                }
                .onFailure {
                    uiState = uiState.copy(
                        comments = emptyList(),
                        isLoading = false,
                        errorMessage = "Couldn't load comments"
                    )
                }
        }
    }

    private fun loadPost() {
        viewModelScope.launch {
            postRepository.getPost(postId)
                .onSuccess { post ->
                    uiState = uiState.copy(
                        post = post
                    )
                }
                .onFailure {
                    uiState = uiState.copy(
                        post = null,
                        errorMessage = "Couldn't load post"
                    )
                }
        }
    }


    fun onVote(tapped: Int) {
        val post = uiState.post ?: return

        // Prevent invalid votes and overlapping requests
        if (tapped !in listOf(-1, 1)) return
        if (uiState.isVoting || uiState.isLoading) return

        // Tapping the same arrow removes the vote
        val newVote = if (post.userVote == tapped) 0 else tapped
        val delta = newVote - post.userVote

        // Optimistically update the UI
        uiState = uiState.copy(
            post = post.copy(
                userVote = newVote,
                score = post.score + delta
            ),
            isVoting = true,
            errorMessage = null
        )

        viewModelScope.launch {
            try {
                voteRepository.castVote(
                    targetType = "post",
                    targetId = post.id,
                    value = newVote
                ).onFailure {
                    // Restore previous vote and score
                    uiState = uiState.copy(
                        post = uiState.post?.copy(
                            userVote = post.userVote,
                            score = post.score
                        ),
                        errorMessage = "Couldn't register your vote. Please try again."
                    )
                }
            } finally {
                uiState = uiState.copy(isVoting = false)
            }
        }
    }


    fun onCommentTextChange(text: String) {
        uiState = uiState.copy(commentText = text)
    }

    fun onReplyClick(comment: Comment) {
        uiState = uiState.copy(replyingTo = comment)
    }

    fun onCancelReply() {
        uiState = uiState.copy(replyingTo = null)
    }

    fun onSendClick() {
        if (uiState.post == null) return

        if (uiState.isVoting || uiState.isLoading) return

        val content = uiState.commentText.trim()

        if (content.isEmpty()) return

        uiState = uiState.copy(isLoading = true, errorMessage = null)

        viewModelScope.launch {
            commentRepository.createComment(postId, content, uiState.replyingTo?.id)
                .onSuccess {
                    uiState = uiState.copy(commentText = "", replyingTo = null)
                    loadPost()
                    loadComments()
                }
                .onFailure {
                    uiState = uiState.copy(isLoading = false, errorMessage = "Couldn't post comment")
                }
        }
    }

    /** error message
     *
     */
    fun clearError() {
        uiState = uiState.copy(errorMessage = null)
    }

    fun refreshContent() {
        if (uiState.isLoading || uiState.isVoting) return

        uiState = uiState.copy(
            replyingTo = null,
            errorMessage = null
        )

        loadPost()
        loadComments()
    }
}