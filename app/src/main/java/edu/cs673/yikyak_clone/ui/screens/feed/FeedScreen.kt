package edu.cs673.yikyak_clone.ui.screens.feed

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.cs673.yikyak_clone.R
import edu.cs673.yikyak_clone.data.getCurrentLocation
import edu.cs673.yikyak_clone.data.model.FeedSortMode
import edu.cs673.yikyak_clone.data.model.PollOption
import edu.cs673.yikyak_clone.data.model.SocialPost
import edu.cs673.yikyak_clone.data.remote.SupabaseClientProvider
import edu.cs673.yikyak_clone.data.repository.SupabaseChannelRepository
import edu.cs673.yikyak_clone.data.repository.SupabasePollRepository
import edu.cs673.yikyak_clone.data.repository.SupabasePostRepository
import edu.cs673.yikyak_clone.data.repository.SupabaseVoteRepository
import edu.cs673.yikyak_clone.ui.components.ChannelImage
import edu.cs673.yikyak_clone.ui.components.ReportDialog
import edu.cs673.yikyak_clone.ui.components.SocialPostCard
import edu.cs673.yikyak_clone.ui.components.UserSessionViewModel
import edu.cs673.yikyak_clone.ui.screens.channel.ChannelListViewModel
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun FeedScreen(
    modifier: Modifier = Modifier,
    userSessionViewModel: UserSessionViewModel,
    onPostClick: (String) -> Unit,
    onSearchChannelsClick: () -> Unit = {},
    onCreatePostClick: (channelId: String?, channelName: String?) -> Unit = { _, _ -> },
    selectedChannelId: String?,
    onChannelSelected: (String?) -> Unit,
) {

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val channelListViewModel = remember { ChannelListViewModel(SupabaseChannelRepository()) }
    val channelState = channelListViewModel.uiState
    val channels = channelState.channels
    val selectedChannel = channels.firstOrNull { it.id == selectedChannelId }

    ModalNavigationDrawer(
        modifier = modifier,
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 28.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                )
                {
                    Text(
                        text = "Channels",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            scope.launch {
                                drawerState.close()
                                onSearchChannelsClick()
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.magnifying_glass),
                            contentDescription = "Search channels",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Entry for the public feed
                NavigationDrawerItem(
                    label = { Text("Nearby") },
                    icon = { ChannelImage("Nearby") },
                    selected = selectedChannelId == null,
                    onClick = {
                        onChannelSelected(null)
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                when {
                    channelState.isLoading && channels.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.padding(28.dp))
                    }
                    channelState.errorMessage != null && channels.isEmpty() -> {
                        Column(modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp)) {
                            Text(channelState.errorMessage, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { channelListViewModel.loadChannels() }) { Text("Retry") }
                        }
                    }
                }

                channels.forEach { channel ->
                    NavigationDrawerItem(
                        label = { Text(channel.name) },
                        icon = { ChannelImage(channel.name) },
                        selected = selectedChannelId == channel.id,
                        onClick = {
                            onChannelSelected(channel.id)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                    )
                }
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                        Icon(
                            painter = painterResource(
                                id = R.drawable.channel_menu
                            ),
                            contentDescription = "Open Channels"
                        )
                    }
                    Text(
                        text = selectedChannel?.name ?: "Yik Yak",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                // Changing the key rebuilds everything inside: a new ViewModel, scroll position, and location fetch
                key(selectedChannelId) {
                    FeedContent(
                        userSessionViewModel = userSessionViewModel,
                        channelId = selectedChannelId,
                        onPostClick = onPostClick
                    )
                }
            }
            FloatingActionButton(
                onClick = { onCreatePostClick(selectedChannelId, selectedChannel?.name) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Text("+")
            }
        }

    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedContent(
    userSessionViewModel: UserSessionViewModel,
    channelId: String?,
    onPostClick: (String) -> Unit
) {
    val latitude by userSessionViewModel.latitude.collectAsStateWithLifecycle()
    val longitude by userSessionViewModel.longitude.collectAsStateWithLifecycle()
    val postRepository = remember { SupabasePostRepository() }
    val voteRepository = remember { SupabaseVoteRepository() }
    val pollRepository = remember { SupabasePollRepository() }
    val viewModel = remember {
        FeedViewModel(postRepository, voteRepository, pollRepository, channelId)
    }
    val uiState = viewModel.uiState
    val currentUserId = SupabaseClientProvider.client.auth.currentUserOrNull()?.id
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var postToReport by remember { mutableStateOf<SocialPost?>(null) }

    // Producing error message
    LaunchedEffect(uiState.errorMessage) {
        val message = uiState.errorMessage

        if (message != null && uiState.posts.isNotEmpty()) {
            Toast.makeText(
                context,
                message,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Get user's location and trigger initial load when feed opens
    LaunchedEffect(latitude, longitude) {
        val lat = latitude
        val lng = longitude
        if (lat != null && lng != null) {
            viewModel.onUiAction(
                FeedUiAction.UpdateLocation(lat, lng)
            )
        } else {
            getCurrentLocation(context) { fetchedLat, fetchedLng ->
                userSessionViewModel.updateLocation(fetchedLat, fetchedLng)
                viewModel.onUiAction(
                    FeedUiAction.UpdateLocation(fetchedLat, fetchedLng)
                )
            }
        }
    }

    // Monitor list scrolling position to load subsequent database chunks
    LaunchedEffect(listState, viewModel) {
        snapshotFlow {
            val state = viewModel.uiState
            val lastIndex = listState.layoutInfo
                .visibleItemsInfo.lastOrNull()?.index

            lastIndex != null &&
                    state.posts.isNotEmpty() &&
                    !state.isLoading &&
                    !state.isRefreshing &&
                    !state.endReached &&
                    lastIndex >= state.posts.size - 3
        }.collect { shouldLoadMore ->
            if (shouldLoadMore) {
                viewModel.onUiAction(
                    FeedUiAction.LoadNextPage
                )
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .fillMaxSize()
            .padding()
    )
    {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val controlsEnabled = !uiState.isLoading && !uiState.isRefreshing
            FeedSortMode.entries.forEach { mode ->
                val onClick = { viewModel.onUiAction(FeedUiAction.SetSortMode(mode)) }
                if (uiState.sortMode == mode) {
                    Button(onClick = onClick, enabled = controlsEnabled) { Text(mode.label) }
                } else {
                    OutlinedButton(onClick = onClick, enabled = controlsEnabled) { Text(mode.label) }
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = {
                viewModel.onUiAction(FeedUiAction.RefreshFeed)
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
            ) {
                items(uiState.posts, key = { it.id }) { post ->
                    SocialPostItem(
                        post = post,

                        canModeratePost =
                            currentUserId != null &&
                                    post.user_id != currentUserId,

                        pollOptions = uiState.pollOptions[post.id],

                        onPollOptionClick = { optionId ->
                            viewModel.onPollVote(post.id, optionId)
                        },

                        onUsernameClick = {

                            if (
                                currentUserId != null &&
                                post.user_id != currentUserId
                            ) {

                                viewModel.onUiAction(
                                    FeedUiAction.RequestBlockUser(post)
                                )
                            }
                        },

                        onReportClick = {

                            if (
                                currentUserId != null &&
                                post.user_id != currentUserId
                            ) {
                                postToReport = post
                            }
                        },

                        onCommentsClick = {
                            onPostClick(post.id)
                        },

                        onUpvote = {
                            viewModel.onVote(post.id, 1)
                        },

                        onDownvote = {
                            viewModel.onVote(post.id, -1)
                        }
                    )
                }

                // Existing bottom loading indicator
                if (uiState.isLoading && uiState.posts.isNotEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
            }

            // Initial loading indicator
            if (uiState.isLoading && uiState.posts.isEmpty()) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Error message
            else if (
                !uiState.errorMessage.isNullOrBlank() &&
                uiState.posts.isEmpty()
            ) {
                Text(
                    text = uiState.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp),
                    textAlign = TextAlign.Center
                )
            }

            // Empty feed message
            else if (
                uiState.latitude != null &&
                !uiState.isLoading &&
                !uiState.isRefreshing &&
                uiState.posts.isEmpty()
            ) {
                Text(
                    text = if (uiState.sortMode == FeedSortMode.TRENDING)
                        "Nothing trending right now"
                    else
                        "No posts nearby yet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    // Block user pop up
    uiState.postToBlockUser?.let { selectedPost ->
        BlockUserDialog(
            username = selectedPost.username,
            onConfirmBlock = {
                viewModel.onUiAction(FeedUiAction.ConfirmBlockUser)
            },
            onDismiss = {
                viewModel.onUiAction(FeedUiAction.DismissBlockDialog)
            }
        )
    }

    postToReport?.let { targetPost ->

        ReportDialog(
            title = "Report Post",

            onConfirmReport = { reason ->

                scope.launch {

                    runCatching {

                        postRepository.reportContent(
                            targetType = "post",
                            targetId = targetPost.id,
                            reason = reason
                        )

                    }.onSuccess {

                        Toast.makeText(
                            context,
                            "Post reported",
                            Toast.LENGTH_SHORT
                        ).show()

                        viewModel.onUiAction(
                            FeedUiAction.RefreshFeed
                        )

                    }.onFailure { error ->

                        Toast.makeText(
                            context,

                            error.message
                                ?: "Failed to report post",

                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },

            onDismiss = {
                postToReport = null
            }
        )
    }
}

// Social Post Item
@Composable
fun SocialPostItem(
    post: SocialPost,
    onUsernameClick: () -> Unit,
    onReportClick: () -> Unit = {},
    onCommentsClick: () -> Unit,
    onUpvote: () -> Unit = {},
    onDownvote: () -> Unit = {},
    pollOptions: List<PollOption>? = null,
    onPollOptionClick: (String) -> Unit = {},
    canModeratePost: Boolean = true
    ) {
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
        isRemoved = post.is_removed,
        createdAt = post.created_at,
        postType = post.post_type,
        eventStartTime = post.event_start_at,
        eventEndTime = post.event_end_at,
        pollOptions = pollOptions,
        onPollOptionClick = onPollOptionClick,
        onUsernameClick = onUsernameClick,
        onReportClick = onReportClick,
        onCommentsClick = onCommentsClick,
        onUpvote = onUpvote,
        onDownvote = onDownvote,
        isTrending = post.isTrending,
        avatarPath = post.avatarPath,
    )
}

@Composable
private fun BlockUserDialog(
    username: String?,
    onConfirmBlock: () -> Unit,
    onDismiss: () -> Unit
) {
    val displayName = username?.takeIf { it.isNotBlank() } ?: "this user"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "Block User")
        },
        text = {
            Text(text = "Would you like to block $displayName?")
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirmBlock()
                    onDismiss()
                }
            ) {
                Text("Yes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("No")
            }
        }
    )
}