package com.example.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import com.example.R
import com.example.model.PersistenceMode
import com.example.model.ReminderTask
import com.example.model.ToneSource
import com.example.model.UserPreferences
import kotlin.math.abs

class NotificationToneManager(private val context: Context) {

    private var previewPlayer: MediaPlayer? = null

    companion object {
        const val CHANNEL_SILENT = "nudge_silent_v1"
        private const val CHANNEL_LOUD_PREFIX = "nudge_loud_"
        private const val CHANNEL_ALARM_PREFIX = "nudge_alarm_"
    }

    fun ensureBaseChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_SILENT) == null) {
            val silentChannel = NotificationChannel(
                CHANNEL_SILENT,
                "Silent Reminders",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Gentle visual reminders without sound"
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(silentChannel)
        }
    }

    fun resolveSoundUri(toneSource: ToneSource, customToneUri: String?): Uri {
        return when (toneSource) {
            ToneSource.SYSTEM_DEFAULT ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: rawUri(R.raw.tone_crisp_bell)
            ToneSource.SYSTEM_ALARM ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: rawUri(R.raw.tone_urgent_pulse)
            ToneSource.APP_SOFT_CHIME -> rawUri(R.raw.tone_soft_chime)
            ToneSource.APP_CRISP_BELL -> rawUri(R.raw.tone_crisp_bell)
            ToneSource.APP_URGENT_PULSE -> rawUri(R.raw.tone_urgent_pulse)
            ToneSource.CUSTOM_AUDIO_URI -> {
                val parsed = customToneUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                if (parsed != null && isUriReadable(parsed)) {
                    parsed
                } else {
                    rawUri(R.raw.tone_crisp_bell)
                }
            }
        }
    }

    fun resolveChannelIdForTask(
        task: ReminderTask,
        prefs: UserPreferences,
        isQuietHoursNow: Boolean
    ): String {
        ensureBaseChannels()
        if (isQuietHoursNow && prefs.quietBehavior == com.example.model.QuietBehavior.SILENT_ONLY) {
            return CHANNEL_SILENT
        }

        val shouldBeLoud = if (task.snoozeCount <= 0) {
            task.soundProfile.firstLoud
        } else {
            task.soundProfile.snoozeLoud
        }

        if (!shouldBeLoud) {
            return CHANNEL_SILENT
        }

        val escalatedAlarm = task.persistenceMode == PersistenceMode.ESCALATE_ALARM && task.snoozeCount >= 1
        val soundUri = resolveSoundUri(task.toneSource, task.customToneUri)
        val toneHash = abs("${task.toneSource.name}_${soundUri}".hashCode()).toString(16)
        val channelId = if (escalatedAlarm) {
            "${CHANNEL_ALARM_PREFIX}$toneHash"
        } else {
            "${CHANNEL_LOUD_PREFIX}$toneHash"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(channelId) == null) {
                val usage = if (escalatedAlarm) {
                    AudioAttributes.USAGE_ALARM
                } else {
                    AudioAttributes.USAGE_NOTIFICATION
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val label = if (escalatedAlarm) "Escalated Alert" else "Reminder Alert"
                val toneName = task.customToneLabel ?: task.toneSource.label
                val channel = NotificationChannel(
                    channelId,
                    "$label • $toneName",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "NudgeLoop reminder channel for $toneName"
                    setSound(soundUri, attrs)
                    enableVibration(true)
                    vibrationPattern = if (escalatedAlarm) {
                        longArrayOf(0, 400, 200, 400, 200, 400)
                    } else {
                        longArrayOf(0, 220, 140, 220)
                    }
                }
                nm.createNotificationChannel(channel)
            }
        }
        return channelId
    }

    fun playPreview(toneSource: ToneSource, customToneUri: String?, onComplete: () -> Unit = {}) {
        stopPreview()
        val uri = resolveSoundUri(toneSource, customToneUri)
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context, uri)
                setOnCompletionListener {
                    stopPreview()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    stopPreview()
                    onComplete()
                    true
                }
                prepare()
                start()
            }
            previewPlayer = player
        }.onFailure {
            stopPreview()
            onComplete()
        }
    }

    fun stopPreview() {
        runCatching {
            previewPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        previewPlayer = null
    }

    private fun rawUri(rawResId: Int): Uri =
        Uri.parse("android.resource://${context.packageName}/$rawResId")

    private fun isUriReadable(uri: Uri): Boolean =
        runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
}
