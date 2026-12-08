package edu.cs673.yikyak_clone.data.repository

import android.content.Context
import android.net.Uri
import edu.cs673.yikyak_clone.data.model.SocialPost
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import edu.cs673.yikyak_clone.data.remote.SupabaseClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import edu.cs673.yikyak_clone.data.model.FeedSortMode
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import java.io.ByteArrayOutputStream
import java.util.UUID

/*
Repository layer for post operations (keeps Data separate from UI)
for creating / retrieving posts while keeping database details
out of the UI and ViewModel
*/

interface PostRepository {
    suspend fun createPost(
        postContent: String,
        latitude: Double,
        longitude: Double,
        imageUri: Uri? = null,
        channelId: String? = null,
        postType: String,
        startDateTime: String? = null,
        endDateTime: String? = null,
    ): Result<Unit>

    suspend fun getPosts(
        pageNum: Int,
        pageSize: Int,
        latitude: Double,
        longitude: Double,
        sortMode: FeedSortMode,
        channelId: String? = null,
    ): List<SocialPost>

    suspend fun getUserPosts(
        userId: String
    ): List<SocialPost>

    suspend fun getPost(
        postId: String
    ): Result<SocialPost>

    suspend fun blockUser(blockedUserId: String)

    suspend fun reportContent(
        targetType: String,
        targetId: String,
        reason: String
    )
}

class SupabasePostRepository(
    private val supabase: SupabaseClient = SupabaseClientProvider.client,
    private val appContext: Context? = null
) : PostRepository {

    override suspend fun createPost(
        postContent: String,
        latitude: Double,
        longitude: Double,
        imageUri: Uri?,
        channelId: String?,
        postType: String,
        startDateTime: String?,
        endDateTime: String?,
    ): Result<Unit> = runCatching {
        val imagePath = imageUri?.let { uploadImage(it) }
        supabase.postgrest.rpc(
            function = "create_post",
            parameters = buildJsonObject {
                put("p_content", postContent)
                put("p_lat", latitude)
                put("p_lng", longitude)
                put("p_channel_id", channelId)
                put("p_post_type", postType)
                if (!startDateTime.isNullOrBlank() && startDateTime != "null") {
                    put("p_event_start_at", startDateTime)
                }
                if (!endDateTime.isNullOrBlank() && endDateTime != "null") {
                    put("p_event_end_at", endDateTime)
                }
                put("p_image_path", imagePath)
            }
        )
    }

    private suspend fun uploadImage(uri: Uri): String {
        val context = requireNotNull(appContext) { "A Context is required to upload images" }
        val bytes = withContext(Dispatchers.IO) { compressToJpeg(context, uri) }


        val path = "${UUID.randomUUID()}.jpg"
        supabase.storage.from("post-images").upload(path, bytes) {
            contentType = ContentType.Image.JPEG
            upsert = false
        }
        return path
    }

    // Gets a single page worth of posts
    override suspend fun getPosts(
        pageNum: Int,
        pageSize: Int,
        latitude: Double,
        longitude: Double,
        sortMode: FeedSortMode,
        channelId: String?,
    ): List<SocialPost> {
        // Calculate the index range of posts to fetch
        val fromPostIndex = pageNum * pageSize
        val toPostIndex = fromPostIndex + pageSize - 1

        // Fetch posts within the specified radius
        val jsonArrayResult = supabase.postgrest.rpc(
            function = "get_posts_within_radius",
            parameters = buildJsonObject {
                put("u_lat", latitude)
                put("u_lng", longitude)
                put("p_channel_id", channelId)
                put("rad_km", 5.0)
                put("page_offset", fromPostIndex)
                put("page_limit", toPostIndex)
                put("sort_mode", sortMode.apiValue)
            }
        )


        // Convert the JSON array to a list of posts and return it
        return jsonArrayResult.decodeList<SocialPost>()
    }

    override suspend fun getUserPosts(userId: String): List<SocialPost> {
        val jsonArrayResult = supabase.postgrest.rpc(
            function = "get_user_posts",
            parameters = buildJsonObject {
                put("p_user_id", userId)
            }
        )
        return jsonArrayResult.decodeList<SocialPost>()
    }

    override suspend fun getPost(postId: String): Result<SocialPost> = runCatching {
        supabase.postgrest.from("posts").select {
            filter { eq("id", postId) }
        }.decodeSingle<SocialPost>()
    }

    override suspend fun blockUser(blockedUserId: String) {
        supabase.postgrest.rpc(
            function = "block_user",
            parameters = buildJsonObject {
                put("p_blocked_user_id", blockedUserId)
            }
        )
    }

    override suspend fun reportContent(
        targetType: String,
        targetId: String,
        reason: String
    ) {
        supabase.postgrest.rpc(
            function = "report_content",
            parameters = buildJsonObject {
                put("p_target_type", targetType)
                put("p_target_id", targetId)
                put("p_reason", reason)
            }
        )
    }
}

private fun compressToJpeg(context: Context, uri: Uri, maxSide: Int = 1080, quality: Int = 85): ByteArray {
    val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > maxSide) {
                val scale = maxSide.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * scale).toInt(),
                    (info.size.height * scale).toInt()
                )
            }
        }
    } else {
        val decoded = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
        val longest = maxOf(decoded.width, decoded.height)
        if (longest > maxSide) {
            val scale = maxSide.toFloat() / longest
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
        } else decoded
    }
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
}