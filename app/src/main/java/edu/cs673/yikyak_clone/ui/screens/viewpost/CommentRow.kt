package edu.cs673.yikyak_clone.ui.screens.viewpost

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.cs673.yikyak_clone.data.model.Comment

private const val MAX_INDENT_DEPTH = 4
private const val INDENT_PER_LEVEL_DP = 16

@Composable
fun CommentRow(
    comment: Comment,
    depth: Int,
    onReplyClick: () -> Unit,
    onReportClick: () -> Unit = {}
) {
    val indent = minOf(depth, MAX_INDENT_DEPTH) * INDENT_PER_LEVEL_DP
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indent.dp + 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Text(
            text = comment.alias,
            fontWeight = FontWeight.Bold
        )
        Text(text = comment.content)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onReplyClick) { Text("Reply") }
            if (!comment.isMine) {
                TextButton(onClick = onReportClick) {
                    Text("Report")
                }
            }
        }
    }
}

@Preview
@Composable
fun CommentRowPreview() {
    CommentRow(
        comment = Comment(
            id = "1",
            content = "Yes it works!",
            score = 2,
            createdAt = "10/24/26",
            alias = "GreenOtter",
            parentId = null,
        ),
        onReplyClick = { },
        depth = 0,
    )
}