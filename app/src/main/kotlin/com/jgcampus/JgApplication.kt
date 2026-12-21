/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus

import android.app.Application
import android.content.Context
import com.jgcampus.app.vm.FileCookieJar
import com.jgcampus.core.net.JwClient
import com.jgcampus.data.cache.AdjustCache
import com.jgcampus.data.cache.ScheduleCache
import com.jgcampus.data.net.JgClient
import com.jgcampus.data.pref.SettingsStore
import com.jgcampus.ui.TabletUi
import com.jgcampus.ui.glass.Haptics
import com.jgcampus.ui.wallpaper.Wallpaper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 应用级依赖容器（单例），对齐 JgApplication 形状。 */
class JgApplication : Application() {

    lateinit var store: SettingsStore
        private set
    lateinit var cache: ScheduleCache
        private set
    /** 调停补课记录缓存（缓存②，PRD §2.11 补课实时课表）：diff 基线 + 渲染数据源。 */
    lateinit var adjustCache: AdjustCache
        private set
    lateinit var client: JgClient
        private set
    lateinit var jw: JwClient
        private set

    /** xyfw（校园服务在线）客户端：独立 CookieJar 分域（规格 §6b），电费等校园服务走它。 */
    lateinit var xyfw: com.jgcampus.core.net.XyfwClient
        private set

    /** 每日同步专用作用域（应用级）：切页不销毁。 */
    val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        CrashGuard.install(this)
        store = SettingsStore(applicationContext)
        cache = ScheduleCache(applicationContext)
        adjustCache = AdjustCache(applicationContext)
        Haptics.attach(applicationContext)
        Wallpaper.attach(applicationContext)
        TabletUi.attach(applicationContext)
        // 教务客户端：cookie 持久化到应用私有目录，重启可复用会话
        jw = JwClient(FileCookieJar(applicationContext))
        client = JgClient(jw)
        // xyfw 客户端：独立 cookie 文件，会话与教务互不污染、跨启动复用
        xyfw = com.jgcampus.core.net.XyfwClient(
            cookieJar = FileCookieJar(applicationContext, "xyfw_cookies.txt"),
        )
        // 调停补课后台轮询（2h 周期；KEEP 沿用既有计时）
        com.jgcampus.sync.AdjustPollWorker.schedule(this)
        // 每日课程摘要（开关默认关；UPDATE 原位更新不重置锚点）
        com.jgcampus.notify.MorningWorker.schedule(
            this,
            runCatching { store.loadMorningDigest() }.getOrDefault(false),
        )
        // 课前提醒：用本地缓存重排今天剩余的闹钟（重启/清后台后恢复）
        syncScope.launch {
            runCatching {
                val today = java.time.LocalDate.now()
                val caches = cache.loadCachedSemesters().mapNotNull { cache.load(it) }
                val cached = com.jgcampus.notify.MorningDigest.pickCache(caches, today) ?: return@launch
                com.jgcampus.notify.PreClassAlarmScheduler.reschedule(
                    this@JgApplication,
                    cached.result.courses,
                    cached.weekDates,
                    runCatching { store.loadSkippedCourses() }.getOrDefault(emptySet()),
                    runCatching { store.loadPreClassReminder() }.getOrDefault(false),
                )
            }
        }
    }

    companion object {
        lateinit var instance: JgApplication
            private set

        fun deps(context: Context): JgApplication =
            context.applicationContext as JgApplication
    }
}
