package com.example.media

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import com.example.model.AmbientSoundType
import com.example.model.MusicTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

data class MediaPlaybackState(
    val currentTrack: MusicTrack = MusicTrack.BuiltInCatalog.first(),
    val isPlaying: Boolean = false,
    val elapsedSeconds: Int = 0,
    val audioLevel: Float = 0f
)

object MediaPlaybackCoordinator {
    private const val TAG = "OrbitMedia"
    private const val SAMPLE_RATE = 22050

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(MediaPlaybackState())
    val state: StateFlow<MediaPlaybackState> = _state.asStateFlow()

    private var audioJob: Job? = null
    private var progressJob: Job? = null

    fun playOrToggle(context: Context) {
        val currentlyPlaying = _state.value.isPlaying
        if (currentlyPlaying) {
            pause(context)
        } else {
            play(context, _state.value.currentTrack)
        }
    }

    fun play(context: Context, track: MusicTrack = _state.value.currentTrack) {
        val isNewTrack = track.id != _state.value.currentTrack.id
        _state.update {
            it.copy(
                currentTrack = track,
                isPlaying = true,
                elapsedSeconds = if (isNewTrack) 0 else it.elapsedSeconds
            )
        }
        startSynthesis(track.soundType)
        startProgressTicker()
        startOrUpdateService(context, OrbitMediaService.ACTION_START)
    }

    fun pause(context: Context) {
        _state.update { it.copy(isPlaying = false, audioLevel = 0f) }
        stopSynthesis()
        progressJob?.cancel()
        startOrUpdateService(context, OrbitMediaService.ACTION_PAUSE)
    }

    fun stop(context: Context) {
        _state.update { it.copy(isPlaying = false, elapsedSeconds = 0, audioLevel = 0f) }
        stopSynthesis()
        progressJob?.cancel()
        startOrUpdateService(context, OrbitMediaService.ACTION_STOP)
    }

    fun nextTrack(context: Context) {
        val catalog = MusicTrack.BuiltInCatalog
        val idx = catalog.indexOfFirst { it.id == _state.value.currentTrack.id }
        val next = catalog[(idx + 1) % catalog.size]
        play(context, next)
    }

    fun previousTrack(context: Context) {
        val catalog = MusicTrack.BuiltInCatalog
        val idx = catalog.indexOfFirst { it.id == _state.value.currentTrack.id }
        val prev = catalog[(idx - 1 + catalog.size) % catalog.size]
        play(context, prev)
    }

    fun seekToFraction(fraction: Float) {
        val track = _state.value.currentTrack
        val targetSec = (track.durationSeconds * fraction.coerceIn(0f, 1f)).toInt()
        _state.update { it.copy(elapsedSeconds = targetSec) }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && _state.value.isPlaying) {
                delay(1000L)
                _state.update { current ->
                    val nextSec = current.elapsedSeconds + 1
                    if (nextSec >= current.currentTrack.durationSeconds) {
                        current.copy(elapsedSeconds = 0)
                    } else {
                        current.copy(elapsedSeconds = nextSec)
                    }
                }
            }
        }
    }

    private fun startSynthesis(soundType: AmbientSoundType) {
        audioJob?.cancel()
        audioJob = scope.launch {
            val minBuffer = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuffer)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            runCatching { track?.play() }

            val chunkSize = 1024
            val buffer = ShortArray(chunkSize)
            var sampleIndex = 0L
            var rainLP = 0.0
            val lofiChords = arrayOf(
                doubleArrayOf(261.63, 329.63, 392.00, 493.88), // Cmaj7
                doubleArrayOf(220.00, 261.63, 329.63, 392.00), // Am7
                doubleArrayOf(174.61, 220.00, 261.63, 349.23), // Fmaj7
                doubleArrayOf(196.00, 246.94, 293.66, 392.00)  // G6
            )

            try {
                while (isActive && _state.value.isPlaying) {
                    var sumSq = 0.0
                    for (i in 0 until chunkSize) {
                        val t = sampleIndex.toDouble() / SAMPLE_RATE
                        val sampleDouble = when (soundType) {
                            AmbientSoundType.ORBIT_LOFI -> {
                                val chordIdx = ((t / 4.0).toInt()) % lofiChords.size
                                val chord = lofiChords[chordIdx]
                                val env = 0.7 + 0.3 * sin(2.0 * PI * 0.25 * t)
                                var mix = 0.0
                                for (freq in chord) {
                                    mix += sin(2.0 * PI * freq * t)
                                }
                                (mix / chord.size) * 0.22 * env
                            }
                            AmbientSoundType.BINAURAL_ALPHA -> {
                                val left = sin(2.0 * PI * 200.0 * t)
                                val right = sin(2.0 * PI * 210.0 * t)
                                val sub = sin(2.0 * PI * 100.0 * t) * 0.35
                                ((left + right) * 0.5 + sub) * 0.16
                            }
                            AmbientSoundType.NIGHT_RAIN -> {
                                val white = Random.nextDouble(-1.0, 1.0)
                                rainLP = rainLP * 0.94 + white * 0.06
                                val chime = sin(2.0 * PI * 523.25 * t) * 0.04 * (0.5 + 0.5 * sin(2.0 * PI * 0.15 * t))
                                rainLP * 0.45 + chime
                            }
                        }
                        val clamped = (sampleDouble * Short.MAX_VALUE).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                        buffer[i] = clamped
                        sumSq += sampleDouble * sampleDouble
                        sampleIndex++
                    }
                    val rms = kotlin.math.sqrt(sumSq / chunkSize).toFloat().coerceIn(0f, 1f)
                    _state.update { it.copy(audioLevel = (rms * 3.5f).coerceIn(0.15f, 1f)) }

                    if (track != null && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.write(buffer, 0, chunkSize)
                    } else {
                        delay(45L)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Audio synthesis loop ended: ${e.message}")
            } finally {
                runCatching {
                    track?.pause()
                    track?.flush()
                    track?.release()
                }
            }
        }
    }

    private fun stopSynthesis() {
        audioJob?.cancel()
        audioJob = null
    }

    private fun startOrUpdateService(context: Context, action: String) {
        val intent = Intent(context.applicationContext, OrbitMediaService::class.java).apply {
            this.action = action
        }
        runCatching {
            if (action == OrbitMediaService.ACTION_START && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.applicationContext.startForegroundService(intent)
            } else {
                context.applicationContext.startService(intent)
            }
        }.onFailure {
            Log.w(TAG, "Unable to start OrbitMediaService: ${it.message}")
        }
    }
}
