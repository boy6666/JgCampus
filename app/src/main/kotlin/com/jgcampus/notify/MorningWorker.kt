/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jgcampus.JgApplication
import com.jgcampus.app.MainActivity
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * 每日课程摘要推送（PRD §2.13）：每晨 07:30 一条「几节课 / 首课时间地点」。
 * - 开关默认关（按需开启）；关闭后 Worker 空转退出，WorkManager 作业随之取消；
 * - 数据全部来自本地缓存，无网络请求：无缓存/周次缺失/异常一律静默（不吵用户）；
 * - WorkManager 宽限执行，不做保活式激进策略（PRD 边界）。
 */
class MorningWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? JgApplication ?: return Result.success()
        if (!app.store.loadMorningDigest()) return Result.success()
        val today = LocalDate.now()
        val caches = app.cache.loadCachedSemesters().mapNotNull { sem ->
            runCatching { app.cache.load(sem) }.getOrNull()
        }
        val cached = MorningDigest.pickCache(caches, today) ?: return Result.success()
        val skipped = runCatching { app.store.loadSkippedCourses() }.getOrDefault(emptySet())
        val digest = MorningDigest.build(cached.result.courses, today, cached.weekDates, skipped)
            ?: return Result.success()
        notify(app, digest.title, digest.body)
        // 顺带把今天的课前提醒重排一遍（即使当天没同步，也保证提醒链不缺排）
        if (runCatching { app.store.loadPreClassReminder() }.getOrDefault(false)) {
            runCatching {
                PreClassAlarmScheduler.reschedule(
                    app, cached.result.courses, cached.weekDates, skipped, enabled = true,
                )
            }
        }
        return Result.success()
    }

    private fun notify(context: Context, title: String, text: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL_ID, "每日课程摘要", NotificationManager.IMPORTANCE_DEFAULT)
        manager.createNotificationChannel(channel)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_today)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching { manager.notify(NOTIFY_ID, notification) } // 通知权限未授时静默
    }

    companion object {
        val DIGEST_TIME: LocalTime = LocalTime.of(7, 30)
        private const val CHANNEL_ID = "morning_digest"
        private const val NOTIFY_ID = 1002
        private const val WORK_NAME = "morning_digest"

        /**
         * 按开关注册/取消每日作业。
         * - 开启：24h 周期，initialDelay 对齐下一个 07:30；UPDATE 原位更新（保留原锚点计时），
         *   每次启动重复调用不会重置推送时间；
         * - 关闭：取消作业。
         */
        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val now = java.time.LocalDateTime.now()
            var next = now.toLocalDate().atTime(DIGEST_TIME)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val delay = Duration.between(now, next)
            val request = PeriodicWorkRequestBuilder<MorningWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
