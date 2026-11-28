package com.example.model

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TaskCategory(val labelId: String) {
    WORK("Kerja"),
    PERSONAL("Pribadi"),
    HEALTH("Kesehatan"),
    STUDY("Belajar"),
    ERRAND("Rutinitas");

    companion object {
        fun fromRaw(raw: String?): TaskCategory =
            entries.firstOrNull { it.name == raw } ?: WORK
    }
}

enum class TaskPriority(val labelId: String, val sortOrder: Int) {
    HIGH("Tinggi", 0),
    MEDIUM("Sedang", 1),
    LOW("Rendah", 2);

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class AlertKind(val labelId: String) {
    REMINDER("Pengingat"),
    MUSIC("Musik"),
    MESSAGE("Pesan"),
    AI_BRIEF("AI Brief"),
    TIMER("Fokus");

    companion object {
        fun fromRaw(raw: String?): AlertKind =
            entries.firstOrNull { it.name == raw } ?: REMINDER
    }
}

enum class MessageRole {
    USER,
    ASSISTANT;

    companion object {
        fun fromRaw(raw: String?): MessageRole =
            entries.firstOrNull { it.name == raw } ?: ASSISTANT
    }
}

@Keep
@IgnoreExtraProperties
data class DailyTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String = "",
    val category: String = TaskCategory.WORK.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val dueTimeLabel: String = "Hari ini",
    val durationMinutes: Long = 25L,
    val focusMinutesLogged: Long = 0L,
    val completed: Boolean = false,
    val aiSuggested: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCategory: TaskCategory get() = TaskCategory.fromRaw(category)
    val parsedPriority: TaskPriority get() = TaskPriority.fromRaw(priority)
}

@Keep
@IgnoreExtraProperties
data class IslandAlert(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceApp: String = "Orbit AI",
    val title: String = "",
    val summary: String = "",
    val kind: String = AlertKind.REMINDER.name,
    val dismissed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedKind: AlertKind get() = AlertKind.fromRaw(kind)
}

@Keep
@IgnoreExtraProperties
data class AssistantMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = MessageRole.ASSISTANT.name,
    val content: String = "",
    val suggestedCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: MessageRole get() = MessageRole.fromRaw(role)
}

data class SuggestedTaskDraft(
    val title: String,
    val notes: String,
    val category: TaskCategory,
    val priority: TaskPriority,
    val dueTimeLabel: String,
    val durationMinutes: Long
)

data class AiPlanResult(
    val replyText: String,
    val suggestedTasks: List<SuggestedTaskDraft>
)

enum class AmbientSoundType {
    ORBIT_LOFI,
    BINAURAL_ALPHA,
    NIGHT_RAIN
}

data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val bpmLabel: String,
    val durationSeconds: Int,
    @DrawableRes val coverRes: Int,
    val soundType: AmbientSoundType
) {
    companion object {
        val BuiltInCatalog: List<MusicTrack> = listOf(
            MusicTrack(
                id = "orbit_lofi",
                title = "Deep Orbit Pad",
                artist = "Orbit Synth Lab",
                bpmLabel = "72 BPM • Lo-Fi",
                durationSeconds = 240,
                coverRes = R.drawable.img_music_cover_orbit,
                soundType = AmbientSoundType.ORBIT_LOFI
            ),
            MusicTrack(
                id = "binaural_alpha",
                title = "Alpha Focus 10Hz",
                artist = "NeuroWave Studio",
                bpmLabel = "Binaural • Fokus",
                durationSeconds = 300,
                coverRes = R.drawable.img_assistant_orb,
                soundType = AmbientSoundType.BINAURAL_ALPHA
            ),
            MusicTrack(
                id = "night_rain",
                title = "Hujan Malam Tenang",
                artist = "Ambient Soundscape",
                bpmLabel = "432Hz • Ambient",
                durationSeconds = 360,
                coverRes = R.drawable.img_music_cover_rain,
                soundType = AmbientSoundType.NIGHT_RAIN
            )
        )
    }
}

data class LiveSystemNotification(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestampMs: Long,
    val aiSummary: String? = null
)

enum class IslandTab(val title: String) {
    MUSIC("Musik"),
    NOTIFICATIONS("Notifikasi"),
    FOCUS("Fokus"),
    QUICK_AI("AI Cepat")
}

data class FocusTimerState(
    val activeTaskId: String? = null,
    val activeTaskTitle: String? = null,
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
