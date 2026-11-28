package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.repository.OrbitRepository
import com.example.model.AlertKind
import com.example.model.DailyTask
import com.example.model.TaskCategory
import com.example.model.TaskPriority
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.launch

sealed interface TaskMutationState {
    data object Idle : TaskMutationState
    data object Saving : TaskMutationState
    data class Success(val message: String) : TaskMutationState
    data class Error(val message: String) : TaskMutationState
}

/**
 * Dedicated ViewModel managing Firestore CRUD operations for authenticated user tasks
 * (title, due time, completion status, and optional task metadata).
 */
class TaskViewModel(
    private val repository: OrbitRepository,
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
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _selectedTask = MutableStateFlow<DailyTask?>(null)
    val selectedTask: StateFlow<DailyTask?> = _selectedTask.asStateFlow()

    private val _mutationState = MutableStateFlow<TaskMutationState>(TaskMutationState.Idle)
    val mutationState: StateFlow<TaskMutationState> = _mutationState.asStateFlow()

    private val _taskEvents = MutableSharedFlow<String>()
    val taskEvents: SharedFlow<String> = _taskEvents.asSharedFlow()

    /**
     * Reads a single task document from Firestore by [taskId].
     */
    fun loadTask(taskId: String) {
        if (taskId.isBlank()) return
        viewModelScope.launch {
            repository.getTask(currentUserId, taskId)
                .onSuccess { task -> _selectedTask.value = task }
                .onFailure { err ->
                    val message = err.localizedMessage ?: "Gagal membaca detail tugas."
                    _mutationState.value = TaskMutationState.Error(message)
                    _taskEvents.emit(message)
                }
        }
    }

    /**
     * Creates a new task in Firestore under users/{currentUserId}/tasks.
     */
    fun createTask(
        title: String,
        dueTime: String = "Hari ini",
        completed: Boolean = false,
        notes: String = "",
        category: TaskCategory = TaskCategory.WORK,
        priority: TaskPriority = TaskPriority.MEDIUM,
        durationMinutes: Long = 25L,
        aiSuggested: Boolean = false
    ) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            _mutationState.value = TaskMutationState.Error("Judul tugas tidak boleh kosong.")
            return
        }
        viewModelScope.launch {
            _mutationState.value = TaskMutationState.Saving
            val result = repository.addTask(
                userId = currentUserId,
                title = trimmedTitle,
                notes = notes,
                category = category,
                priority = priority,
                dueTimeLabel = dueTime,
                durationMinutes = durationMinutes,
                completed = completed,
                aiSuggested = aiSuggested
            )
            result.onSuccess {
                _mutationState.value = TaskMutationState.Success("Tugas ditambahkan: $trimmedTitle")
                repository.addAlert(
                    userId = currentUserId,
                    sourceApp = if (aiSuggested) "Orbit AI" else "Pengingat",
                    title = trimmedTitle,
                    summary = "Dijadwalkan ${dueTime.ifBlank { "Hari ini" }} • ${durationMinutes.coerceIn(5L, 480L)}m fokus",
                    kind = AlertKind.REMINDER
                )
            }.onFailure { err ->
                val message = err.localizedMessage ?: "Gagal menambah tugas."
                _mutationState.value = TaskMutationState.Error(message)
                _taskEvents.emit(message)
            }
        }
    }

    /**
     * Updates an existing task's title, due time, completion status, and metadata in Firestore.
     */
    fun updateTask(
        taskId: String,
        title: String,
        dueTime: String,
        completed: Boolean? = null,
        notes: String = "",
        category: TaskCategory = TaskCategory.WORK,
        priority: TaskPriority = TaskPriority.MEDIUM,
        durationMinutes: Long = 25L
    ) {
        val trimmedTitle = title.trim()
        if (taskId.isBlank() || trimmedTitle.isEmpty()) {
            _mutationState.value = TaskMutationState.Error("ID atau judul tugas tidak valid.")
            return
        }
        viewModelScope.launch {
            _mutationState.value = TaskMutationState.Saving
            repository.updateTaskDetails(
                userId = currentUserId,
                taskId = taskId,
                title = trimmedTitle,
                notes = notes,
                category = category,
                priority = priority,
                dueTimeLabel = dueTime,
                durationMinutes = durationMinutes,
                completed = completed
            ).onSuccess {
                _mutationState.value = TaskMutationState.Success("Tugas diperbarui")
            }.onFailure { err ->
                val message = err.localizedMessage ?: "Gagal memperbarui tugas."
                _mutationState.value = TaskMutationState.Error(message)
                _taskEvents.emit(message)
            }
        }
    }

    /**
     * Toggles the completion status of [task] in Firestore.
     */
    fun toggleTaskCompletion(task: DailyTask) {
        setTaskCompleted(task.id, !task.completed, task.title)
    }

    /**
     * Explicitly sets the completion status of a task document in Firestore.
     */
    fun setTaskCompleted(taskId: String, completed: Boolean, taskTitle: String = "") {
        if (taskId.isBlank()) return
        viewModelScope.launch {
            repository.toggleTaskCompleted(currentUserId, taskId, completed)
                .onSuccess {
                    if (completed && taskTitle.isNotBlank()) {
                        _mutationState.value = TaskMutationState.Success("Selesai: $taskTitle")
                    }
                }
                .onFailure { err ->
                    val message = err.localizedMessage ?: "Gagal mengubah status tugas."
                    _mutationState.value = TaskMutationState.Error(message)
                    _taskEvents.emit(message)
                }
        }
    }

    /**
     * Deletes a task document from Firestore.
     */
    fun deleteTask(taskId: String) {
        if (taskId.isBlank()) return
        viewModelScope.launch {
            repository.deleteTask(currentUserId, taskId)
                .onSuccess {
                    if (_selectedTask.value?.id == taskId) {
                        _selectedTask.value = null
                    }
                    _mutationState.value = TaskMutationState.Success("Tugas dihapus")
                }
                .onFailure { err ->
                    val message = err.localizedMessage ?: "Gagal menghapus tugas."
                    _mutationState.value = TaskMutationState.Error(message)
                    _taskEvents.emit(message)
                }
        }
    }

    fun clearMutationState() {
        _mutationState.value = TaskMutationState.Idle
    }

    companion object {
        private const val TAG = "TaskVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun provideFactory(currentUserId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                TaskViewModel(
                    repository = OrbitRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    }
}
