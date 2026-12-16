package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.RecurrenceEngine
import com.example.model.ReminderTask
import com.example.model.StreakLog
import com.example.model.StreakLogStatus
import com.example.model.UserPreferences
import com.example.ui.UiState
import com.example.ui.theme.LocalExtendedColors

@Composable
fun StreaksScreen(
    tasksState: UiState<List<ReminderTask>>,
    streakLogs: List<StreakLog>,
    preferences: UserPreferences,
    onRecoverMissedDay: (String) -> Unit
) {
    val ext = LocalExtendedColors.current
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty().filter { it.trackStreak }
    val todayKey = remember { RecurrenceEngine.dayKeyForMillis(System.currentTimeMillis()) }
    val last7Days = remember { RecurrenceEngine.lastNDaysKeys(7) }

    val bestOverall = tasks.maxOfOrNull { it.bestStreak } ?: 0
    val totalCheckIns = streakLogs.size

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Streak Protection", style = MaterialTheme.typography.headlineSmall)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StreakMetricTile(
                                icon = Icons.Rounded.EmojiEvents,
                                label = "All-Time Best",
                                value = "${bestOverall}d",
                                tint = ext.streakGold,
                                modifier = Modifier.weight(1f)
                            )
                            StreakMetricTile(
                                icon = Icons.Rounded.LocalFireDepartment,
                                label = "Check-Ins",
                                value = totalCheckIns.toString(),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            StreakMetricTile(
                                icon = Icons.Rounded.AcUnit,
                                label = "Freezes Left",
                                value = preferences.streakFreezeBalance.toString(),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Missed exactly 1 day on a daily check-in? Use a Streak Freeze below to recover yesterday and keep your streak alive.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (tasks.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("No streak-tracked reminders yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Enable \"Track Daily Streak\" inside any reminder to see 7-day consistency and missed-day recovery.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(tasks, key = { it.id }) { task ->
                    val taskLogsByDay = remember(streakLogs, task.id) {
                        streakLogs.filter { it.taskId == task.id }.associateBy { it.dayKey }
                    }
                    val gapDays = remember(task.lastCompletedDayKey, todayKey) {
                        RecurrenceEngine.daysBetweenDayKeys(task.lastCompletedDayKey, todayKey)
                    }
                    val canRecover = gapDays == 2 && preferences.streakFreezeBalance > 0

                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Current: ${task.currentStreak}d • Best: ${task.bestStreak}d",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = ext.streakGold.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = ext.streakGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            "${task.currentStreak}d",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ext.streakGold
                                        )
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                last7Days.forEach { dayKey ->
                                    val log = taskLogsByDay[dayKey]
                                    val isRecovered = log?.status == StreakLogStatus.RECOVERED_FREEZE
                                    val isCompleted = log != null
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isRecovered -> MaterialTheme.colorScheme.secondaryContainer
                                                        isCompleted -> ext.successMint
                                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isRecovered) {
                                                Icon(
                                                    Icons.Rounded.AcUnit,
                                                    contentDescription = "Recovered with freeze",
                                                    tint = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else if (isCompleted) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = "Completed",
                                                    tint = MaterialTheme.colorScheme.surface,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = dayKey.takeLast(2),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (canRecover) {
                                Button(
                                    onClick = { onRecoverMissedDay(task.id) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("recover_streak_${task.id}")
                                ) {
                                    Icon(Icons.Rounded.AcUnit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Recover Missed Day (1 Freeze)")
                                }
                            }
                        }
                    }
                }
            }

            if (streakLogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Recent Check-In & Recovery Log",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(streakLogs.take(15), key = { it.id }) { log ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.note ?: "Check-in recorded",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = log.dayKey,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = if (log.status == StreakLogStatus.RECOVERED_FREEZE) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    ext.successMint.copy(alpha = 0.16f)
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = if (log.status == StreakLogStatus.RECOVERED_FREEZE) "Recovered" else "Done",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (log.status == StreakLogStatus.RECOVERED_FREEZE) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        ext.successMint
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakMetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
