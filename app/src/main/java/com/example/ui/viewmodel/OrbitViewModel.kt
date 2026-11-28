package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiAssistantService
import com.example.data.repository.OrbitPreferences
import com.example.data.repository.OrbitRepository
import com.example.data.repository.PreferencesRepository
import com.example.media.MediaPlaybackCoordinator
import com.example.media.MediaPlaybackState
import com.example.model.AlertKind
import com.example.model.AssistantMessage
import com.example.model.DailyTask
import com.example.model.FocusTimerState
import com.example.model.IslandAlert
import com.example.model.IslandTab
import com.example.model.LiveSystemNotification
import com.example.model.MessageRole
import com.example.model.SuggestedTaskDraft
import com.example.model.TaskCategory
import com.example.model.TaskPriority
import com.example.model.UiState
import com.example.notifications.LiveNotificationBus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface OrbitUiEvent {
    data class PostSystemNotification(val title: String, val body: String) : OrbitUiEvent
    data class ShowMessage(val message: String) : OrbitUiEvent
}

sealed interface BriefingState {
    data object Idle : BriefingState
    data object Loading : BriefingState
    data class Streaming(val text: String) : BriefingState
    data class Success(val text: String) : BriefingState
    data class Error(val message: String) : BriefingState
}

class OrbitViewModel(
    private val repository: OrbitRepository,
    private val preferencesRepository: PreferencesRepository,
    private val aiService: GeminiAssistantService,
    private val currentUserId: String
) : ViewModel() {

    val tasksState: StateFlow<UiState<List<DailyTask>>> = repository.observeTasks(currentUserId)
        .map<List<DailyTask>, UiState<List<DailyTask>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing tasks", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat daftar tugas."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val alertsState: StateFlow<UiState<List<IslandAlert>>> = repository.observeAlerts(currentUserId)
        .map<List<IslandAlert>, UiState<List<IslandAlert>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing alerts", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat notifikasi."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val messagesState: StateFlow<UiState<List<AssistantMessage>>> = repository.observeMessages(currentUserId)
        .map<List<AssistantMessage>, UiState<List<AssistantMessage>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing messages", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat riwayat AI."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val preferences: StateFlow<OrbitPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = OrbitPreferences()
        )

    val mediaState: StateFlow<MediaPlaybackState> = MediaPlaybackCoordinator.state
    val liveNotifications: StateFlow<List<LiveSystemNotification>> = LiveNotificationBus.notifications

    private val _focusTimer = MutableStateFlow(FocusTimerState())
    val focusTimer: StateFlow<FocusTimerState> = _focusTimer.asStateFlow()

    private val _islandExpanded = MutableStateFlow(false)
    val islandExpanded: StateFlow<Boolean> = _islandExpanded.asStateFlow()

    private val _selectedIslandTab = MutableStateFlow(IslandTab.MUSIC)
    val selectedIslandTab: StateFlow<IslandTab> = _selectedIslandTab.asStateFlow()

    private val _islandBanner = MutableStateFlow<String?>(null)
    val islandBanner: StateFlow<String?> = _islandBanner.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _suggestedDrafts = MutableStateFlow<List<SuggestedTaskDraft>>(emptyList())
    val suggestedDrafts: StateFlow<List<SuggestedTaskDraft>> = _suggestedDrafts.asStateFlow()

    private val _briefingState = MutableStateFlow<BriefingState>(BriefingState.Idle)
    val briefingState: StateFlow<BriefingState> = _briefingState.asStateFlow()

    private val _events = MutableSharedFlow<OrbitUiEvent>()
    val events: SharedFlow<OrbitUiEvent> = _events.asSharedFlow()

    private var timerJob: Job? = null
    private var bannerJob: Job? = null

    fun toggleIslandExpanded() {
        _islandExpanded.update { !it }
    }

    fun expandIsland(tab: IslandTab) {
        _selectedIslandTab.value = tab
        _islandExpanded.value = true
    }

    fun collapseIsland() {
        _islandExpanded.value = false
    }

    fun selectIslandTab(tab: IslandTab) {
        _selectedIslandTab.value = tab
    }

    private fun showIslandPulse(text: String) {
        bannerJob?.cancel()
        _islandBanner.value = text
        bannerJob = viewModelScope.launch {
            delay(3600L)
            _islandBanner.value = null
        }
    }

    fun addTask(
        title: String,
        notes: String,
        category: TaskCategory,
        priority: TaskPriority,
        dueTimeLabel: String,
        durationMinutes: Long,
        aiSuggested: Boolean = false
    ) {
        viewModelScope.launch {
            val result = repository.addTask(
                userId = currentUserId,
                title = title,
                notes = notes,
                category = category,
                priority = priority,
                dueTimeLabel = dueTimeLabel,
                durationMinutes = durationMinutes,
                aiSuggested = aiSuggested
            )
            result.onSuccess {
                showIslandPulse("Tugas ditambahkan: $title")
                repository.addAlert(
                    userId = currentUserId,
                    sourceApp = if (aiSuggested) "Orbit AI" else "Pengingat",
                    title = title,
                    summary = "Dijadwalkan $dueTimeLabel • ${durationMinutes}m fokus",
                    kind = AlertKind.REMINDER
                )
            }.onFailure { err ->
                _events.emit(OrbitUiEvent.ShowMessage(err.localizedMessage ?: "Gagal menambah tugas."))
            }
        }
    }

    fun updateTask(
        taskId: String,
        title: String,
        notes: String,
        category: TaskCategory,
        priority: TaskPriority,
        dueTimeLabel: String,
        durationMinutes: Long
    ) {
        viewModelScope.launch {
            repository.updateTaskDetails(
                userId = currentUserId,
                taskId = taskId,
                title = title,
                notes = notes,
                category = category,
                priority = priority,
                dueTimeLabel = dueTimeLabel,
                durationMinutes = durationMinutes
            ).onSuccess {
                showIslandPulse("Tugas diperbarui")
            }.onFailure { err ->
                _events.emit(OrbitUiEvent.ShowMessage(err.localizedMessage ?: "Gagal memperbarui tugas."))
            }
        }
    }

    fun toggleTaskCompleted(task: DailyTask) {
        viewModelScope.launch {
            val nextState = !task.completed
            repository.toggleTaskCompleted(currentUserId, task.id, nextState)
                .onSuccess {
                    if (nextState) {
                        showIslandPulse("Selesai: ${task.title}")
                    }
                }
                .onFailure { err ->
                    _events.emit(OrbitUiEvent.ShowMessage(err.localizedMessage ?: "Gagal mengubah status tugas."))
                }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(currentUserId, taskId)
                .onFailure { err ->
                    _events.emit(OrbitUiEvent.ShowMessage(err.localizedMessage ?: "Gagal menghapus tugas."))
                }
        }
    }

    fun startFocusForTask(task: DailyTask) {
        val totalSec = (task.durationMinutes.coerceIn(5L, 120L) * 60L).toInt()
        _focusTimer.value = FocusTimerState(
            activeTaskId = task.id,
            activeTaskTitle = task.title,
            totalSeconds = totalSec,
            remainingSeconds = totalSec,
            isRunning = true
        )
        startFocusTicker()
        expandIsland(IslandTab.FOCUS)
        showIslandPulse("Fokus dimulai: ${task.title}")
    }

    fun startQuickFocus(minutes: Int = preferences.value.defaultFocusMinutes) {
        val totalSec = (minutes.coerceIn(5, 120) * 60)
        _focusTimer.value = FocusTimerState(
            activeTaskId = null,
            activeTaskTitle = "Sesi Fokus Bebas",
            totalSeconds = totalSec,
            remainingSeconds = totalSec,
            isRunning = true
        )
        startFocusTicker()
        showIslandPulse("Timer fokus ${minutes}m dimulai")
    }

    fun toggleFocusRunning() {
        val current = _focusTimer.value
        if (current.isRunning) {
            timerJob?.cancel()
            _focusTimer.update { it.copy(isRunning = false) }
        } else {
            if (current.remainingSeconds <= 0) {
                val resetSec = current.totalSeconds.coerceAtLeast(300)
                _focusTimer.update { it.copy(remainingSeconds = resetSec, isRunning = true) }
            } else {
                _focusTimer.update { it.copy(isRunning = true) }
            }
            startFocusTicker()
        }
    }

    fun resetFocusTimer() {
        timerJob?.cancel()
        val defaultSec = preferences.value.defaultFocusMinutes * 60
        _focusTimer.update {
            it.copy(
                totalSeconds = defaultSec,
                remainingSeconds = defaultSec,
                isRunning = false
            )
        }
    }

    fun addFiveMinutesToFocus() {
        _focusTimer.update {
            it.copy(
                totalSeconds = it.totalSeconds + 300,
                remainingSeconds = it.remainingSeconds + 300
            )
        }
    }

    private fun startFocusTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _focusTimer.value.isRunning) {
                delay(1000L)
                val current = _focusTimer.value
                if (current.remainingSeconds <= 1) {
                    _focusTimer.update { it.copy(remainingSeconds = 0, isRunning = false) }
                    onFocusTimerFinished(current)
                    break
                } else {
                    _focusTimer.update { it.copy(remainingSeconds = it.remainingSeconds - 1) }
                }
            }
        }
    }

    private suspend fun onFocusTimerFinished(finishedState: FocusTimerState) {
        val minutesLogged = (finishedState.totalSeconds / 60L).coerceAtLeast(1L)
        val taskId = finishedState.activeTaskId
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val task = tasks.firstOrNull { it.id == taskId }
        if (task != null) {
            repository.logTaskFocusMinutes(
                userId = currentUserId,
                taskId = task.id,
                newTotalMinutes = task.focusMinutesLogged + minutesLogged
            )
        }
        val title = "Sesi Fokus Selesai"
        val body = "${finishedState.activeTaskTitle ?: "Fokus"} (+$minutesLogged menit tercatat)"
        showIslandPulse(title)
        repository.addAlert(
            userId = currentUserId,
            sourceApp = "Timer Fokus",
            title = title,
            summary = body,
            kind = AlertKind.TIMER
        )
        _events.emit(OrbitUiEvent.PostSystemNotification(title, body))
    }

    fun sendAssistantPrompt(prompt: String, openIslandOnSuccess: Boolean = false) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _isAiBusy.value) return

        viewModelScope.launch {
            _isAiBusy.value = true
            _aiError.value = null
            showIslandPulse("Orbit AI sedang berpikir...")

            repository.addMessage(currentUserId, MessageRole.USER, clean)

            val currentTasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
            val currentAlerts = (alertsState.value as? UiState.Success)?.data.orEmpty()

            val aiResult = aiService.planOrChat(clean, currentTasks, currentAlerts)
            aiResult.onSuccess { plan ->
                _suggestedDrafts.value = plan.suggestedTasks
                repository.addMessage(
                    userId = currentUserId,
                    role = MessageRole.ASSISTANT,
                    content = plan.replyText,
                    suggestedCount = plan.suggestedTasks.size.toLong()
                )
                showIslandPulse("Orbit AI membalas")
                if (openIslandOnSuccess && plan.suggestedTasks.isNotEmpty()) {
                    _events.emit(
                        OrbitUiEvent.ShowMessage("${plan.suggestedTasks.size} saran tugas siap ditambahkan.")
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal menghubungi Gemini AI."
                _aiError.value = msg
                _events.emit(OrbitUiEvent.ShowMessage(msg))
            }
            _isAiBusy.value = false
        }
    }

    fun acceptSuggestedTask(draft: SuggestedTaskDraft) {
        addTask(
            title = draft.title,
            notes = draft.notes,
            category = draft.category,
            priority = draft.priority,
            dueTimeLabel = draft.dueTimeLabel,
            durationMinutes = draft.durationMinutes,
            aiSuggested = true
        )
        _suggestedDrafts.update { list -> list.filterNot { it == draft } }
    }

    fun acceptAllSuggestedTasks() {
        val drafts = _suggestedDrafts.value
        if (drafts.isEmpty()) return
        viewModelScope.launch {
            drafts.forEach { draft ->
                repository.addTask(
                    userId = currentUserId,
                    title = draft.title,
                    notes = draft.notes,
                    category = draft.category,
                    priority = draft.priority,
                    dueTimeLabel = draft.dueTimeLabel,
                    durationMinutes = draft.durationMinutes,
                    aiSuggested = true
                )
            }
            _suggestedDrafts.value = emptyList()
            showIslandPulse("${drafts.size} tugas AI ditambahkan")
        }
    }

    fun generateDailyBriefing() {
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val alerts = (alertsState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _briefingState.value = BriefingState.Loading
            var finalText = ""
            try {
                aiService.streamDailyBriefing(tasks, alerts).collect { partial ->
                    finalText = partial
                    _briefingState.value = BriefingState.Streaming(partial)
                }
                if (finalText.isNotBlank()) {
                    _briefingState.value = BriefingState.Success(finalText)
                    repository.addAlert(
                        userId = currentUserId,
                        sourceApp = "Orbit AI",
                        title = "Briefing Harian Siap",
                        summary = finalText.take(380),
                        kind = AlertKind.AI_BRIEF
                    )
                    showIslandPulse("Briefing AI diperbarui")
                } else {
                    _briefingState.value = BriefingState.Error("Briefing AI kosong.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Briefing stream failed", e)
                _briefingState.value = BriefingState.Error(
                    e.localizedMessage ?: "Gagal membuat briefing AI."
                )
            }
        }
    }

    fun summarizeSystemNotification(item: LiveSystemNotification) {
        viewModelScope.launch {
            showIslandPulse("Meringkas notifikasi ${item.appName}...")
            aiService.summarizeNotification(item.appName, item.title, item.text)
                .onSuccess { summary ->
                    LiveNotificationBus.updateAiSummary(item.key, summary)
                    repository.addAlert(
                        userId = currentUserId,
                        sourceApp = item.appName,
                        title = item.title.take(120),
                        summary = summary.take(400),
                        kind = AlertKind.MESSAGE
                    )
                }
                .onFailure { err ->
                    _events.emit(OrbitUiEvent.ShowMessage(err.localizedMessage ?: "Gagal meringkas notifikasi."))
                }
        }
    }

    fun convertNotificationToTask(title: String, notes: String) {
        addTask(
            title = title.ifBlank { "Tindak lanjut notifikasi" }.take(140),
            notes = notes.take(500),
            category = TaskCategory.WORK,
            priority = TaskPriority.MEDIUM,
            dueTimeLabel = "Hari ini",
            durationMinutes = 20L,
            aiSuggested = true
        )
    }

    fun dismissAlert(alertId: String) {
        viewModelScope.launch {
            repository.dismissAlert(currentUserId, alertId, true)
        }
    }

    fun sendSmartReminderTest() {
        val pendingTasks = (tasksState.value as? UiState.Success)?.data?.filter { !it.completed }.orEmpty()
        val target = pendingTasks.firstOrNull()
        val title = target?.let { "Pengingat: ${it.title}" } ?: "Pengingat Pintar Orbit AI"
        val body = target?.let {
            "Prioritas ${it.parsedPriority.labelId} • Jadwal ${it.dueTimeLabel} (${it.durationMinutes}m)"
        } ?: "Saatnya cek daftar tugas dan nyalakan musik fokus di Dynamic Island."

        viewModelScope.launch {
            repository.addAlert(
                userId = currentUserId,
                sourceApp = "Pengingat",
                title = title,
                summary = body,
                kind = AlertKind.REMINDER
            )
            showIslandPulse(title)
            if (preferences.value.autoExpandOnAlert) {
                expandIsland(IslandTab.NOTIFICATIONS)
            }
            _events.emit(OrbitUiEvent.PostSystemNotification(title, body))
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            repository.clearMessages(currentUserId)
            _suggestedDrafts.value = emptyList()
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDarkTheme(enabled) }
    }

    fun setAutoExpandOnAlert(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoExpandOnAlert(enabled) }
    }

    fun setDefaultFocusMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setDefaultFocusMinutes(minutes)
            if (!_focusTimer.value.isRunning && _focusTimer.value.activeTaskId == null) {
                _focusTimer.update {
                    it.copy(totalSeconds = minutes * 60, remainingSeconds = minutes * 60)
                }
            }
        }
    }

    private companion object {
        const val TAG = "OrbitVM"
    }
}
