package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.DailyTask
import com.example.model.UiState
import com.example.notifications.OrbitNotificationHelper
import com.example.ui.auth.signOut
import com.example.ui.components.DynamicIslandCapsule
import com.example.ui.theme.OrbitCyan
import com.example.ui.viewmodel.OrbitUiEvent
import com.example.ui.viewmodel.OrbitViewModel
import com.example.ui.viewmodel.TaskViewModel

enum class MainNavTab {
    TASKS,
    ASSISTANT,
    HUB
}

@Composable
fun MainScreen(
    viewModel: OrbitViewModel,
    taskViewModel: TaskViewModel,
    userEmail: String?,
    userName: String?,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val tasksState by taskViewModel.tasksState.collectAsStateWithLifecycle()
    val alertsState by viewModel.alertsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val liveNotifications by viewModel.liveNotifications.collectAsStateWithLifecycle()
    val focusTimer by viewModel.focusTimer.collectAsStateWithLifecycle()
    val islandExpanded by viewModel.islandExpanded.collectAsStateWithLifecycle()
    val selectedIslandTab by viewModel.selectedIslandTab.collectAsStateWithLifecycle()
    val islandBanner by viewModel.islandBanner.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val suggestedDrafts by viewModel.suggestedDrafts.collectAsStateWithLifecycle()
    val briefingState by viewModel.briefingState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainNavTab.TASKS) }
    var showTaskEditor by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<DailyTask?>(null) }

    LaunchedEffect(taskViewModel) {
        taskViewModel.taskEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is OrbitUiEvent.PostSystemNotification -> {
                    OrbitNotificationHelper.postReminderNotification(
                        context = context,
                        title = event.title,
                        body = event.body
                    )
                }
                is OrbitUiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    BackHandler(enabled = islandExpanded) {
        viewModel.collapseIsland()
    }
    BackHandler(enabled = !islandExpanded && currentTab != MainNavTab.TASKS) {
        currentTab = MainNavTab.TASKS
    }

    val activeAlerts = remember(alertsState) {
        (alertsState as? UiState.Success)?.data?.filter { !it.dismissed }.orEmpty()
    }
    val pendingTaskCount = remember(tasksState) {
        (tasksState as? UiState.Success)?.data?.count { !it.completed } ?: 0
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            floatingActionButton = {
                if (currentTab == MainNavTab.TASKS) {
                    FloatingActionButton(
                        onClick = {
                            editingTask = null
                            showTaskEditor = true
                        },
                        shape = CircleShape,
                        containerColor = OrbitCyan,
                        contentColor = Color(0xFF001E2E),
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .testTag("add_task_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.add_task)
                        )
                    }
                }
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        NavigationBarItem(
                            selected = currentTab == MainNavTab.TASKS,
                            onClick = { currentTab = MainNavTab.TASKS },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == MainNavTab.TASKS) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                                    contentDescription = stringResource(R.string.nav_tasks)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_tasks)) },
                            modifier = Modifier.testTag("nav_tasks")
                        )
                        NavigationBarItem(
                            selected = currentTab == MainNavTab.ASSISTANT,
                            onClick = { currentTab = MainNavTab.ASSISTANT },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == MainNavTab.ASSISTANT) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome,
                                    contentDescription = stringResource(R.string.nav_assistant)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_assistant)) },
                            modifier = Modifier.testTag("nav_assistant")
                        )
                        NavigationBarItem(
                            selected = currentTab == MainNavTab.HUB,
                            onClick = { currentTab = MainNavTab.HUB },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == MainNavTab.HUB) Icons.Rounded.GraphicEq else Icons.Outlined.GraphicEq,
                                    contentDescription = stringResource(R.string.nav_hub)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_hub)) },
                            modifier = Modifier.testTag("nav_hub")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (isWideScreen) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                        ) {
                            NavigationRailItem(
                                selected = currentTab == MainNavTab.TASKS,
                                onClick = { currentTab = MainNavTab.TASKS },
                                icon = {
                                    Icon(
                                        imageVector = if (currentTab == MainNavTab.TASKS) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                                        contentDescription = stringResource(R.string.nav_tasks)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_tasks)) }
                            )
                            NavigationRailItem(
                                selected = currentTab == MainNavTab.ASSISTANT,
                                onClick = { currentTab = MainNavTab.ASSISTANT },
                                icon = {
                                    Icon(
                                        imageVector = if (currentTab == MainNavTab.ASSISTANT) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome,
                                        contentDescription = stringResource(R.string.nav_assistant)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_assistant)) }
                            )
                            NavigationRailItem(
                                selected = currentTab == MainNavTab.HUB,
                                onClick = { currentTab = MainNavTab.HUB },
                                icon = {
                                    Icon(
                                        imageVector = if (currentTab == MainNavTab.HUB) Icons.Rounded.GraphicEq else Icons.Outlined.GraphicEq,
                                        contentDescription = stringResource(R.string.nav_hub)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_hub)) }
                            )
                        }
                    }

                    // Main Content Area with top offset for floating Dynamic Island
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .padding(top = 74.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val contentModifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)

                        when (currentTab) {
                            MainNavTab.TASKS -> TasksScreen(
                                tasksState = tasksState,
                                briefingState = briefingState,
                                onGenerateBriefing = viewModel::generateDailyBriefing,
                                onToggleComplete = taskViewModel::toggleTaskCompletion,
                                onStartFocus = viewModel::startFocusForTask,
                                onEditTask = { task ->
                                    editingTask = task
                                    showTaskEditor = true
                                },
                                onDeleteTask = taskViewModel::deleteTask,
                                onOpenCreateTask = {
                                    editingTask = null
                                    showTaskEditor = true
                                },
                                onOpenAssistant = { currentTab = MainNavTab.ASSISTANT },
                                modifier = contentModifier
                            )
                            MainNavTab.ASSISTANT -> AssistantScreen(
                                messagesState = messagesState,
                                suggestedDrafts = suggestedDrafts,
                                isAiBusy = isAiBusy,
                                aiError = aiError,
                                onSendPrompt = { viewModel.sendAssistantPrompt(it) },
                                onAcceptDraft = viewModel::acceptSuggestedTask,
                                onAcceptAllDrafts = viewModel::acceptAllSuggestedTasks,
                                onClearHistory = viewModel::clearChatHistory,
                                modifier = contentModifier
                            )
                            MainNavTab.HUB -> HubScreen(
                                userEmail = userEmail,
                                userName = userName,
                                mediaState = mediaState,
                                preferences = preferences,
                                onOpenIslandTab = { tab -> viewModel.expandIsland(tab) },
                                onSendTestNotification = viewModel::sendSmartReminderTest,
                                onStartQuickFocus = viewModel::startQuickFocus,
                                onToggleDarkTheme = viewModel::setDarkTheme,
                                onToggleAutoExpand = viewModel::setAutoExpandOnAlert,
                                onSetDefaultFocusMinutes = viewModel::setDefaultFocusMinutes,
                                onSignOut = {
                                    signOut(credentialManager, scope, onSignOutComplete = onSignedOut)
                                },
                                modifier = contentModifier
                            )
                        }
                    }
                }

                // Scrim behind expanded Dynamic Island
                if (islandExpanded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { viewModel.collapseIsland() }
                    )
                }

                // Floating Dynamic Island anchored below status bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    DynamicIslandCapsule(
                        expanded = islandExpanded,
                        selectedTab = selectedIslandTab,
                        mediaState = mediaState,
                        focusTimer = focusTimer,
                        activeAlerts = activeAlerts,
                        liveNotifications = liveNotifications,
                        bannerText = islandBanner,
                        pendingTaskCount = pendingTaskCount,
                        isAiBusy = isAiBusy,
                        onToggleExpanded = viewModel::toggleIslandExpanded,
                        onSelectTab = viewModel::selectIslandTab,
                        onToggleFocus = viewModel::toggleFocusRunning,
                        onResetFocus = viewModel::resetFocusTimer,
                        onAddFiveMinutes = viewModel::addFiveMinutesToFocus,
                        onQuickAiSend = { prompt ->
                            viewModel.sendAssistantPrompt(prompt, openIslandOnSuccess = true)
                            currentTab = MainNavTab.ASSISTANT
                        },
                        onSummarizeLiveNotif = viewModel::summarizeSystemNotification,
                        onConvertNotifToTask = viewModel::convertNotificationToTask,
                        onDismissAlert = viewModel::dismissAlert
                    )
                }
            }
        }
    }

    if (showTaskEditor) {
        TaskEditorBottomSheet(
            editingTask = editingTask,
            onDismiss = { showTaskEditor = false },
            onSave = { title, notes, category, priority, dueTime, duration ->
                val target = editingTask
                if (target == null) {
                    taskViewModel.createTask(
                        title = title,
                        dueTime = dueTime,
                        completed = false,
                        notes = notes,
                        category = category,
                        priority = priority,
                        durationMinutes = duration
                    )
                } else {
                    taskViewModel.updateTask(
                        taskId = target.id,
                        title = title,
                        dueTime = dueTime,
                        completed = target.completed,
                        notes = notes,
                        category = category,
                        priority = priority,
                        durationMinutes = duration
                    )
                }
                showTaskEditor = false
            }
        )
    }
}
