package com.example.data.ai

import android.util.Log
import com.example.model.AiPlanResult
import com.example.model.DailyTask
import com.example.model.IslandAlert
import com.example.model.SuggestedTaskDraft
import com.example.model.TaskCategory
import com.example.model.TaskPriority
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class GeminiAssistantService {

    private val planSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Helpful, concise response in natural Indonesian addressing the user's request."
            ),
            "suggestedTasks" to Schema.array(
                description = "Optional actionable daily tasks proposed for the user (0 to 6 items).",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Concise task title under 80 chars"),
                        "notes" to Schema.string(description = "Brief actionable tip or step"),
                        "category" to Schema.enumeration(
                            values = TaskCategory.entries.map { it.name },
                            description = "Task category enum"
                        ),
                        "priority" to Schema.enumeration(
                            values = TaskPriority.entries.map { it.name },
                            description = "Task priority enum"
                        ),
                        "dueTimeLabel" to Schema.string(description = "Suggested time like 09:00 or Sore"),
                        "durationMinutes" to Schema.integer(description = "Estimated focus duration between 10 and 120")
                    )
                )
            )
        )
    )

    private val plannerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
            },
            systemInstruction = content {
                text(
                    "Kamu adalah Orbit AI, asisten produktivitas harian yang ramah, praktis, dan terintegrasi dengan Dynamic Island (musik fokus, timer Pomodoro, dan notifikasi). " +
                        "Selalu jawab dalam Bahasa Indonesia yang ringkas, hangat, dan langsung bisa dieksekusi. " +
                        "Jika pengguna meminta rencana hari, memecah pekerjaan, atau membuat tugas, isi array suggestedTasks dengan 1-5 tugas konkret beserta estimasi waktu realistis. " +
                        "Jika pengguna hanya bertanya atau berdiskusi ringan, beri reply yang membantu dan boleh mengosongkan suggestedTasks."
                )
            }
        )
    }

    private val streamModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    "Kamu adalah Orbit AI, asisten pribadi untuk manajemen tugas harian. " +
                        "Berikan ringkasan atau saran dalam Bahasa Indonesia yang sangat ringkas (maksimal 2-3 kalimat) tanpa format markdown berlebihan."
                )
            }
        )
    }

    suspend fun planOrChat(
        userPrompt: String,
        existingTasks: List<DailyTask>,
        recentAlerts: List<IslandAlert>
    ): Result<AiPlanResult> {
        return try {
            val activeTasksSummary = existingTasks.take(12).joinToString("\n") { task ->
                val state = if (task.completed) "Selesai" else "Belum"
                "- [$state] ${task.title} (${task.priority}, ${task.dueTimeLabel}, ${task.durationMinutes}m)"
            }.ifBlank { "Belum ada tugas tercatat." }

            val alertsSummary = recentAlerts.filter { !it.dismissed }.take(5).joinToString("\n") {
                "- [${it.sourceApp}] ${it.title}: ${it.summary}"
            }.ifBlank { "Tidak ada notifikasi aktif." }

            val composedPrompt = """
                Daftar tugas pengguna saat ini:
                $activeTasksSummary

                Notifikasi aktif di Dynamic Island:
                $alertsSummary

                Permintaan pengguna:
                $userPrompt
            """.trimIndent()

            val response = withTimeout(60_000L) {
                plannerModel.generateContent(composedPrompt)
            }
            val jsonText = response.text?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("Model mengembalikan respons kosong."))

            val json = JSONObject(jsonText)
            val reply = json.optString("reply", "Berikut saran jadwal untuk Anda.")
            val tasksArray = json.optJSONArray("suggestedTasks")
            val drafts = buildList {
                if (tasksArray != null) {
                    for (i in 0 until tasksArray.length()) {
                        val obj = tasksArray.optJSONObject(i) ?: continue
                        val title = obj.optString("title").trim().take(140)
                        if (title.isBlank()) continue
                        add(
                            SuggestedTaskDraft(
                                title = title,
                                notes = obj.optString("notes", "").trim().take(500),
                                category = TaskCategory.fromRaw(obj.optString("category")),
                                priority = TaskPriority.fromRaw(obj.optString("priority")),
                                dueTimeLabel = obj.optString("dueTimeLabel", "Hari ini").trim().take(40),
                                durationMinutes = obj.optLong("durationMinutes", 25L).coerceIn(5L, 480L)
                            )
                        )
                    }
                }
            }
            Result.success(AiPlanResult(replyText = reply, suggestedTasks = drafts))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI planning timed out", e)
            Result.failure(Exception("Permintaan ke Orbit AI melebihi batas waktu 60 detik. Silakan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI planning failed", e)
            Result.failure(e)
        }
    }

    fun streamDailyBriefing(
        tasks: List<DailyTask>,
        alerts: List<IslandAlert>
    ): Flow<String> = flow {
        val pending = tasks.filter { !it.completed }
        val contextText = buildString {
            appendLine("Tugas tersisa (${pending.size}):")
            pending.take(8).forEach {
                appendLine("- ${it.title} (prioritas ${it.parsedPriority.labelId}, jadwal ${it.dueTimeLabel}, ${it.durationMinutes} menit)")
            }
            val activeAlerts = alerts.filter { !it.dismissed }.take(4)
            if (activeAlerts.isNotEmpty()) {
                appendLine("Notifikasi aktif:")
                activeAlerts.forEach { appendLine("- ${it.sourceApp}: ${it.title}") }
            }
        }
        val prompt = "Buat briefing singkat pagi/harian berdasarkan daftar ini: tugas mana yang paling penting dikerjakan sekarang, dan rekomendasikan durasi fokus atau musik tenang yang cocok.\n$contextText"

        val accumulated = StringBuilder()
        withTimeout(60_000L) {
            streamModel.generateContentStream(prompt).collect { chunk ->
                val part = chunk.text.orEmpty()
                if (part.isNotEmpty()) {
                    accumulated.append(part)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("Briefing AI kosong.")
        }
    }

    suspend fun summarizeNotification(
        sourceApp: String,
        title: String,
        body: String
    ): Result<String> {
        return try {
            val prompt = "Ringkas notifikasi ini menjadi 1 kalimat tindakan singkat dalam Bahasa Indonesia.\nAplikasi: $sourceApp\nJudul: $title\nIsi: $body"
            val response = withTimeout(30_000L) {
                streamModel.generateContent(prompt)
            }
            val text = response.text?.trim()
            if (text.isNullOrBlank()) {
                Result.failure(IllegalStateException("Ringkasan kosong."))
            } else {
                Result.success(text)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Notification summary timed out", e)
            Result.failure(Exception("Ringkasan AI melebihi batas waktu."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Notification summary failed", e)
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "GeminiAssistant"
    }
}
