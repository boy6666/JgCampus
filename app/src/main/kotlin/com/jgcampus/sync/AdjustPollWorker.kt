/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.sync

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
import com.jgcampus.core.logic.AdjustDiff
import com.jgcampus.data.net.isNetworkError
import kotlinx.coroutines.runBlocking
import java.util.concurrent.TimeUnit

/** 调课通知文案构造（Worker 的可测纯逻辑部分）。 */
object AdjustNotify {

    /**
     * @return (标题, 正文)；摘要为空返回 null（不通知）。
     * 多条时正文取首条 + 计数，通知栏一屏放得下。
     */
    fun build(summaries: List<String>): Pair<String, String>? {
        if (summaries.isEmpty()) return null
        val text = if (summaries.size == 1) summaries[0]
        else "${summaries[0]} 等 ${summaries.size} 条变化"
        return "调课变化" to text
    }
}

/**
 * 调停补课后台轮询（规格 v1.1 Task 3.4）：每 2 小时抓一次，diff 出变化 → 本地通知。
 * - 与 DailySync.syncAdjust 共用同一份基线（SettingsStore.adjust_baseline_json），谁先抓到都行；
 * - 会话失效/网络错误静默退出（下次轮询再补），不吵用户；
 * - API 33+ 未授予通知权限时 notify() 静默失败，应用内提示条（Task 3.3）不受影响。
 */
class AdjustPollWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? JgApplication ?: return Result.success()
        val newRecords = runCatching { app.client.fetchAdjust() }.getOrNull() ?: return Result.success()
        val baseline = runCatching { app.adjustCache.load()?.records }
            .getOrNull()
            ?: runCatching { app.store.loadAdjustBaseline() }.getOrDefault(emptyList())
        val summaries = AdjustDiff.compute(baseline, newRecords)
        runCatching { app.adjustCache.save(newRecords) }
        // 应用在前台时 DailySync 已有提示条，这里只在后台静默路径上补通知
        AdjustNotify.build(summaries)?.let { (title, text) -> notify(app, title, text) }
        return Result.success()
    }

    private fun notify(context: Context, title: String, text: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL_ID, "调课变化", NotificationManager.IMPORTANCE_DEFAULT)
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
        runCatching { manager.notify(NOTIFY_ID, notification) } // 权限未授时静默
    }

    companion object {
        private const val CHANNEL_ID = "adjust_changes"
        private const val NOTIFY_ID = 1001
        private const val WORK_NAME = "adjust_poll"

        /** 应用启动时注册 2 小时周期轮询（KEEP：已存在则沿用，避免重置计时）。 */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AdjustPollWorker>(2, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request,
            )
        }
    }
}
