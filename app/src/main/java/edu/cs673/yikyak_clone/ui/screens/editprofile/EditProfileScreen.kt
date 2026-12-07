package edu.cs673.yikyak_clone.ui.screens.editprofile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    onBackClick: () -> Unit,
    viewModel: UserSessionViewModel
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(text = "Edit Profile")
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
                .padding(innerPadding) // Apply innerPadding here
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
                ProfileImage()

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
                            //avatarUrl = post.avatarUrl,
                            //postImageUrl = post.postImageUrl,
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
    }
}
