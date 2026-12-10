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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import edu.cs673.yikyak_clone.data.repository.SupabaseCommentRepository
import edu.cs673.yikyak_clone.data.repository.SupabasePostRepository
import edu.cs673.yikyak_clone.data.repository.SupabaseVoteRepository
import edu.cs673.yikyak_clone.ui.components.ReportDialog
import edu.cs673.yikyak_clone.ui.components.SocialPostCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewPostScreen(
    postId: String,
    onBackClick: () -> Unit
) {
    val postRepository = remember { SupabasePostRepository() }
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

    val scope = rememberCoroutineScope()
    var reportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }


    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(text = "Comments")
                },
                navigationIcon = {
                    Button(onClick = onBackClick) {
                        Text(text = "<")
                    }
                }
            )
        }
    )
    { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(modifier = Modifier.weight(1f)) {
                val post = uiState.post
                if (post != null) {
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
                            eventStartTime = post.event_start_at,
                            eventEndTime = post.event_end_at,
                            isTrending = post.isTrending,

                            onReportClick = {
                                reportTarget = "post" to post.id
                            },

                            onUpvote = {
                                viewModel.onVote(1)
                            },

                            onDownvote = {
                                viewModel.onVote(-1)
                            },

                            avatarPath = post.avatarPath,
                        )
                    }
                }

                items(threadComments(uiState.comments)) { threadedComment ->
                    CommentRow(
                        comment = threadedComment.comment,
                        depth = threadedComment.depth,
                        onReplyClick = { viewModel.onReplyClick(threadedComment.comment) },
                        onReportClick = { reportTarget = "comment" to threadedComment.comment.id },
                    )
                }
            }
            val parentComment = uiState.replyingTo
            if (parentComment != null) {
                Row {
                    Text("Replying to ${parentComment.alias}")
                    Button(onClick = { viewModel.onCancelReply() }) { Text("Cancel") }
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                TextField(
                    value = uiState.commentText,
                    onValueChange = { newText -> viewModel.onCommentTextChange(newText) },
                    label = { Text("Leave a comment!") },
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { viewModel.onSendClick() }) { Text("Send") }
            }
        }
    }

    reportTarget?.let { (targetType, targetId) ->
        ReportDialog(
            title = if (targetType == "post") "Report Post" else "Report Comment",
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
                            if (targetType == "post") "Post reported" else "Comment reported",
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { e ->
                        Toast.makeText(
                            context,
                            e.message ?: "Failed to report content",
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
