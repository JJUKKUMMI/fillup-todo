package com.example.fillup.focus

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.example.fillup.FillUpApp
import com.example.fillup.MainActivity
import com.example.fillup.R
import kotlinx.coroutines.launch

/** 집중 세션이 끝나는 시각에 앱이 꺼져 있어도 알림을 띄우기 위한 알람 */
class FocusAlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService<AlarmManager>()

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE,
        Intent(context, FocusAlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(triggerAt: Long) {
        val am = alarmManager ?: return
        // 정확한 알람 권한이 없으면(Android 13+ 기본값) 조금 늦을 수 있는 일반 알람으로 대체
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exactAllowed) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent())
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent())
        }
    }

    fun cancel() {
        alarmManager?.cancel(pendingIntent())
    }

    private companion object {
        const val REQUEST_CODE = 1001
    }
}

class FocusAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as FillUpApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                // 앱 프로세스가 이 알람으로 깨어났을 수 있으므로 여기서 기록까지 마친다
                app.focusTimer.checkFinished()
            } finally {
                pending.finish()
            }
        }
    }
}

object FocusNotifications {
    private const val CHANNEL_ID = "focus"
    private const val NOTIFICATION_ID = 2001

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.focus_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.focus_channel_desc) }
        context.getSystemService<NotificationManager>()?.createNotificationChannel(channel)
    }

    /** 집중 완료. 뽀모도로면 휴식을 권하거나(마지막 회차) 자동으로 시작된 휴식을 알린다 */
    fun showFinished(context: Context, minutes: Long, isPomodoro: Boolean, breakMinutes: Int, breakStarted: Boolean = false) {
        val text = when {
            breakStarted -> context.getString(R.string.focus_notification_text_break_started, minutes, breakMinutes)
            isPomodoro -> context.getString(R.string.focus_notification_text_pomodoro, minutes, breakMinutes)
            else -> context.getString(R.string.focus_notification_text, minutes)
        }
        show(context, context.getString(R.string.focus_notification_title), text)
    }

    /** 휴식 끝. [nextRound] 가 있으면 다음 집중이 자동으로 시작된 것 */
    fun showBreakFinished(context: Context, nextRound: Int? = null, rounds: Int = 1) = show(
        context,
        context.getString(R.string.focus_break_notification_title),
        if (nextRound != null) {
            context.getString(R.string.focus_break_notification_next, nextRound, rounds)
        } else {
            context.getString(R.string.focus_break_notification_text)
        },
    )

    private fun show(context: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        // 런처 아이콘과 같은 인텐트로 열어야 이미 떠 있는 화면 위에 새 화면이 중복으로 쌓이지 않는다
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, MainActivity::class.java)
        val open = PendingIntent.getActivity(
            context, 0,
            // SINGLE_TOP: 이미 떠 있는 화면에 onNewIntent 로 전달 (집중 탭으로 이동)
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_FOCUS, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
