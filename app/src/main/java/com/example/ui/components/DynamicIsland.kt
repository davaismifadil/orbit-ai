package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.theme.IslandBlack
import com.example.ui.theme.IslandBorderGlow
import com.example.ui.theme.OrbitAmber
import com.example.ui.theme.OrbitCyan
import com.example.ui.theme.OrbitEmerald
import com.example.ui.theme.OrbitIndigo
import com.example.ui.theme.TextPrimaryDark
import com.example.ui.theme.TextSecondaryDark
import kotlin.math.sin

@Composable
fun DynamicIslandCapsule(
    expanded: Boolean,
    selectedTab: IslandTab,
    mediaState: MediaPlaybackState,
    focusTimer: FocusTimerState,
    activeAlerts: List<IslandAlert>,
    liveNotifications: List<LiveSystemNotification>,
    bannerText: String?,
    pendingTaskCount: Int,
    isAiBusy: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectTab: (IslandTab) -> Unit,
    onToggleFocus: () -> Unit,
    onResetFocus: () -> Unit,
    onAddFiveMinutes: () -> Unit,
    onQuickAiSend: (String) -> Unit,
    onSummarizeLiveNotif: (LiveSystemNotification) -> Unit,
    onConvertNotifToTask: (String, String) -> Unit,
    onDismissAlert: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val totalNotifCount = activeAlerts.size + liveNotifications.size

    val glowBrush = Brush.horizontalGradient(
        colors = when {
            isAiBusy -> listOf(OrbitCyan, OrbitIndigo, OrbitCyan)
            mediaState.isPlaying -> listOf(OrbitIndigo, OrbitCyan, OrbitEmerald)
            focusTimer.isRunning -> listOf(OrbitEmerald, OrbitCyan)
            bannerText != null || totalNotifCount > 0 -> listOf(OrbitAmber, OrbitCyan)
            else -> listOf(IslandBorderGlow, IslandBorderGlow)
        }
    )

    Surface(
        modifier = modifier
            .widthIn(max = 560.dp)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .testTag("dynamic_island_capsule"),
        shape = RoundedCornerShape(if (expanded) 30.dp else 32.dp),
        color = IslandBlack,
        border = BorderStroke(1.2.dp, glowBrush),
        tonalElevation = 12.dp,
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (expanded) 16.dp else 12.dp, vertical = if (expanded) 14.dp else 8.dp)
        ) {
            // Compact Header Row (always visible)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .testTag("dynamic_island_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left Activity Wing
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (mediaState.isPlaying) {
                        Image(
                            painter = painterResource(id = mediaState.currentTrack.coverRes),
                            contentDescription = stringResource(R.string.cd_album_art),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isAiBusy -> OrbitCyan.copy(alpha = 0.2f)
                                        focusTimer.isRunning -> OrbitEmerald.copy(alpha = 0.2f)
                                        totalNotifCount > 0 -> OrbitAmber.copy(alpha = 0.2f)
                                        else -> Color(0xFF131B2E)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    isAiBusy -> Icons.Rounded.AutoAwesome
                                    focusTimer.isRunning -> Icons.Rounded.Timer
                                    totalNotifCount > 0 -> Icons.Rounded.NotificationsActive
                                    else -> Icons.Rounded.MusicNote
                                },
                                contentDescription = null,
                                tint = when {
                                    isAiBusy -> OrbitCyan
                                    focusTimer.isRunning -> OrbitEmerald
                                    totalNotifCount > 0 -> OrbitAmber
                                    else -> OrbitIndigo
                                },
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    AnimatedContent(
                        targetState = Triple(bannerText, mediaState.isPlaying, focusTimer.isRunning),
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "islandPrimaryText"
                    ) { (pulse, playing, focusing) ->
                        Column {
                            val headline = when {
                                pulse != null -> pulse
                                playing -> mediaState.currentTrack.title
                                focusing -> focusTimer.activeTaskTitle ?: "Sesi Fokus"
                                totalNotifCount > 0 -> activeAlerts.firstOrNull()?.title
                                    ?: liveNotifications.firstOrNull()?.title
                                    ?: "Orbit Dynamic Island"
                                else -> "Orbit AI • $pendingTaskCount tugas aktif"
                            }
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimaryDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subline = when {
                                pulse != null -> "Dynamic Island Aktif"
                                playing -> "${mediaState.currentTrack.artist} • Ketuk kontrol"
                                focusing -> "Timer Fokus Aktif"
                                totalNotifCount > 0 -> "$totalNotifCount notifikasi masuk"
                                else -> "Ketuk untuk musik, fokus & AI cepat"
                            }
                            Text(
                                text = subline,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondaryDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Right Activity Wing (Waveform / Countdown / Quick Play + Expand Chevron)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (mediaState.isPlaying) {
                        AudioWaveformBars(
                            isPlaying = true,
                            level = mediaState.audioLevel,
                            modifier = Modifier
                                .width(26.dp)
                                .height(18.dp)
                        )
                    }

                    if (focusTimer.isRunning || focusTimer.remainingSeconds != focusTimer.totalSeconds) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OrbitEmerald.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = formatMmSs(focusTimer.remainingSeconds),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = OrbitEmerald,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else if (!expanded) {
                        IconButton(
                            onClick = { MediaPlaybackCoordinator.playOrToggle(context) },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("island_quick_play")
                        ) {
                            Icon(
                                imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (mediaState.isPlaying) "Jeda musik" else "Putar musik",
                                tint = OrbitCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Icon(
                        imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_island_toggle),
                        tint = TextSecondaryDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Expanded Dynamic Island Surface
            AnimatedVisibility(visible = expanded) {
                DynamicIslandExpandedContent(
                    selectedTab = selectedTab,
                    mediaState = mediaState,
                    focusTimer = focusTimer,
                    activeAlerts = activeAlerts,
                    liveNotifications = liveNotifications,
                    isAiBusy = isAiBusy,
                    onSelectTab = onSelectTab,
                    onToggleFocus = onToggleFocus,
                    onResetFocus = onResetFocus,
                    onAddFiveMinutes = onAddFiveMinutes,
                    onQuickAiSend = onQuickAiSend,
                    onSummarizeLiveNotif = onSummarizeLiveNotif,
                    onConvertNotifToTask = onConvertNotifToTask,
                    onDismissAlert = onDismissAlert
                )
            }
        }
    }
}

@Composable
fun AudioWaveformBars(
    isPlaying: Boolean,
    level: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    Canvas(modifier = modifier) {
        val barCount = 4
        val spacing = size.width * 0.14f
        val barWidth = (size.width - spacing * (barCount - 1)) / barCount
        for (i in 0 until barCount) {
            val anim = if (isPlaying) {
                (0.35f + 0.65f * kotlin.math.abs(sin(phase + i * 1.1f)) * level.coerceIn(0.4f, 1f))
            } else {
                0.2f
            }
            val barHeight = (size.height * anim).coerceAtLeast(4f)
            val x = i * (barWidth + spacing)
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                color = if (i % 2 == 0) OrbitCyan else OrbitIndigo,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

fun formatMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}
