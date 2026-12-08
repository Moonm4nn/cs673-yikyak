package edu.cs673.yikyak_clone.ui.components

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.cs673.yikyak_clone.data.model.SocialPost
import edu.cs673.yikyak_clone.data.model.User
import edu.cs673.yikyak_clone.data.repository.PostRepository
import edu.cs673.yikyak_clone.data.repository.UserRepository
import edu.cs673.yikyak_clone.data.util.compressToJpeg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UserSessionViewModel(
    private val userRepository: UserRepository,
    private val postRepository: PostRepository
) : ViewModel() {

    private val _profile =
        MutableStateFlow<User?>(null)

    val profile = _profile.asStateFlow()

    private val _userPosts =
        MutableStateFlow<List<SocialPost>>(emptyList())

    val userPosts = _userPosts.asStateFlow()

    private val _latitude =
        MutableStateFlow<Double?>(null)

    val latitude = _latitude.asStateFlow()

    private val _longitude =
        MutableStateFlow<Double?>(null)

    val longitude = _longitude.asStateFlow()

    private val _isSavingProfile =
        MutableStateFlow(false)

    val isSavingProfile =
        _isSavingProfile.asStateFlow()


    private val _profileEditError =
        MutableStateFlow<String?>(null)

    val profileEditError =
        _profileEditError.asStateFlow()


    private val _profileSaved =
        MutableStateFlow(false)

    val profileSaved =
        _profileSaved.asStateFlow()

    fun loadProfile(userId: String) {
        viewModelScope.launch {
            _profile.value =
                userRepository.getUser(userId)
        }
    }

    fun loadUserPosts(userId: String) {
        viewModelScope.launch {
            _userPosts.value =
                postRepository.getUserPosts(userId)
        }
    }

    fun updateLocation(lat: Double?, lon: Double?) {
        _latitude.value = lat
        _longitude.value = lon
    }

    fun updateProfile(
        context: Context,
        username: String,
        imageUri: Uri?
    ) {

        if (_isSavingProfile.value) return

        val currentProfile = _profile.value ?: return

        val normalizedUsername = username.trim()

        if (normalizedUsername.length !in 1..30) {
            _profileEditError.value =
                "Username must contain 1-30 characters"
            return
        }

        val appContext = context.applicationContext

        _isSavingProfile.value = true
        _profileEditError.value = null
        _profileSaved.value = false

        viewModelScope.launch {

            try {

                val avatarBytes = imageUri?.let { uri ->

                    withContext(Dispatchers.IO) {
                        compressToJpeg(
                            context = appContext,
                            uri = uri,
                            maxSide = 512,
                            quality = 80
                        )
                    }
                }

                val updatedProfile =
                    userRepository.updateProfile(
                        userId = currentProfile.id,
                        username = normalizedUsername,
                        avatarBytes = avatarBytes
                    ).getOrThrow()

                _profile.value = updatedProfile

                // Refresh previous posts so username
                // changes are reflected there too.
                loadUserPosts(updatedProfile.id)

                _profileSaved.value = true

            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {

                _profileEditError.value =
                    error.message ?: "Unable to update profile"

            } finally {

                _isSavingProfile.value = false
            }
        }
    }

    fun clearProfileEditError() {
        _profileEditError.value = null
    }

    fun consumeProfileSaved() {
        _profileSaved.value = false
    }
}