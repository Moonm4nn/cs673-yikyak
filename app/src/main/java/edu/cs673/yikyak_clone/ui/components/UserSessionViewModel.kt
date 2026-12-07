package edu.cs673.yikyak_clone.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.cs673.yikyak_clone.data.model.SocialPost
import edu.cs673.yikyak_clone.data.model.User
import edu.cs673.yikyak_clone.data.repository.PostRepository
import edu.cs673.yikyak_clone.data.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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
}