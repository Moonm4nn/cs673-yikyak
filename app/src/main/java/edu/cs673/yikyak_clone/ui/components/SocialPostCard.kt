package edu.cs673.yikyak_clone.ui.components

// import coil.compose.AsyncImage
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import edu.cs673.yikyak_clone.R
import edu.cs673.yikyak_clone.data.avatarImageUrl
import edu.cs673.yikyak_clone.data.model.PollOption
import edu.cs673.yikyak_clone.data.postImageUrl
import edu.cs673.yikyak_clone.data.util.instantToText
import edu.cs673.yikyak_clone.data.util.relativeTimeText
import edu.cs673.yikyak_clone.ui.theme.DownvoteRed
import edu.cs673.yikyak_clone.ui.theme.TrendingBadgeText
import edu.cs673.yikyak_clone.ui.theme.UpvoteGreen
import kotlinx.datetime.Instant

@Composable
fun SocialPostCard(
    userId: String,
    username: String,
    // avatarUrl: String,
    imagePath: String? = null,
    content: String,
    latitude: Double,
    longitude: Double,
    score: Int,
    userVote: Int,
    commentCount: Int,
    isRemoved: Boolean,
    createdAt: Instant,
    postType: String,
    eventStartTime: Instant? = null,
    eventEndTime: Instant? = null,
    pollOptions: List<PollOption>? = null,
    onPollOptionClick: (String) -> Unit = {},
    onUsernameClick: () -> Unit = {},
    onReportClick: () -> Unit = {},
    onCommentsClick: () -> Unit = {},
    onUpvote: () -> Unit,
    onDownvote: () -> Unit,
    isTrending: Boolean = false,
    avatarPath: String? = null,

    showReportAction: Boolean = true,
    showVoteActions: Boolean = true,
    enableUsernameAction: Boolean = true,
    showCommentsAction: Boolean = true
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 2.dp
        )
    ) {
        Column {
            if (isTrending) {
                TrendingBadge(modifier = Modifier.padding(start = 12.dp, top = 12.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),

                verticalAlignment = Alignment.CenterVertically
            ) {

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            enabled = enableUsernameAction,
                            onClick = onUsernameClick
                        ),

                    verticalAlignment = Alignment.CenterVertically,

                    horizontalArrangement =
                        Arrangement.spacedBy(10.dp)
                ) {

                    ProfileImage(
                        imageModel = avatarPath?.let {
                            avatarImageUrl(it)
                        },

                        size = 40.dp,

                        contentDescription =
                            "$username's profile picture"
                    )

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {

                        Text(
                            text = username,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = relativeTimeText(createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (showReportAction) {

                    TextButton(onClick = onReportClick) {
                        Text("Report")
                    }
                }
            }

            if (imagePath != null) {
                AsyncImage(
                    model = postImageUrl(imagePath),
                    contentDescription = "Post image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)
                )
            }

            Column(Modifier.padding(12.dp)) {
                Text(text = content)
                // Add vote controls and reply count here.
            }
            if (postType == "event") {
                Column(Modifier.padding(12.dp)) {
                    Text("Start at ${instantToText(eventStartTime)}\nEnd at ${instantToText(eventEndTime)}")
                }
            }
            if (postType == "poll" && pollOptions != null) {
                PollSection(options = pollOptions, onOptionClick = onPollOptionClick)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),

                verticalAlignment = Alignment.CenterVertically
            ) {

                if (showVoteActions) {

                    IconButton(onClick = onUpvote) {

                        Icon(
                            painter = painterResource(
                                id = R.drawable.arrow_shape_up
                            ),

                            contentDescription = "Up arrow",

                            tint = if (userVote == 1)
                                UpvoteGreen
                            else
                                LocalContentColor.current,

                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Text(
                    text = if (showVoteActions)
                        "$score"
                    else
                        "$score points",

                    fontWeight = FontWeight.Bold
                )

                if (showVoteActions) {

                    IconButton(onClick = onDownvote) {

                        Icon(
                            painter = painterResource(
                                id = R.drawable.arrow_shape_up
                            ),

                            contentDescription = "Down arrow",

                            tint = if (userVote == -1)
                                DownvoteRed
                            else
                                LocalContentColor.current,

                            modifier = Modifier
                                .size(24.dp)
                                .rotate(180f)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (showCommentsAction) {

                    Button(onClick = onCommentsClick) {
                        Text("$commentCount comments")
                    }

                } else {

                    Text(
                        text = "$commentCount comments",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun PollSection(options: List<PollOption>, onOptionClick: (String) -> Unit) {
    val totalVotes = options.sumOf { it.voteCount }
    Column(
        modifier = Modifier.padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            PollOptionRow(
                option = option,
                totalVotes = totalVotes,
                onClick = { onOptionClick(option.optionId) },
            )
        }
        Text(
            text = if (totalVotes == 1) "1 vote" else "$totalVotes votes",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PollOptionRow(option: PollOption, totalVotes: Int, onClick: () -> Unit) {
    val fraction = if (totalVotes == 0) 0f else option.voteCount.toFloat() / totalVotes
    val highlight = if (option.isMyChoice) {
        MaterialTheme.colorScheme.primary
    } else {
        LocalContentColor.current
    }
    Column(modifier = Modifier.clickable { onClick() }) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (option.isMyChoice) "✓ ${option.label}" else option.label,
                color = highlight,
                fontWeight = if (option.isMyChoice) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
            Text(text = "${option.voteCount}", color = highlight)
        }
        LinearProgressIndicator(
            progress = { fraction },
            color = highlight,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .height(6.dp),
        )
    }
}

@Composable
fun TrendingBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
//            .background(TrendingBadgeBackground, RoundedCornerShape(50))
//            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🔥", fontSize = 12.sp)
        Spacer(Modifier.width(4.dp))
        Text(
            text = "Trending",
            color = TrendingBadgeText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
