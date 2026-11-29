package com.island.phone.service

import android.annotation.SuppressLint
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.island.phone.MainActivity
import com.island.phone.R
import com.island.phone.data.files.RingtoneFiles
import com.island.phone.data.settings.RingtoneStore
import com.island.phone.data.settings.SystemPrefsStore
import java.io.File

enum class NotifyTestResult { SENT, NO_PERMISSION, CHANNEL_OFF }

object ReplyNotifier {
    const val RUNNING_ID = 1001
    private const val TEST_ID = 1002
    private const val CHANNEL_RUNNING = "reply_running"
    private const val CHANNEL_DONE = "reply_done"
    private const val CHANNEL_DONE_CUSTOM = "reply_done_custom"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RUNNING,
                context.getString(R.string.reply_channel_running),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_DONE,
                context.getString(R.string.reply_channel_done),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        // 选了自己导入的铃声时用这个渠道：系统不出声，由岛屿机自己播放选中的铃声
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_DONE_CUSTOM,
                context.getString(R.string.reply_channel_done_custom),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { setSound(null, null) },
        )
    }

    fun buildRunning(context: Context, count: Int = 1): Notification =
        NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_stat_island)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(
                if (count > 1) {
                    context.getString(R.string.reply_running_count, count)
                } else {
                    context.getString(R.string.reply_running_text)
                },
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openAppIntent(context))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    fun notifyDone(context: Context, taskId: String, title: String, text: String) {
        val preview = text.replace(Regex("\\s+"), " ").trim().take(100)
        post(context, taskId, title, preview)
    }

    fun notifyFailed(context: Context, taskId: String, title: String) {
        post(context, taskId, title, context.getString(R.string.reply_failed_text))
    }

    fun cancel(context: Context, taskId: String) {
        NotificationManagerCompat.from(context).cancel(taskId.hashCode())
    }

    // 设置里的「发送测试消息」。不看「回复完成通知」开关，只检查系统有没有放行
    @SuppressLint("MissingPermission")
    fun sendTest(context: Context): NotifyTestResult {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return NotifyTestResult.NO_PERMISSION
        }
        val compat = NotificationManagerCompat.from(context)
        if (!compat.areNotificationsEnabled()) return NotifyTestResult.NO_PERMISSION
        val tone = doneTone(context)
        val channelId = if (tone != null) CHANNEL_DONE_CUSTOM else CHANNEL_DONE
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE) {
            return NotifyTestResult.CHANNEL_OFF
        }
        compat.notify(
            TEST_ID,
            buildDone(
                context,
                channelId,
                context.getString(R.string.app_name),
                context.getString(R.string.reply_test_text),
            ),
        )
        if (tone != null) RingtonePlayer.notifyTone(context, tone)
        return NotifyTestResult.SENT
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, taskId: String, title: String, text: String) {
        ensureChannels(context)
        if (!SystemPrefsStore.notifyDoneEnabled(context)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val compat = NotificationManagerCompat.from(context)
        if (!compat.areNotificationsEnabled()) return
        val tone = doneTone(context)
        val notification = buildDone(
            context,
            if (tone != null) CHANNEL_DONE_CUSTOM else CHANNEL_DONE,
            title,
            text,
        )
        compat.notify(taskId.hashCode(), notification)
        if (tone != null) RingtonePlayer.notifyTone(context, tone)
    }

    private fun buildDone(context: Context, channelId: String, title: String, text: String): Notification =
        NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_island)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setWhen(System.currentTimeMillis())
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()

    // 选了自己导入的铃声，并且文件还在，才返回文件；否则用系统默认
    private fun doneTone(context: Context): File? {
        val picked = RingtoneStore.selectedRingtone(context) ?: return null
        return RingtoneFiles.fileOf(context, picked.fileName).takeIf { it.exists() }
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
