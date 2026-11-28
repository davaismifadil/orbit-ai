package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.media.MediaPlaybackCoordinator
import com.example.media.MediaPlaybackState
import com.example.model.FocusTimerState
import com.example.model.IslandAlert
import com.example.model.IslandTab
import com.example.model.LiveSystemNotification
import com.example.model.MusicTrack
import com.example.ui.theme.OrbitAmber
import com.example.ui.theme.OrbitCyan
import com.example.ui.theme.OrbitEmerald
import com.example.ui.theme.OrbitIndigo
import com.example.ui.theme.TextPrimaryDark
import com.example.ui.theme.TextSecondaryDark

@Composable
fun DynamicIslandExpandedContent(
    selectedTab: IslandTab,
    mediaState: MediaPlaybackState,
    focusTimer: FocusTimerState,
    activeAlerts: List<IslandAlert>,
    liveNotifications: List<LiveSystemNotification>,
    isAiBusy: Boolean,
    onSelectTab: (IslandTab) -> Unit,
    onToggleFocus: () -> Unit,
    onResetFocus: () -> Unit,
    onAddFiveMinutes: () -> Unit,
    onQuickAiSend: (String) -> Unit,
    onSummarizeLiveNotif: (LiveSystemNotification) -> Unit,
    onConvertNotifToTask: (String, String) -> Unit,
    onDismissAlert: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        // Tab Switcher Row inside Dynamic Island
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0E1422))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IslandTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val badgeCount = if (tab == IslandTab.NOTIFICATIONS) {
                    activeAlerts.size + liveNotifications.size
                } else 0
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectTab(tab) }
                        .testTag("island_tab_${tab.name.lowercase()}"),
                    color = if (isSelected) OrbitCyan.copy(alpha = 0.2f) else Color.Transparent,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        val label = if (badgeCount > 0) "${tab.title} ($badgeCount)" else tab.title
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) OrbitCyan else TextSecondaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (selectedTab) {
            IslandTab.MUSIC -> IslandMusicPanel(mediaState = mediaState)
            IslandTab.NOTIFICATIONS -> IslandNotificationsPanel(
                activeAlerts = activeAlerts,
                liveNotifications = liveNotifications,
                onSummarizeLiveNotif = onSummarizeLiveNotif,
                onConvertNotifToTask = onConvertNotifToTask,
                onDismissAlert = onDismissAlert
            )
            IslandTab.FOCUS -> IslandFocusPanel(
                focusTimer = focusTimer,
                onToggleFocus = onToggleFocus,
                onResetFocus = onResetFocus,
                onAddFiveMinutes = onAddFiveMinutes
            )
            IslandTab.QUICK_AI -> IslandQuickAiPanel(
                isAiBusy = isAiBusy,
                onQuickAiSend = onQuickAiSend
            )
        }
    }
}

@Composable
private fun IslandMusicPanel(mediaState: MediaPlaybackState) {
    val context = LocalContext.current
    val track = mediaState.currentTrack
    val progress = if (track.durationSeconds > 0) {
        mediaState.elapsedSeconds.toFloat() / track.durationSeconds.toFloat()
    } else 0f

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = track.coverRes),
                contentDescription = stringResource(R.string.cd_album_art),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimaryDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} • ${track.bpmLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark,
                    maxLines = 1
                )
            }
            AudioWaveformBars(
                isPlaying = mediaState.isPlaying,
                level = mediaState.audioLevel,
                modifier = Modifier
                    .width(34.dp)
                    .height(24.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Slider(
            value = progress.coerceIn(0f, 1f),
            onValueChange = { MediaPlaybackCoordinator.seekToFraction(it) },
            colors = SliderDefaults.colors(
                thumbColor = OrbitCyan,
                activeTrackColor = OrbitCyan,
                inactiveTrackColor = Color(0xFF1F2A44)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatMmSs(mediaState.elapsedSeconds),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondaryDark
            )
            Text(
                text = formatMmSs(track.durationSeconds),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondaryDark
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { MediaPlaybackCoordinator.previousTrack(context) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("music_prev_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Trek sebelumnya",
                    tint = TextPrimaryDark
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Surface(
                shape = CircleShape,
                color = OrbitCyan,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { MediaPlaybackCoordinator.playOrToggle(context) }
                    .testTag("music_play_pause_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (mediaState.isPlaying) "Jeda musik" else "Putar musik",
                        tint = Color(0xFF001E2E)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            IconButton(
                onClick = { MediaPlaybackCoordinator.nextTrack(context) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("music_next_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Trek berikutnya",
                    tint = TextPrimaryDark
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MusicTrack.BuiltInCatalog.forEach { item ->
                val active = item.id == track.id
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) OrbitIndigo.copy(alpha = 0.25f) else Color(0xFF101728),
                    border = BorderStroke(
                        1.dp,
                        if (active) OrbitIndigo else Color(0xFF1F2A44)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { MediaPlaybackCoordinator.play(context, item) }
                ) {
                    Text(
                        text = item.title.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) TextPrimaryDark else TextSecondaryDark,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun IslandNotificationsPanel(
    activeAlerts: List<IslandAlert>,
    liveNotifications: List<LiveSystemNotification>,
    onSummarizeLiveNotif: (LiveSystemNotification) -> Unit,
    onConvertNotifToTask: (String, String) -> Unit,
    onDismissAlert: (String) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (activeAlerts.isEmpty() && liveNotifications.isEmpty()) {
            Text(
                text = "Belum ada notifikasi masuk. Aktifkan sinkronisasi notifikasi atau kirim pengingat dari tab Island & Musik.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark,
                modifier = Modifier.padding(vertical = 10.dp)
            )
        } else {
            liveNotifications.take(2).forEach { notif ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF10182B),
                    border = BorderStroke(1.dp, OrbitAmber.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${notif.appName} • ${notif.title}",
                                style = MaterialTheme.typography.labelLarge,
                                color = OrbitAmber,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (notif.text.isNotBlank()) {
                            Text(
                                text = notif.aiSummary ?: notif.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimaryDark,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            TextButton(
                                onClick = { onSummarizeLiveNotif(notif) },
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ringkas AI", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(
                                onClick = { onConvertNotifToTask(notif.title, notif.text) },
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Jadikan Tugas", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            activeAlerts.take(3).forEach { alert ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0E1627),
                    border = BorderStroke(1.dp, Color(0xFF23304A))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${alert.sourceApp} • ${alert.title}",
                                style = MaterialTheme.typography.labelLarge,
                                color = OrbitCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (alert.summary.isNotBlank()) {
                                Text(
                                    text = alert.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondaryDark,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDismissAlert(alert.id) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup notifikasi",
                                tint = TextSecondaryDark,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandFocusPanel(
    focusTimer: FocusTimerState,
    onToggleFocus: () -> Unit,
    onResetFocus: () -> Unit,
    onAddFiveMinutes: () -> Unit
) {
    val progress = if (focusTimer.totalSeconds > 0) {
        1f - (focusTimer.remainingSeconds.toFloat() / focusTimer.totalSeconds.toFloat())
    } else 0f

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = focusTimer.activeTaskTitle ?: "Sesi Fokus Bebas",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimaryDark,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = formatMmSs(focusTimer.remainingSeconds),
            style = MaterialTheme.typography.displaySmall,
            color = OrbitEmerald
        )
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = OrbitEmerald,
            trackColor = Color(0xFF182438),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onToggleFocus,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OrbitEmerald,
                    contentColor = Color(0xFF002116)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("focus_toggle_button")
            ) {
                Icon(
                    imageVector = if (focusTimer.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (focusTimer.isRunning) "Jeda" else "Mulai")
            }
            OutlinedButton(
                onClick = onAddFiveMinutes,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF28354D)),
                modifier = Modifier.height(44.dp)
            ) {
                Text("+5m", color = TextPrimaryDark)
            }
            IconButton(
                onClick = onResetFocus,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reset timer",
                    tint = TextSecondaryDark
                )
            }
        }
    }
}

@Composable
private fun IslandQuickAiPanel(
    isAiBusy: Boolean,
    onQuickAiSend: (String) -> Unit
) {
    var quickInput by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Minta Orbit AI buatkan tugas atau atur ulang prioritas hari ini:",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryDark
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = quickInput,
                onValueChange = { quickInput = it },
                placeholder = {
                    Text(
                        "Contoh: Rencanakan belajar Kotlin 1 jam...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimaryDark,
                    unfocusedTextColor = TextPrimaryDark,
                    focusedBorderColor = OrbitCyan,
                    unfocusedBorderColor = Color(0xFF28354D),
                    focusedContainerColor = Color(0xFF0D1320),
                    unfocusedContainerColor = Color(0xFF0D1320)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("island_quick_ai_input")
            )
            Surface(
                shape = CircleShape,
                color = OrbitCyan,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isAiBusy && quickInput.isNotBlank()) {
                        onQuickAiSend(quickInput)
                        quickInput = ""
                    }
                    .testTag("island_quick_ai_send")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isAiBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color(0xFF001E2E),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Kirim ke AI",
                            tint = Color(0xFF001E2E),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
