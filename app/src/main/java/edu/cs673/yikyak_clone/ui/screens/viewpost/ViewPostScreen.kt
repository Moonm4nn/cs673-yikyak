package edu.cs673.yikyak_clone.ui.screens.viewpost

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import edu.cs673.yikyak_clone.data.remote.SupabaseClientProvider
import edu.cs673.yikyak_clone.data.repository.SupabaseCommentRepository
import edu.cs673.yikyak_clone.data.repository.SupabasePostRepository
import edu.cs673.yikyak_clone.data.repository.SupabaseVoteRepository
import edu.cs673.yikyak_clone.ui.components.ReportDialog
import edu.cs673.yikyak_clone.ui.components.SocialPostCard
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewPostScreen(
    postId: String,
    onBackClick: () -> Unit
) {

    // Repository and ViewModel initialization.
    val postRepository = remember {
        SupabasePostRepository()
    }

    val viewModel = remember(postId) {
        ViewPostViewModel(
            postId,
            postRepository,
            SupabaseCommentRepository(),
            SupabaseVoteRepository(),
        )
    }

    val uiState = viewModel.uiState
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val currentUserId =
        SupabaseClientProvider.client.auth
            .currentUserOrNull()?.id

    var reportTarget by remember(postId) {
        mutableStateOf<Pair<String, String>?>(null)
    }

    // Display ViewModel errors.
    LaunchedEffect(uiState.errorMessage) {

        uiState.errorMessage?.let { message ->

            Toast.makeText(
                context,
                message,
                Toast.LENGTH_SHORT
            ).show()

            viewModel.clearError()
        }
    }

    Scaffold(

        topBar = {

            TopAppBar(

                title = {
                    Text("Comments")
                },

                navigationIcon = {

                    Button(onClick = onBackClick) {
                        Text("<")
                    }
                }
            )
        }

    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {

            LazyColumn(
                modifier = Modifier.weight(1f)
            ) {

                val post = uiState.post

                // CASE 1: The post is available.
                if (post != null) {

                    val canReportPost =
                        currentUserId != null &&
                                post.user_id != currentUserId

                    // Display the original post.
                    item {

                        SocialPostCard(
                            userId = post.user_id,
                            username = post.username,
                            content = post.content,

                            latitude = post.latitude,
                            longitude = post.longitude,

                            score = post.score,
                            userVote = post.userVote,
                            commentCount = post.comment_count,

                            postType = post.post_type,
                            isRemoved = post.is_removed,
                            createdAt = post.created_at,

                            imagePath = post.imagePath,
                            avatarPath = post.avatarPath,

                            eventStartTime = post.event_start_at,
                            eventEndTime = post.event_end_at,

                            isTrending = post.isTrending,

                            // Only report other users' posts.
                            showReportAction = canReportPost,

                            // Disable unnecessary actions.
                            enableUsernameAction = false,
                            showCommentsAction = false,

                            onReportClick = {

                                if (canReportPost) {
                                    reportTarget =
                                        "post" to post.id
                                }
                            },

                            onUpvote = {
                                viewModel.onVote(1)
                            },

                            onDownvote = {
                                viewModel.onVote(-1)
                            }
                        )
                    }

                    // Display comments only when the post
                    // itself is available.
                    items(
                        items = threadComments(uiState.comments),
                        key = { it.comment.id }
                    ) { threadedComment ->

                        CommentRow(
                            comment = threadedComment.comment,
                            depth = threadedComment.depth,

                            onReplyClick = {

                                viewModel.onReplyClick(
                                    threadedComment.comment
                                )
                            },

                            onReportClick = {

                                if (
                                    currentUserId != null &&
                                    !threadedComment.comment.isMine
                                ) {

                                    reportTarget =
                                        "comment" to
                                                threadedComment.comment.id
                                }
                            }
                        )
                    }

                    // CASE 2: Content is being loaded.
                } else if (uiState.isLoading) {

                    item {

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),

                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {

                            CircularProgressIndicator()
                        }
                    }

                    // CASE 3: The post is unavailable.
                } else {

                    item {

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),

                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {

                            Text(
                                "This post is currently unavailable."
                            )

                            Button(
                                onClick = {
                                    viewModel.refreshContent()
                                }
                            ) {

                                Text("Retry")
                            }
                        }
                    }
                }
            }

            // Display reply information and comment input
            // only if the original post is available.
            if (uiState.post != null) {

                val parentComment = uiState.replyingTo

                if (parentComment != null) {

                    Row(
                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {

                        Text(
                            "Replying to ${parentComment.alias}"
                        )

                        Button(
                            onClick = {
                                viewModel.onCancelReply()
                            }
                        ) {

                            Text("Cancel")
                        }
                    }
                }

                // Comment submission controls.
                Row(
                    modifier = Modifier.fillMaxWidth(),

                    verticalAlignment =
                        Alignment.CenterVertically
                ) {

                    TextField(
                        value = uiState.commentText,

                        onValueChange = { newText ->

                            viewModel.onCommentTextChange(
                                newText
                            )
                        },

                        label = {
                            Text("Leave a comment!")
                        },

                        modifier = Modifier.weight(1f),

                        enabled = !uiState.isLoading
                    )

                    Button(
                        onClick = {
                            viewModel.onSendClick()
                        },

                        enabled =
                            !uiState.isLoading &&
                                    !uiState.isVoting &&
                                    uiState.commentText.isNotBlank()
                    ) {

                        Text("Send")
                    }
                }
            }
        }
    }

    // Shared reporting dialog for posts and comments.
    reportTarget?.let { (targetType, targetId) ->

        ReportDialog(

            title = if (targetType == "post")
                "Report Post"
            else
                "Report Comment",

            onConfirmReport = { reason ->

                scope.launch {

                    runCatching {

                        postRepository.reportContent(
                            targetType = targetType,
                            targetId = targetId,
                            reason = reason
                        )

                    }.onSuccess {

                        Toast.makeText(
                            context,

                            if (targetType == "post")
                                "Post reported"
                            else
                                "Comment reported",

                            Toast.LENGTH_SHORT
                        ).show()

                        // Retrieve the updated post and comments.
                        viewModel.refreshContent()

                    }.onFailure { e ->

                        Toast.makeText(
                            context,

                            e.message
                                ?: "Failed to report content",

                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },

            onDismiss = {
                reportTarget = null
            }
        )
    }
}