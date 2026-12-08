package edu.cs673.yikyak_clone.ui.screens.editprofile

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.cs673.yikyak_clone.data.avatarImageUrl
import edu.cs673.yikyak_clone.ui.components.ProfileImage
import edu.cs673.yikyak_clone.ui.components.UserSessionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    onBackClick: () -> Unit,
    viewModel: UserSessionViewModel
) {

    val context = LocalContext.current

    val profile by viewModel.profile
        .collectAsStateWithLifecycle()

    val isSaving by viewModel.isSavingProfile
        .collectAsStateWithLifecycle()

    val errorMessage by viewModel.profileEditError
        .collectAsStateWithLifecycle()

    val profileSaved by viewModel.profileSaved
        .collectAsStateWithLifecycle()

    var username by rememberSaveable(profile?.id) {
        mutableStateOf(profile?.username.orEmpty())
    }

    var selectedImageUri by rememberSaveable(profile?.id) {
        mutableStateOf<String?>(null)
    }

    val selectedImage = selectedImageUri?.let {
        Uri.parse(it)
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->

        if (uri != null) {
            selectedImageUri = uri.toString()
            viewModel.clearProfileEditError()
        }
    }

    val hasChanges =
        username.trim() != profile?.username.orEmpty() ||
                selectedImage != null

    val isValidUsername =
        username.trim().length in 1..30

    BackHandler(enabled = isSaving) {
        // Prevent navigation during profile update.
    }

    LaunchedEffect(profileSaved) {

        if (profileSaved) {

            viewModel.consumeProfileSaved()

            Toast.makeText(
                context,
                "Profile updated",
                Toast.LENGTH_SHORT
            ).show()

            onBackClick()
        }
    }

    Scaffold(

        topBar = {

            TopAppBar(
                title = {
                    Text("Edit Profile")
                },
                navigationIcon = {

                    TextButton(
                        onClick = onBackClick,
                        enabled = !isSaving
                    ) {
                        Text("Back")
                    }
                }
            )
        }

    ) { innerPadding ->

        if (profile == null) {

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Profile unavailable. Please go back.")
            }

        } else {

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),

                horizontalAlignment =
                    Alignment.CenterHorizontally,

                verticalArrangement =
                    Arrangement.spacedBy(16.dp)

            ) {

                Spacer(modifier = Modifier.height(16.dp))

                ProfileImage(
                    imageModel = selectedImage
                        ?: profile?.avatarPath?.let {
                            avatarImageUrl(it)
                        },
                    contentDescription =
                        "Tap to change profile picture",
                    onClick = if (!isSaving) {
                        {
                            imagePicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts
                                        .PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    } else {
                        null
                    }
                )

                TextButton(
                    enabled = !isSaving,
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts
                                    .PickVisualMedia.ImageOnly
                            )
                        )
                    }
                ) {
                    Text("Change profile picture")
                }

                if (selectedImage != null) {

                    TextButton(
                        enabled = !isSaving,
                        onClick = {
                            selectedImageUri = null
                        }
                    ) {
                        Text("Discard selected picture")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = username,

                    onValueChange = {
                        username = it
                        viewModel.clearProfileEditError()
                    },

                    modifier = Modifier.fillMaxWidth(),

                    label = {
                        Text("Username")
                    },

                    singleLine = true,

                    enabled = !isSaving,

                    isError = !isValidUsername,

                    supportingText = {
                        Text("${username.trim().length}/30")
                    }
                )

                errorMessage?.let { message ->

                    Text(
                        text = message,
                        color =
                            MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(

                    onClick = {

                        viewModel.updateProfile(
                            context = context,
                            username = username,
                            imageUri = selectedImage
                        )
                    },

                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),

                    enabled =
                        hasChanges &&
                                isValidUsername &&
                                !isSaving

                ) {

                    if (isSaving) {

                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp
                        )

                        Spacer(
                            modifier = Modifier.width(8.dp)
                        )

                        Text("Saving changes...")

                    } else {

                        Text("Save Changes")
                    }
                }

                OutlinedButton(
                    onClick = onBackClick,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}