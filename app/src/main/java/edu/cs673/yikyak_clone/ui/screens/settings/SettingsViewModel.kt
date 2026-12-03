package edu.cs673.yikyak_clone.ui.screens.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.cs673.yikyak_clone.data.repository.SupabaseAuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val authRepository: SupabaseAuthRepository
) : ViewModel() {

    var isDeleting by mutableStateOf(false)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    var accountDeleted by mutableStateOf(false)
        private set

    fun deleteAccount() {

        if (isDeleting || accountDeleted) return

        isDeleting = true
        errorMessage = null

        viewModelScope.launch {

            try {

                authRepository.deleteAccount()

                accountDeleted = true

            } catch (error: CancellationException) {

                throw error

            } catch (error: Exception) {

                errorMessage = error.message
                    ?: "Unable to delete account"

            } finally {

                isDeleting = false
            }
        }
    }

    fun clearError() {
        errorMessage = null
    }
}
