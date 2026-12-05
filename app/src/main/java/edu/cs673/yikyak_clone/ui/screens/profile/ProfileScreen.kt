package edu.cs673.yikyak_clone.ui.screens.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.cs673.yikyak_clone.R
import edu.cs673.yikyak_clone.data.model.SocialPost
import edu.cs673.yikyak_clone.ui.components.GeotaggedPostScreen
import edu.cs673.yikyak_clone.ui.components.ProfileImage
import edu.cs673.yikyak_clone.ui.components.SocialPostCard
import edu.cs673.yikyak_clone.ui.components.UserSessionViewModel
import kotlinx.datetime.Instant

// ProfileScreen.kt
@Composable

fun ProfileScreen(
    onNavigateToSettings: () -> Unit,
    viewModel: UserSessionViewModel
) {
    val profile by viewModel.profile
        .collectAsStateWithLifecycle()

    val samplePost = SocialPost(
        id = "post-1",
        user_id = "user-1",
        username = "anonymous",
        content = "Anyone know what's happening on campus today?",
        latitude = 40.7357,
        longitude = 74.1724,
        score = 5,
        userVote = 0,
        comment_count = 0,
        post_type = "post",
        is_removed = false,
        created_at = Instant.parse("2026-10-27T21:38:00Z")
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    )
    {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Absolute.Right
        )
        {
            IconButton( onClick = onNavigateToSettings) {
                Icon(
                    painter = painterResource(
                        id = R.drawable.settings
                    ),
                    contentDescription = "Settings",
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        ProfileImage()

        Text(text = profile?.username ?: "Loading...")
        Text(text = "${profile?.karma ?: "0"}")
        Text(text = "Karma")
        GeotaggedPostScreen()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            item(key = samplePost.id) {
                SocialPostCard(
                    userId = samplePost.user_id,
                    username = samplePost.username,
                    //avatarUrl = samplePost.avatarUrl,
                    //postImageUrl = samplePost.postImageUrl,
                    content = samplePost.content,
                    latitude = samplePost.latitude,
                    longitude = samplePost.longitude,
                    score = samplePost.score,
                    userVote = samplePost.userVote,
                    commentCount = samplePost.comment_count,
                    postType = samplePost.post_type,
                    isRemoved = samplePost.is_removed,
                    createdAt = samplePost.created_at,
                    onUpvote = { },
                    onDownvote = { }
                )
            }
        }
    }
}

