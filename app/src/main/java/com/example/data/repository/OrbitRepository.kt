package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.model.AlertKind
import com.example.model.AssistantMessage
import com.example.model.DailyTask
import com.example.model.IslandAlert
import com.example.model.MessageRole
import com.example.model.TaskCategory
import com.example.model.TaskPriority
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class OrbitRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    fun observeTasks(userId: String): Flow<List<DailyTask>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/tasks"
        emitAll(
            db.collection("users").document(userId).collection("tasks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DailyTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<DailyTask> { it.completed }
                            .thenBy { it.parsedPriority.sortOrder }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAlerts(userId: String): Flow<List<IslandAlert>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/island_alerts"
        emitAll(
            db.collection("users").document(userId).collection("island_alerts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        IslandAlert::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(userId: String): Flow<List<AssistantMessage>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/assistant_messages"
        emitAll(
            db.collection("users").document(userId).collection("assistant_messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AssistantMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getTask(userId: String, taskId: String): Result<DailyTask?> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; pembacaan dibatalkan." }
            require(taskId.isNotBlank()) { "Task ID tidak valid." }
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            val task = snapshot.toObject(
                DailyTask::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(task)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun addTask(
        userId: String,
        title: String,
        notes: String = "",
        category: TaskCategory = TaskCategory.WORK,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueTimeLabel: String = "Hari ini",
        durationMinutes: Long = 25L,
        completed: Boolean = false,
        aiSuggested: Boolean = false
    ): Result<Unit> {
        var docPath = "users/$userId/tasks"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; penulisan dibatalkan." }
            val cleanTitle = title.trim().take(140)
            require(cleanTitle.isNotEmpty()) { "Judul tugas tidak boleh kosong." }
            val cleanNotes = notes.trim().take(500)
            val cleanDue = dueTimeLabel.trim().ifEmpty { "Hari ini" }.take(40)
            val clampedDuration = durationMinutes.coerceIn(5L, 480L)

            val docRef = db.collection("users").document(uid).collection("tasks").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "notes" to cleanNotes,
                "category" to category.name,
                "priority" to priority.name,
                "dueTimeLabel" to cleanDue,
                "durationMinutes" to clampedDuration,
                "focusMinutesLogged" to 0L,
                "completed" to completed,
                "aiSuggested" to aiSuggested,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(userId: String, taskId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; pembaruan dibatalkan." }
            require(taskId.isNotBlank()) { "Task ID tidak valid." }
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTaskDetails(
        userId: String,
        taskId: String,
        title: String,
        notes: String = "",
        category: TaskCategory = TaskCategory.WORK,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueTimeLabel: String = "Hari ini",
        durationMinutes: Long = 25L,
        completed: Boolean? = null
    ): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; pembaruan dibatalkan." }
            require(taskId.isNotBlank()) { "Task ID tidak valid." }
            val cleanTitle = title.trim().take(140)
            require(cleanTitle.isNotEmpty()) { "Judul tugas tidak boleh kosong." }
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            val updates = buildMap<String, Any> {
                put("title", cleanTitle)
                put("notes", notes.trim().take(500))
                put("category", category.name)
                put("priority", priority.name)
                put("dueTimeLabel", dueTimeLabel.trim().ifEmpty { "Hari ini" }.take(40))
                put("durationMinutes", durationMinutes.coerceIn(5L, 480L))
                if (completed != null) {
                    put("completed", completed)
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logTaskFocusMinutes(
        userId: String,
        taskId: String,
        newTotalMinutes: Long
    ): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; pembaruan dibatalkan." }
            require(taskId.isNotBlank()) { "Task ID tidak valid." }
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "focusMinutesLogged" to newTotalMinutes.coerceIn(0L, 10000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; penghapusan dibatalkan." }
            require(taskId.isNotBlank()) { "Task ID tidak valid." }
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addAlert(
        userId: String,
        sourceApp: String,
        title: String,
        summary: String,
        kind: AlertKind
    ): Result<Unit> {
        var docPath = "users/$userId/island_alerts"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; penulisan alert dibatalkan." }
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Judul notifikasi tidak boleh kosong." }
            val docRef = db.collection("users").document(uid).collection("island_alerts").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "sourceApp" to sourceApp.trim().ifEmpty { "Orbit AI" }.take(50),
                    "title" to cleanTitle,
                    "summary" to summary.trim().take(400),
                    "kind" to kind.name,
                    "dismissed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun dismissAlert(userId: String, alertId: String, dismissed: Boolean = true): Result<Unit> {
        var docPath = "users/$userId/island_alerts/$alertId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah." }
            require(alertId.isNotBlank()) { "Alert ID tidak valid." }
            val docRef = db.collection("users").document(uid).collection("island_alerts").document(alertId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "dismissed" to dismissed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        userId: String,
        role: MessageRole,
        content: String,
        suggestedCount: Long = 0L
    ): Result<Unit> {
        var docPath = "users/$userId/assistant_messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah." }
            val cleanContent = content.trim().take(4000)
            require(cleanContent.isNotEmpty()) { "Pesan tidak boleh kosong." }
            val docRef = db.collection("users").document(uid).collection("assistant_messages").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "role" to role.name,
                    "content" to cleanContent,
                    "suggestedCount" to suggestedCount.coerceIn(0L, 20L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearMessages(userId: String): Result<Unit> {
        val path = "users/$userId/assistant_messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah." }
            val snapshot = db.collection("users").document(uid)
                .collection("assistant_messages").get().await()
            for (doc in snapshot.documents) {
                doc.reference.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
