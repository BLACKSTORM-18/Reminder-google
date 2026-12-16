package com.example.ui.screens

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CompletionMode
import com.example.model.PersistenceMode
import com.example.model.RecurrenceEngine
import com.example.model.RecurrenceUnit
import com.example.model.ReminderTask
import com.example.model.ScheduleType
import com.example.model.SmartTemplate
import com.example.model.SmartTemplates
import com.example.model.SnoozeUnit
import com.example.model.SoundProfile
import com.example.model.ToneSource
import com.example.model.UserPreferences

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    initialTask: ReminderTask?,
    initialTemplate: SmartTemplate?,
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onSave: (ReminderTask, Boolean) -> Unit,
    onPreviewTone: (ToneSource, String?) -> Unit,
    onStopPreview: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isNew = initialTask == null

    var title by remember { mutableStateOf(initialTask?.title ?: initialTemplate?.title.orEmpty()) }
    var notes by remember { mutableStateOf(initialTask?.notes.orEmpty()) }
    var checkInUrl by remember { mutableStateOf(initialTask?.checkInUrl ?: initialTemplate?.defaultUrl.orEmpty()) }
    var templateId by remember { mutableStateOf(initialTask?.templateId ?: initialTemplate?.id) }

    var scheduleType by remember {
        mutableStateOf(initialTask?.scheduleType ?: initialTemplate?.scheduleType ?: ScheduleType.RECURRING)
    }
    var recurrenceValue by remember {
        mutableIntStateOf(initialTask?.recurrenceValue ?: initialTemplate?.recurrenceValue ?: 1)
    }
    var recurrenceUnit by remember {
        mutableStateOf(initialTask?.recurrenceUnit ?: initialTemplate?.recurrenceUnit ?: RecurrenceUnit.DAYS)
    }
    var dailyTimeMinutes by remember {
        mutableIntStateOf(initialTask?.dailyTimeMinutes ?: initialTemplate?.dailyTimeMinutes ?: (9 * 60))
    }

    var completionMode by remember {
        mutableStateOf(initialTask?.completionMode ?: initialTemplate?.completionMode ?: CompletionMode.NAG_UNTIL_DONE)
    }
    var persistenceMode by remember {
        mutableStateOf(initialTask?.persistenceMode ?: initialTemplate?.persistenceMode ?: preferences.defaultPersistenceMode)
    }

    val initialSnoozePair = RecurrenceEngine.clampSnooze(
        scheduleType,
        recurrenceValue,
        recurrenceUnit,
        initialTask?.snoozeValue ?: initialTemplate?.snoozeValue ?: 15,
        initialTask?.snoozeUnit ?: initialTemplate?.snoozeUnit ?: SnoozeUnit.MINUTES
    )
    var snoozeValue by remember { mutableIntStateOf(initialSnoozePair.first) }
    var snoozeUnit by remember { mutableStateOf(initialSnoozePair.second) }

    var soundProfile by remember {
        mutableStateOf(initialTask?.soundProfile ?: initialTemplate?.soundProfile ?: preferences.defaultSoundProfile)
    }
    var toneSource by remember {
        mutableStateOf(initialTask?.toneSource ?: initialTemplate?.toneSource ?: preferences.defaultToneSource)
    }
    var customToneUri by remember {
        mutableStateOf(initialTask?.customToneUri ?: preferences.defaultCustomToneUri)
    }
    var customToneLabel by remember {
        mutableStateOf(initialTask?.customToneLabel ?: preferences.defaultCustomToneLabel)
    }
    var trackStreak by remember {
        mutableStateOf(initialTask?.trackStreak ?: initialTemplate?.trackStreak ?: true)
    }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var titleError by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { onStopPreview() }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            toneSource = ToneSource.CUSTOM_AUDIO_URI
            customToneUri = uri.toString()
            customToneLabel = queryDisplayName(context, uri)
        }
    }

    fun applySnoozeClamp(
        newSched: ScheduleType = scheduleType,
        newRecVal: Int = recurrenceValue,
        newRecUnit: RecurrenceUnit = recurrenceUnit,
        desiredSnoozeVal: Int = snoozeValue,
        desiredSnoozeUnit: SnoozeUnit = snoozeUnit
    ) {
        val (clampedV, clampedU) = RecurrenceEngine.clampSnooze(
            newSched, newRecVal, newRecUnit, desiredSnoozeVal, desiredSnoozeUnit
        )
        snoozeValue = clampedV
        snoozeUnit = clampedU
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (isNew) "New Reminder Loop" else "Edit Reminder Loop",
                style = MaterialTheme.typography.headlineSmall
            )

            if (isNew) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quick Templates",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmartTemplates.all.forEach { tpl ->
                            FilterChip(
                                selected = templateId == tpl.id,
                                onClick = {
                                    templateId = tpl.id
                                    title = tpl.title
                                    checkInUrl = tpl.defaultUrl.orEmpty()
                                    scheduleType = tpl.scheduleType
                                    recurrenceValue = tpl.recurrenceValue
                                    recurrenceUnit = tpl.recurrenceUnit
                                    dailyTimeMinutes = tpl.dailyTimeMinutes
                                    completionMode = tpl.completionMode
                                    persistenceMode = tpl.persistenceMode
                                    soundProfile = tpl.soundProfile
                                    toneSource = tpl.toneSource
                                    trackStreak = tpl.trackStreak
                                    applySnoozeClamp(
                                        tpl.scheduleType,
                                        tpl.recurrenceValue,
                                        tpl.recurrenceUnit,
                                        tpl.snoozeValue,
                                        tpl.snoozeUnit
                                    )
                                },
                                label = { Text(tpl.title) }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it.take(120)
                    titleError = false
                },
                label = { Text("Task or Check-In Title") },
                placeholder = { Text("e.g., Daily Login Bonus, Drink Water") },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text("Please enter a reminder title") }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_title_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(500) },
                label = { Text("Notes (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = checkInUrl,
                onValueChange = { checkInUrl = it.take(500) },
                label = { Text("Direct Check-In URL (optional)") },
                placeholder = { Text("https://example.com/daily-reward") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_url_input")
            )

            HorizontalDivider()

            Text("Schedule", style = MaterialTheme.typography.titleMedium)

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ScheduleType.entries.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = scheduleType == type,
                        onClick = {
                            scheduleType = type
                            applySnoozeClamp(newSched = type)
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, ScheduleType.entries.size),
                        modifier = Modifier.testTag("schedule_type_${type.name.lowercase()}")
                    ) {
                        Text(type.label)
                    }
                }
            }

            if (scheduleType == ScheduleType.RECURRING) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Repeat Every", style = MaterialTheme.typography.bodyLarge)
                    ValueStepper(
                        value = recurrenceValue,
                        min = 1,
                        max = 365,
                        onValueChange = { newVal ->
                            recurrenceValue = newVal
                            applySnoozeClamp(newRecVal = newVal)
                        }
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RecurrenceUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = recurrenceUnit == unit,
                            onClick = {
                                recurrenceUnit = unit
                                applySnoozeClamp(newRecUnit = unit)
                            },
                            label = { Text(unit.label) },
                            modifier = Modifier.testTag("recurrence_unit_${unit.name.lowercase()}")
                        )
                    }
                }
            }

            if (scheduleType == ScheduleType.ONE_TIME ||
                recurrenceUnit in listOf(
                    RecurrenceUnit.DAYS,
                    RecurrenceUnit.WEEKS,
                    RecurrenceUnit.MONTHS,
                    RecurrenceUnit.YEARS
                )
            ) {
                OutlinedButton(
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                dailyTimeMinutes = hour * 60 + minute
                            },
                            dailyTimeMinutes / 60,
                            dailyTimeMinutes % 60,
                            false
                        ).show()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Trigger Time: ${RecurrenceEngine.formatMinutesOfDay(dailyTimeMinutes)}")
                }
            }

            HorizontalDivider()

            Text("Dismissal & Snooze Loop", style = MaterialTheme.typography.titleMedium)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CompletionMode.entries.forEach { mode ->
                    val selected = completionMode == mode
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { completionMode = mode }
                            .testTag("completion_mode_${mode.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = "Selected")
                            }
                        }
                    }
                }
            }

            val allowedSnoozeUnits = remember(scheduleType, recurrenceUnit, recurrenceValue) {
                RecurrenceEngine.allowedSnoozeUnits(scheduleType, recurrenceUnit, recurrenceValue)
            }
            val maxSnoozeVal = remember(scheduleType, recurrenceUnit, recurrenceValue, snoozeUnit) {
                RecurrenceEngine.maxSnoozeValueForUnit(scheduleType, recurrenceUnit, recurrenceValue, snoozeUnit)
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Snooze Duration", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (scheduleType == ScheduleType.RECURRING) {
                                    "Constrained shorter than every $recurrenceValue ${recurrenceUnit.label.lowercase()}"
                                } else {
                                    "Repeats at this interval until Done"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ValueStepper(
                            value = snoozeValue,
                            min = 1,
                            max = maxSnoozeVal,
                            onValueChange = { snoozeValue = it }
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        allowedSnoozeUnits.forEach { unit ->
                            FilterChip(
                                selected = snoozeUnit == unit,
                                onClick = {
                                    applySnoozeClamp(desiredSnoozeUnit = unit)
                                },
                                label = { Text(unit.label) },
                                modifier = Modifier.testTag("snooze_unit_${unit.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            Text("Persistence Style", style = MaterialTheme.typography.titleMedium)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PersistenceMode.entries.forEach { mode ->
                    FilterChip(
                        selected = persistenceMode == mode,
                        onClick = { persistenceMode = mode },
                        label = { Text(mode.label) },
                        leadingIcon = if (persistenceMode == mode) {
                            { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            HorizontalDivider()

            Text("First & Snooze Sound Profile", style = MaterialTheme.typography.titleMedium)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rows = SoundProfile.entries.chunked(2)
                rows.forEach { rowItems ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowItems.forEach { profile ->
                            val selected = soundProfile == profile
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { soundProfile = profile }
                                    .testTag("sound_profile_${profile.name.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = profile.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Text(
                                        text = "1st: ${if (profile.firstLoud) "Loud" else "Silent"} • Snooze: ${if (profile.snoozeLoud) "Loud" else "Silent"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text("Reminder Tone", style = MaterialTheme.typography.titleMedium)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToneSource.entries.filter { it != ToneSource.CUSTOM_AUDIO_URI }.forEach { tone ->
                    FilterChip(
                        selected = toneSource == tone,
                        onClick = { toneSource = tone },
                        label = { Text(tone.label) }
                    )
                }
                FilterChip(
                    selected = toneSource == ToneSource.CUSTOM_AUDIO_URI,
                    onClick = {
                        if (customToneUri != null) {
                            toneSource = ToneSource.CUSTOM_AUDIO_URI
                        } else {
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        }
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                        Text(customToneLabel ?: "Custom Audio File")
                    },
                    modifier = Modifier.testTag("pick_custom_audio_chip")
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("Pick Device Audio")
                }
                OutlinedButton(
                    onClick = {
                        if (isPreviewPlaying) {
                            onStopPreview()
                            isPreviewPlaying = false
                        } else {
                            isPreviewPlaying = true
                            onPreviewTone(toneSource, customToneUri)
                        }
                    },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (isPreviewPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPreviewPlaying) "Stop preview" else "Preview tone",
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    Text(if (isPreviewPlaying) "Stop" else "Preview")
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Track Daily Streak", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Count consecutive completions & allow missed-day recovery",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = trackStreak,
                    onCheckedChange = { trackStreak = it }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (title.isBlank()) {
                            titleError = true
                            return@Button
                        }
                        val base = initialTask ?: ReminderTask()
                        val updated = base.copy(
                            title = title.trim(),
                            notes = notes.trim().takeIf { it.isNotEmpty() },
                            checkInUrl = checkInUrl.trim().takeIf { it.isNotEmpty() },
                            templateId = templateId,
                            scheduleType = scheduleType,
                            recurrenceValue = recurrenceValue,
                            recurrenceUnit = recurrenceUnit,
                            dailyTimeMinutes = dailyTimeMinutes,
                            completionMode = completionMode,
                            persistenceMode = persistenceMode,
                            snoozeValue = snoozeValue,
                            snoozeUnit = snoozeUnit,
                            soundProfile = soundProfile,
                            toneSource = toneSource,
                            customToneUri = if (toneSource == ToneSource.CUSTOM_AUDIO_URI) customToneUri else null,
                            customToneLabel = if (toneSource == ToneSource.CUSTOM_AUDIO_URI) customToneLabel else null,
                            trackStreak = trackStreak,
                            active = true,
                            completed = false
                        )
                        onSave(updated, isNew)
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(50.dp)
                        .testTag("save_task_button")
                ) {
                    Text(if (isNew) "Create Loop" else "Save Changes")
                }
            }
        }
    }
}

@Composable
private fun ValueStepper(
    value: Int,
    min: Int,
    max: Int,
    onValueChange: (Int) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { if (value > min) onValueChange(value - 1) },
            enabled = value > min
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Decrease value")
        }
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        IconButton(
            onClick = { if (value < max) onValueChange(value + 1) },
            enabled = value < max
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Increase value")
        }
    }
}

fun queryDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx).take(120)
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.take(120) ?: "Custom Audio"
}
