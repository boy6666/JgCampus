/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（包名替换、嘉庚教务
 * 数据源适配、文案与交互调整等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
package com.jgcampus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.JgApplication
import com.jgcampus.app.ui.LoginScreen
import com.jgcampus.app.vm.AppViewModel
import com.jgcampus.app.vm.UiState
import com.jgcampus.CrashGuard
import com.jgcampus.ui.exams.ExamPageCache
import com.jgcampus.ui.glass.GlassDialog
import com.jgcampus.ui.glass.LocalAppBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.jgcampus.ui.schedule.SchedulePageCache
import com.jgcampus.ui.sync.DailySync
import com.jgcampus.data.net.isNetworkError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 应用根（嘉庚版）：恢复会话 → 登录页或主界面。
 *
 * 有本地课表缓存直接进门看旧数据，「课表+周次日期+考试+成绩」的合并同步由
 * [DailySync] 在应用级作用域跑；只有「一点数据都没有」才联网探活会话。
 * 更新中心/开屏广告为 GzmtuView 专属功能，不移植。
 */
@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val app = JgApplication.deps(ctx)
    var restoring by remember { mutableStateOf(true) }
    var loggedIn by remember { mutableStateOf(false) }
    var restoringHint by remember { mutableStateOf("正在启动…") }
    var reloginHint by remember { mutableStateOf<String?>(null) }
    var openSettingsRequest by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val cache = app.cache
        val freshToday = cache.hasFreshCacheToday()
        restoringHint = if (freshToday) "正在加载本地课表…" else "今日首次打开，正在获取最新数据…"
        loggedIn = runCatching {
            when {
                freshToday || cache.hasAnyCache() -> true
                else -> trySession(app)
            }
        }.getOrDefault(false)
        restoring = false
    }

    // 上次崩溃日志展示
    var lastCrash by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(loggedIn) {
        if (loggedIn) {
            DailySync.start(app)
            val f = CrashGuard.lastCrashFile(app)
            if (f.exists()) {
                lastCrash = runCatching { f.readText() }.getOrNull()
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        when {
            restoring -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(
                    restoringHint,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            !loggedIn -> {
                // 扫码 + 账密兜底登录页：登录完成走驻留信号 loginSuccess（不再匹配
                // state 字符串——StateFlow 合并会把「登录成功」吞掉，2026-12-19 卡登录页根因）
                val vm = remember { AppViewModel(ctx, app.jw) }
                LaunchedEffect(vm) {
                    vm.loginSuccess.collect { ok ->
                        if (ok) {
                            reloginHint = null
                            loggedIn = true
                        }
                    }
                }
                LoginScreen(vm, app.store)
            }
            else -> MainTabs(
                onLogout = {
                    CoroutineScope(Dispatchers.Main).launch {
                        app.store.clearCredentials()
                    }
                    DailySync.cancel()
                    SchedulePageCache.reset()
                    ExamPageCache.reset()
                    (app.jw.cookieJar as? com.jgcampus.app.vm.FileCookieJar)?.clear()
                    loggedIn = false
                },
                onRelogin = {
                    DailySync.cancel()
                    SchedulePageCache.errorState.value = null
                    reloginHint = "教务系统会话已失效，请重新登录"
                    loggedIn = false
                },
                openSettingsRequest = openSettingsRequest,
                onSettingsRequestHandled = { openSettingsRequest = 0 },
            )
        }

        // 崩溃日志对话框必须最后组合才绘制在内容之上
        lastCrash?.let { stack ->
            val crashHost = remember { PageHost() }
            val surfaceColor = MaterialTheme.colorScheme.surface
            val crashBackdrop = rememberCanvasBackdrop {
                drawRect(surfaceColor)
            }
            CompositionLocalProvider(
                LocalPageHost provides crashHost,
                LocalAppBackdrop provides crashBackdrop,
            ) {
                GlassDialog(
                    visible = true,
                    onDismissRequest = {
                        CrashGuard.clear(app)
                        lastCrash = null
                    },
                    title = "检测到上次异常退出",
                    text = {
                        Text(
                            stack.take(1800),
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.75f),
                        )
                    },
                    confirmText = "复制日志",
                    onConfirm = {
                        runCatching {
                            val cm = app.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", lastCrash ?: ""))
                        }
                        CrashGuard.clear(app)
                        lastCrash = null
                    },
                )
            }
        }
    }
}

/**
 * 无缓存时（新装/清数据）联网探活会话：轻量请求学期列表，成功即放行进门。
 */
private suspend fun trySession(app: JgApplication): Boolean =
    try {
        app.client.fetchSemesters()
        true
    } catch (e: Exception) {
        !isNetworkError(e)
    }
