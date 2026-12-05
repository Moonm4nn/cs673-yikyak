package edu.cs673.yikyak_clone.ui.screens.viewpost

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import edu.cs673.yikyak_clone.data.repository.SupabaseCommentRepository
import edu.cs673.yikyak_clone.data.repository.SupabasePostRepository
import edu.cs673.yikyak_clone.ui.components.SocialPostCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewPostScreen(
    postId: String,
    onBackClick: () -> Unit
) {
    val viewModel = remember {
        ViewPostViewModel(
            postId,
            SupabasePostRepository(),
            SupabaseCommentRepository(),
        )
    }
    val uiState = viewModel.uiState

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
                            userVote = 0,
                            commentCount = post.comment_count,
                            postType = post.post_type,
                            isRemoved = post.is_removed,
                            createdAt = post.created_at,
                            onUpvote = { },
                            onDownvote = { },
                        )
                    }
                }

                items(threadComments(uiState.comments)) { threadedComment ->
                    CommentRow(
                        comment = threadedComment.comment,
                        depth = threadedComment.depth,
                        onReplyClick = { viewModel.onReplyClick(threadedComment.comment) },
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
}
