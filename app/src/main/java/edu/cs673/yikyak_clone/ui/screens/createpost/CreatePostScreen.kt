package edu.cs673.yikyak_clone.ui.screens.createpost

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil3.compose.AsyncImage
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.cs673.yikyak_clone.ui.components.UserSessionViewModel
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import edu.cs673.yikyak_clone.data.getCurrentLocation
import edu.cs673.yikyak_clone.data.repository.SupabasePollRepository
import edu.cs673.yikyak_clone.data.repository.SupabasePostRepository
import edu.cs673.yikyak_clone.data.util.combineDateTime
import edu.cs673.yikyak_clone.data.util.timestampToText
import edu.cs673.yikyak_clone.ui.components.ChannelImage
import edu.cs673.yikyak_clone.R
import java.util.Calendar

private const val MAX_POST_LENGTH = 200

@Composable
fun CreatePostScreen(
    modifier: Modifier = Modifier,
    userSessionViewModel: UserSessionViewModel? = null,
    channelId: String? = null,
    channelName: String? = null,
    onBackClick: () -> Unit = {},
    onPostSuccess: () -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { SupabasePostRepository(appContext = context.applicationContext) }
    val pollRepository = remember { SupabasePollRepository() }
    val viewModel = remember (channelId) {
        CreatePostViewModel(repository, channelId, pollRepository)
    }
    val uiState = viewModel.uiState

    val eventDatesError = if (uiState.postType == "event") {
        validateEventDates(
            startDateTime = uiState.eventStartDateTime,
            endDateTime = uiState.eventEndDateTime
        )
    } else {
        null
    }

    val postTypeExpanded = remember { mutableStateOf(false) }
    val postTypeOptions = listOf("Post", "Event", "Poll")
    val postTypeSelectedOption = remember { mutableIntStateOf(0) }
    val displayName = if (channelId == null) "Nearby" else (channelName ?: "Channel")
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.onUiAction(CreatePostUiAction.SetImage(uri))
    }

    val sharedLat = userSessionViewModel?.latitude?.collectAsStateWithLifecycle()?.value
    val sharedLng = userSessionViewModel?.longitude?.collectAsStateWithLifecycle()?.value

    LaunchedEffect(sharedLat, sharedLng) {
        if (sharedLat != null && sharedLng != null) {
            viewModel.onUiAction(CreatePostUiAction.UpdateLocation(sharedLat, sharedLng))
        }
    }

    LaunchedEffect(uiState.postCreated) {
        if (uiState.postCreated) {
            onPostSuccess()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                )
                {
                    IconButton(onClick = onBackClick) {
                        Text("←")
                    }
                    Text(
                        text = ("New " + postTypeOptions[postTypeSelectedOption.intValue]),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        ChannelImage(displayName)
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    Button(
                        onClick = {
                            val lat = sharedLat ?: uiState.latitude
                            val lon = sharedLng ?: uiState.longitude
                            if (lat != null && lon != null) {
                                viewModel.onUiAction(CreatePostUiAction.UpdateLocation(lat, lon))
                                viewModel.onUiAction(CreatePostUiAction.CreatePost())
                            } else {
                                getCurrentLocation(context) { fetchedLat, fetchedLon ->
                                    userSessionViewModel?.updateLocation(fetchedLat, fetchedLon)
                                    viewModel.onUiAction(CreatePostUiAction.UpdateLocation(fetchedLat, fetchedLon))
                                    viewModel.onUiAction(CreatePostUiAction.CreatePost())
                                }
                            }
                        },

                        enabled = !uiState.isLoading &&
                                !uiState.postCreated &&
                                uiState.postContent.isNotBlank() &&
                                uiState.postContent.length <= MAX_POST_LENGTH &&
                                when (uiState.postType) {
                                    "event" -> eventDatesError == null

                                    "poll" -> uiState.pollOptions.count {
                                        it.isNotBlank()
                                    } >= MIN_POLL_OPTIONS

                                    "post" -> true

                                    else -> false
                                },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Post")
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding(),
                tonalElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !uiState.isLoading
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.post_image_icon),
                            contentDescription = "Attach image",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            // Start

            // Button which creates dropdown menu
            Button(onClick = { postTypeExpanded.value = true }) {
                Text("New " + postTypeOptions[postTypeSelectedOption.intValue] + " ↓")
            }
            // Dropdown menu which responds to button click
            DropdownMenu(
                expanded = postTypeExpanded.value,
                onDismissRequest = { postTypeExpanded.value = false }
            ) {
                // Create dropdown menu items for each option
                postTypeOptions.forEachIndexed { index, option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            postTypeSelectedOption.intValue = index
                            viewModel.onUiAction(
                                CreatePostUiAction.UpdatePostType(
                                    postTypeOptions[postTypeSelectedOption.intValue].lowercase()
                                )
                            )
                            postTypeExpanded.value = false
                        }
                    )
                }

            }
            OutlinedTextField(
                value = uiState.postContent,
                onValueChange = { newText ->
                    if (newText.length <= MAX_POST_LENGTH) {
                        viewModel.onUiAction(
                            CreatePostUiAction.UpdatePostContent(newText)
                        )
                    }
                },
                placeholder = {
                    Text(
                        if (postTypeSelectedOption.intValue == 2) "Ask a question..."
                        else "What's on your mind?"
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                )
            )
            // Only appears if post type is event
            if (postTypeSelectedOption.intValue == 1) {
                TimeScreen(onUiAction = viewModel::onUiAction)

                if (
                    !uiState.eventStartDateTime.isNullOrBlank() &&
                    !uiState.eventEndDateTime.isNullOrBlank()
                ) {
                    eventDatesError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            // Only appears if post type is poll
            if (postTypeSelectedOption.intValue == 2) {
                PollOptionFields(
                    options = uiState.pollOptions,
                    onUiAction = viewModel::onUiAction,
                )
            }

            uiState.imageUri?.let { uri ->
                Box(modifier = Modifier.padding(top = 8.dp)) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Selected image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    IconButton(
                        onClick = { viewModel.onUiAction(CreatePostUiAction.RemoveImage) },
                        enabled = !uiState.isLoading,
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Text("✕", color = Color.White)
                    }
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = uiState.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = "${uiState.postContent.length} / $MAX_POST_LENGTH",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.postContent.length >= MAX_POST_LENGTH) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun CreatePostScreenPreview() {
    CreatePostScreen(
        onPostSuccess = {},
        onBackClick = {}
    )
}

// Function to show buttons to pick event start and end times
@Composable
fun TimeScreen(
    onUiAction: (CreatePostUiAction) -> Unit,
    ) {
    // State variables to hold selected date and time and to show/hide the pickers
    val showStartDateTimeSelector = remember { mutableStateOf(false) }
    val selectedStartDateTime = remember { mutableStateOf("Select Start Date & Time") }
    val startDateTime = remember { mutableStateOf(null as String?) }
    val showEndDateTimeSelector = remember { mutableStateOf(false) }
    val selectedEndDateTime = remember { mutableStateOf("Select End Date & Time") }
    val endDateTime = remember { mutableStateOf(null as String?) }

    // Display buttons to pick start and end times
    Column {
        Button(onClick = { showStartDateTimeSelector.value = true }) {
            Text(text = selectedStartDateTime.value)
        }
        Button(onClick = { showEndDateTimeSelector.value = true }) {
            Text(text = selectedEndDateTime.value)
        }
    }

    // Show the date and time pickers for the start date time
    if (showStartDateTimeSelector.value) {
        DateTimeSelector(
            onDismiss = { showStartDateTimeSelector.value = false },
            onDateTimeSelected = { timeStamp ->
                startDateTime.value = timeStamp
                onUiAction(CreatePostUiAction.UpdatePostEventStartDateTime(timeStamp))
                selectedStartDateTime.value = "Start: ${timestampToText(startDateTime.value)}"
                showStartDateTimeSelector.value = false
            }
        )
    }

    // Show the date and time pickers for the end date time
    if (showEndDateTimeSelector.value) {
        DateTimeSelector(
            onDismiss = { showEndDateTimeSelector.value = false },
            onDateTimeSelected = { timeStamp ->
                endDateTime.value = timeStamp
                onUiAction(CreatePostUiAction.UpdatePostEventEndDateTime(timeStamp))
                selectedEndDateTime.value = "End: ${timestampToText(endDateTime.value)}"
                showEndDateTimeSelector.value = false
            }
        )
    }
}

// Function to show a date and time picker
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeSelector(
    onDismiss: () -> Unit,
    onDateTimeSelected: (String) -> Unit
) {
    // Get the current time for the time picker
    val currentTime = Calendar.getInstance()

    // State variables to show/hide the date and time pickers
    val showDatePicker = remember { mutableStateOf(true) }
    val showTimePicker = remember { mutableStateOf(false) }

    // Initialize the date and time pickers
    val datePickerState = rememberDatePickerState()
    val timePickerState = rememberTimePickerState(
        initialHour = currentTime.get(Calendar.HOUR_OF_DAY),
        initialMinute = currentTime.get(Calendar.MINUTE)
    )

    // Conditionally show the date picker first
    if (showDatePicker.value) {
        // Show the date picker in a date picker dialog
        DatePickerDialog(
            // Hide date picker and return from date time selector
            onDismissRequest = {
                showDatePicker.value = false
                onDismiss()
            },
            // Hide date picker and proceed to time picker
            confirmButton = {
                TextButton(
                    enabled = datePickerState.selectedDateMillis != null,
                    onClick = {
                        showDatePicker.value = false
                        showTimePicker.value = true
                    }
                ) {
                    Text("Select Date")
                }
            }
        ) {
            // Display the date picker
            DatePicker(state = datePickerState)
        }
    }

    // Conditionally show the time picker
    if (showTimePicker.value) {
        // Show the time picker in a time picker dialog
        TimePickerDialog(
            // Hide time picker and return from date time selector
            onDismissRequest = {
                showTimePicker.value = false
                onDismiss()
            },
            // Hide time picker and return from date time selector with selected date and time
            confirmButton = {
                TextButton(onClick = {
                    showTimePicker.value = false
                    // If date is not null, assign date as dateMillis (in midnight UTC)
                    datePickerState.selectedDateMillis?.let { dateMillis ->
                        // Return selected date and time after combining them
                        onDateTimeSelected(
                            combineDateTime(dateMillis, timePickerState.hour, timePickerState.minute)
                        )
                    }
                }) { Text("Select Time") }
            },
            // Title required, leave it as null for default
            title = {  },
            // Display the time picker
        ) {TimePicker(state = timePickerState) }
    }
}

@Composable
private fun PollOptionFields(
    options: List<String>,
    onUiAction: (CreatePostUiAction) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, option ->
            val label = if (index < MIN_POLL_OPTIONS) {
                "Option ${index + 1}"
            } else {
                "Option ${index + 1} (optional)"
            }
            OutlinedTextField(
                value = option,
                onValueChange = { newText ->
                    onUiAction(CreatePostUiAction.UpdatePollOption(index, newText))
                },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
