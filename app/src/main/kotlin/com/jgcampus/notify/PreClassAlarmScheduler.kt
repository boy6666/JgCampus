/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.jgcampus.app.MainActivity
import com.jgcampus.core.logic.DigestLesson
import com.jgcampus.data.model.WeekDates
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 课前 15 分钟提醒调度（PRD §2.13 可选，默认关）：
 * - AlarmManager setExactAndAllowWhileIdle；API 31+ 无精确闹钟权限时降级 setWindow（±10min），
 *   再降 set——PRD 边界「不做激进保活策略」，宁可晚几分钟不崩；
 * - 固定 [MAX_SLOTS] 个 slot：重排先整槽取消再按序填充，免维护已排清单；
 * - 重排挂点：应用启动 / 每日同步后 / MorningWorker / 开关切换；重启由 [PreClassBootReceiver] 补排。
 */
object PreClassAlarmScheduler {

    /** 每天最多提醒的课前条数（嘉庚一天 ≤13 节，够用）。 */
    const val MAX_SLOTS = 16
    private const val CHANNEL_ID = "pre_class"
    private const val NOTIFY_ID_BASE = 1100
    private const val REQUEST_BASE = 2100

    private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

    /** 重排今天的课前提醒；[enabled] 为 false 时清空全部。数据缺失静默放弃。 */
    fun reschedule(
        context: Context,
        courses: List<com.jgcampus.data.model.Course>,
        weekDates: WeekDates?,
        skippedKeys: Set<String>,
        enabled: Boolean,
    ) {
        if (!enabled) {
            cancelAll(context)
            return
        }
        val now = LocalDateTime.now()
        val lessons = MorningDigest.lessonsForToday(courses, now.toLocalDate(), weekDates, skippedKeys)
        if (lessons == null) {
            // 周次缺失宁可不排，也不按第 1 周乱报（lessons.md 2026-12-17 教训）
            cancelAll(context)
            return
        }
        val triggers = PreClassAlarm.triggers(lessons, now).take(MAX_SLOTS)
        cancelAll(context)
        triggers.forEachIndexed { index, (at, lesson) -> setAlarm(context, index, at, lesson) }
    }

    fun cancelAll(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (slot in 0 until MAX_SLOTS) {
            am.cancel(pendingIntent(context, slot, lesson = null))
        }
    }

    private fun setAlarm(context: Context, slot: Int, at: LocalDateTime, lesson: DigestLesson) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, slot, lesson)
        val millis = at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = runCatching {
            val canExact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
            } else {
                am.setWindow(AlarmManager.RTC_WAKEUP, millis, 10 * 60 * 1000L, pi)
            }
        }
        if (exact.isFailure) {
            runCatching { am.set(AlarmManager.RTC_WAKEUP, millis, pi) }
        }
    }

    private fun pendingIntent(context: Context, slot: Int, lesson: DigestLesson?): PendingIntent {
        val intent = Intent(context, PreClassReceiver::class.java).apply {
            action = "com.jgcampus.PRE_CLASS"
            if (lesson != null) {
                putExtra(PreClassReceiver.EXTRA_NAME, lesson.name)
                putExtra(PreClassReceiver.EXTRA_ROOM, lesson.room)
                putExtra(PreClassReceiver.EXTRA_START, lesson.start.toString())
                putExtra(PreClassReceiver.EXTRA_SLOT, slot)
            }
        }
        return PendingIntent.getBroadcast(
            context, REQUEST_BASE + slot, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** 触发时发通知（slot 编号区分通知 id，多节连排互不覆盖）。 */
    fun notify(context: Context, slot: Int, name: String, room: String, start: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "课前提醒", NotificationManager.IMPORTANCE_HIGH),
        )
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val hm = runCatching { TIME_FMT.format(java.time.LocalTime.parse(start)) }.getOrDefault(start)
        val text = "15 分钟后《$name》@$room，$hm 开课"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("即将上课")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching { manager.notify(NOTIFY_ID_BASE + slot, notification) } // 通知权限未授时静默
    }
}

/** 闹钟到点广播：直接发本地通知（不拉起进程级服务）。 */
class PreClassReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(EXTRA_NAME) ?: return
        PreClassAlarmScheduler.notify(
            context,
            slot = intent.getIntExtra(EXTRA_SLOT, 0),
            name = name,
            room = intent.getStringExtra(EXTRA_ROOM).orEmpty(),
            start = intent.getStringExtra(EXTRA_START).orEmpty(),
        )
    }

    companion object {
        const val EXTRA_NAME = "name"
        const val EXTRA_ROOM = "room"
        const val EXTRA_START = "start"
        const val EXTRA_SLOT = "slot"
    }
}

/** 开机完成：重新排今天的课前提醒（缓存数据，静默）。 */
class PreClassBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? com.jgcampus.JgApplication ?: return
        val pending = goAsync()
        app.syncScope.launch {
            try {
                val today = java.time.LocalDate.now()
                val caches = app.cache.loadCachedSemesters().mapNotNull { sem ->
                    runCatching { app.cache.load(sem) }.getOrNull()
                }
                val cached = MorningDigest.pickCache(caches, today) ?: return@launch
                PreClassAlarmScheduler.reschedule(
                    app,
                    cached.result.courses,
                    cached.weekDates,
                    runCatching { app.store.loadSkippedCourses() }.getOrDefault(emptySet()),
                    enabled = runCatching { app.store.loadPreClassReminder() }.getOrDefault(false),
                )
            } finally {
                pending.finish()
            }
        }
    }
}
