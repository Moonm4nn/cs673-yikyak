package edu.cs673.yikyak_clone.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import edu.cs673.yikyak_clone.R

@Composable
fun ProfileImage(
    modifier: Modifier = Modifier,
    @DrawableRes imageId: Int =
        R.drawable.ic_launcher_background,
    contentDescription: String? =
        "Profile picture",
    imageModel: Any? = null,
    onClick: (() -> Unit)? = null,
    size: Dp = 120.dp
) {

    val placeholder = painterResource(id = imageId)

    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    AsyncImage(
        model = imageModel,
        contentDescription = contentDescription,
        placeholder = placeholder,
        error = placeholder,
        fallback = placeholder,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(clickModifier)
            .border(
                2.dp,
                Color.Gray,
                CircleShape
            )
    )
}

@Preview
@Composable
private fun ProfileImagePreview() {
    ProfileImage()
}