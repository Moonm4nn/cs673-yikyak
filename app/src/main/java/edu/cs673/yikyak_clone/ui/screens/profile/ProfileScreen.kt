package edu.cs673.yikyak_clone.ui.screens.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.cs673.yikyak_clone.R
import edu.cs673.yikyak_clone.ui.components.GeotaggedPostScreen
import edu.cs673.yikyak_clone.ui.components.ProfileImage
import edu.cs673.yikyak_clone.ui.components.SocialPostCard
import edu.cs673.yikyak_clone.ui.components.UserSessionViewModel
import edu.cs673.yikyak_clone.data.avatarImageUrl

// ProfileScreen.kt
@Composable

fun ProfileScreen(
    onNavigateToSettings: () -> Unit,
    viewModel: UserSessionViewModel
) {
    val profile by viewModel.profile
        .collectAsStateWithLifecycle()

    val userPosts by viewModel.userPosts
        .collectAsStateWithLifecycle()

    LaunchedEffect(profile?.id) {
        profile?.id?.let { userId ->
            viewModel.loadUserPosts(userId)
        }
    }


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
        ProfileImage(
            imageModel = profile?.avatarPath?.let {
                avatarImageUrl(it)
            }
        )

        Text(text = profile?.username ?: "Loading...")
        Text(text = "${profile?.karma ?: "0"}")
        Text(text = "Karma")

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                items = userPosts,
                key = { post -> post.id }
            ) { post ->
                SocialPostCard(
                    userId = post.user_id,
                    username = post.username,
                    imagePath = post.imagePath,
                    content = post.content,
                    latitude = post.latitude,
                    longitude = post.longitude,
                    score = post.score,
                    userVote = post.userVote,
                    commentCount = post.comment_count,
                    postType = post.post_type,
                    isRemoved = post.is_removed,
                    createdAt = post.created_at,
                    onUpvote = { },
                    onDownvote = { }
                )
            }
        }
    }
}