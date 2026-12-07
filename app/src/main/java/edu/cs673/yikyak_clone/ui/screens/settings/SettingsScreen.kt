package edu.cs673.yikyak_clone.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    onNavigateToEditProfile: () -> Unit,
    onAccountDeleted: () -> Unit,
    viewModel: SettingsViewModel
) {

    val context = LocalContext.current

    var showDeleteDialog by remember {
        mutableStateOf(false)
    }

    var showBlockedDialog by remember {
        mutableStateOf(false)
    }

    var userToUnblock by remember {
        mutableStateOf<edu.cs673.yikyak_clone.data.model.BlockedUser?>(null)
    }

    val busy = viewModel.isDeleting ||
            viewModel.accountDeleted

    BackHandler(enabled = busy) {
        // Prevent accidental navigation during deletion.
    }

    LaunchedEffect(viewModel.accountDeleted) {

        if (viewModel.accountDeleted) {
            onAccountDeleted()
        }
    }

    Scaffold(

        topBar = {

            TopAppBar(

                title = {
                    Text("Settings")
                },

                navigationIcon = {

                    Button(
                        onClick = onBackClick,
                        enabled = !busy
                    ) {
                        Text("<")
                    }
                }
            )
        }

    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),

            verticalArrangement =
                Arrangement.spacedBy(8.dp)
        ) {

            Button(
                onClick = onNavigateToEditProfile,
                enabled = !busy
            ) {
                Text("Edit Account")
            }

            Button(
                enabled = !busy,
                onClick = {
                    viewModel.clearError()
                    viewModel.loadBlockedUsers()
                    showBlockedDialog = true
                }
            ) {
                Text("Blocked Accounts")
            }

            Button(
                enabled = !busy,
                onClick = {
                    Toast.makeText(
                        context,
                        "Not implemented",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            ) {
                Text("Report Account")
            }

            Button(
                enabled = !busy,

                colors = ButtonDefaults.buttonColors(
                    containerColor =
                        MaterialTheme.colorScheme.error,

                    contentColor =
                        MaterialTheme.colorScheme.onError
                ),

                onClick = {
                    viewModel.clearError()
                    showDeleteDialog = true
                }
            ) {
                Text("Delete Account")
            }

            if (busy) {

                CircularProgressIndicator()

                Text("Deleting account...")
            }

            viewModel.errorMessage?.let { message ->

                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (showBlockedDialog) {

        AlertDialog(

            onDismissRequest = {
                showBlockedDialog = false
            },

            title = {
                Text("Blocked Accounts")
            },

            text = {
                if (viewModel.isLoadingBlocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (viewModel.blockedUsers.isEmpty()) {
                    Text("No blocked accounts.")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = viewModel.blockedUsers,
                            key = { it.blocked_id }
                        ) { blockedUser ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = blockedUser.username,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        userToUnblock = blockedUser
                                    }
                                ) {
                                    Text("Unblock")
                                }
                            }
                        }
                    }
                }
            },

            confirmButton = {

                TextButton(
                    onClick = {
                        showBlockedDialog = false
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }

    userToUnblock?.let { targetUser ->

        AlertDialog(

            onDismissRequest = {
                userToUnblock = null
            },

            title = {
                Text("Unblock ${targetUser.username}?")
            },

            text = {
                Text(
                    "You will now be able to see ${targetUser.username}'s posts. " +
                            "They won't be notified that you unblocked them."
                )
            },

            confirmButton = {

                TextButton(
                    onClick = {
                        viewModel.unblockUser(targetUser.blocked_id)
                        userToUnblock = null
                    }
                ) {
                    Text("Unblock")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        userToUnblock = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteDialog) {

        AlertDialog(

            onDismissRequest = {
                showDeleteDialog = false
            },

            title = {
                Text("Delete account?")
            },

            text = {
                Text(
                    "Your account and associated content " +
                            "will be permanently deleted. " +
                            "This action cannot be undone."
                )
            },

            confirmButton = {

                TextButton(
                    onClick = {

                        showDeleteDialog = false

                        viewModel.deleteAccount()
                    }
                ) {

                    Text(
                        "Delete",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        showDeleteDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
