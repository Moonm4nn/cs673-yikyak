package edu.cs673.yikyak_clone.ui.screens.createpost

import edu.cs673.yikyak_clone.data.repository.PostRepository
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import android.util.Log


//Holds UI state, input validation, and calls repository to create posts

private const val MAX_POST_LENGTH = 200
data class CreatePostUiState(
    val postContent: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val postCreated: Boolean = false,
    val imageUri: Uri? = null,
    val postType: String = "post",
    val eventStartDateTime: String? = null,
    val eventEndDateTime: String? = null,

)

sealed interface CreatePostUiAction {
    data class UpdatePostContent(val input: String) : CreatePostUiAction
    data class UpdateLocation(val lat: Double, val lng: Double) : CreatePostUiAction
    data class UpdatePostType(val type: String) : CreatePostUiAction
    data class UpdatePostEventStartDateTime(val start: String) : CreatePostUiAction
    data class UpdatePostEventEndDateTime(val end: String) : CreatePostUiAction
    data class CreatePost(val imageUri: Uri? = null) : CreatePostUiAction
    data class SetImage(val uri: Uri) : CreatePostUiAction
    object RemoveImage : CreatePostUiAction
    object LocationFailed : CreatePostUiAction
}

class CreatePostViewModel(
    private val postRepository: PostRepository,
    private val channelId: String? = null
) : ViewModel() {

    val TAG = "CreatePostViewModel"

    var uiState by mutableStateOf(CreatePostUiState())
        private set

    fun onUiAction(action: CreatePostUiAction) {
        when(action) {
            is CreatePostUiAction.LocationFailed -> {
                uiState = uiState.copy(
                    errorMessage = "Couldn't get your location. Make sure location is on and try again."
                )
            }

            is CreatePostUiAction.UpdateLocation -> {
                uiState = uiState.copy(
                    latitude = action.lat,
                    longitude = action.lng
                )
            }
            is CreatePostUiAction.UpdatePostContent -> {
                uiState = uiState.copy(
                    postContent = action.input,
                    errorMessage = null
                )
            }

            is CreatePostUiAction.SetImage -> {
                uiState = uiState.copy(imageUri = action.uri, errorMessage = null)
                Log.d(TAG, "SetImage: ${uiState.imageUri}")
            }
            is CreatePostUiAction.RemoveImage -> {
                uiState = uiState.copy(imageUri = null)
            }

            is CreatePostUiAction.UpdatePostType -> {
                uiState = uiState.copy(
                    postType = action.type,
                )
            }
            is CreatePostUiAction.UpdatePostEventStartDateTime -> {
                uiState = uiState.copy(
                    eventStartDateTime = action.start,
                )
            }
            is CreatePostUiAction.UpdatePostEventEndDateTime -> {
                uiState = uiState.copy(
                    eventEndDateTime = action.end,
                )
            }
            is CreatePostUiAction.CreatePost -> {
                if (uiState.isLoading || uiState.postCreated) return

                val lat = uiState.latitude
                val lng = uiState.longitude

                if (lat == null || lng == null) {
                    uiState = uiState.copy(
                        errorMessage = "Location is required in order to post",
                        postCreated = false)
                    return
                }

                val content = uiState.postContent.trim()

                if (content.isEmpty()) {
                    uiState = uiState.copy(
                        errorMessage = "Post cannot be empty",
                        postCreated = false)
                    return
                }

                if (content.length > MAX_POST_LENGTH) {
                    uiState = uiState.copy(
                        errorMessage = "Post cannot exceed $MAX_POST_LENGTH characters",
                        postCreated = false)
                    return
                }

                uiState = uiState.copy(
                    isLoading = true,
                    postCreated = false,
                    errorMessage = null,
                )

                Log.d(TAG, "CreatePost: ${uiState.imageUri}")
                viewModelScope.launch {
                    val result = postRepository.createPost(
                        postContent = content,
                        latitude = lat,
                        longitude = lng,
                        imageUri = action.imageUri,
                        channelId = channelId,
                        postType = uiState.postType,
                        startDateTime = uiState.eventStartDateTime,
                        endDateTime = uiState.eventEndDateTime,
                    )

                    uiState = if (result.isSuccess) {
                        uiState.copy(
                            isLoading = false,
                            errorMessage = null,
                            postCreated = true)
                    } else {
                        uiState.copy(
                            isLoading = false,
                            postCreated = false,
                            errorMessage = result.exceptionOrNull()?.message ?: "Failed to create post"
                        )
                    }
                }

            }
        }
    }
}

