/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（包名替换、嘉庚教务
 * 数据源适配、文案与交互调整等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
package com.jgcampus.ui.feature

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.jgcampus.data.pref.ScheduleDisplayPrefs
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jgcampus.JgApplication
import com.jgcampus.core.logic.DigestBuilder
import com.jgcampus.notify.MorningWorker
import com.jgcampus.ui.ScreenScaffold
import com.jgcampus.ui.schedule.SchedulePageCache
import com.jgcampus.widget.WidgetPusher
import com.jgcampus.ui.glass.GlassDialog
import com.jgcampus.ui.glass.Haptics
import com.jgcampus.ui.glass.LiquidGlassSwitch
import com.jgcampus.ui.settings.SettingsCard
import com.jgcampus.ui.settings.SettingsPage
import com.jgcampus.ui.settings.settingsCardBase
import com.jgcampus.ui.settings.SettingsSectionTitle
import top.yukonga.miuix.kmp.basic.BasicComponent

/**
 * 「功能」二级页：体验分区（课表显示学生姓名 / 显示考试倒计时 等开关）+ Beta 分区。
 * 与设置主页同一 Miuix 设计语言（折叠顶栏 + 分组卡开关行）。
 */
@Composable
fun FeatureDisplayScreen(
    app: JgApplication,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheduleDisplayPrefs = remember { ScheduleDisplayPrefs(ctx.applicationContext) }
    var loaded by remember { mutableStateOf(false) }
    var showGridLines by remember { mutableStateOf(false) }
    var showStudentName by remember { mutableStateOf(false) }
    var showTeacherName by remember { mutableStateOf(true) }
    var showExamCountdown by remember { mutableStateOf(true) }
    var showCancelled by remember { mutableStateOf(true) }
    var preferHttps by remember { mutableStateOf(true) }
    var autoCheckUpdate by remember { mutableStateOf(true) }
    var holidayAdjust by remember { mutableStateOf(false) }
    var hapticFeedback by remember { mutableStateOf(false) }
    var morningDigest by remember { mutableStateOf(false) }
    var preClassReminder by remember { mutableStateOf(false) }

    // API 33+ 通知权限请求（开启每日摘要时触发；结果不影响开关状态）
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    // 重启确认（preferHttps 需要重建界面生效）
    var restartPromptFor by remember { mutableStateOf<String?>(null) }
    var confirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        showGridLines = app.store.loadShowGridLines()
        showStudentName = app.store.loadShowStudentName()
        showTeacherName = app.store.loadShowTeacherName()
        showExamCountdown = app.store.loadShowExamCountdown()
        preferHttps = app.store.loadPreferHttps()
        autoCheckUpdate = app.store.loadAutoCheckUpdate()
        holidayAdjust = app.store.loadHolidayAdjust()
        hapticFeedback = app.store.loadHapticFeedback()
        morningDigest = app.store.loadMorningDigest()
        preClassReminder = app.store.loadPreClassReminder()
        loaded = true
    }

    // 二级页：隐藏玻璃底栏 + 玻璃对话框挂主窗口 overlay 槽
    ScreenScaffold(
        hideBottomBar = true,
        overlay = {
            GlassDialog(
                visible = confirmDialog,
                onDismissRequest = { confirmDialog = false },
                title = "重启生效",
                textString = "该设置（${restartPromptFor ?: ""}）需要重启软件后才会生效。",
                confirmText = "立即重启",
                onConfirm = {
                    confirmDialog = false
                    val act = ctx as? Activity
                    if (act != null) {
                        act.recreate()
                    } else {
                        Toast.makeText(ctx, "已保存，重启后生效", Toast.LENGTH_SHORT).show()
                    }
                },
                dismissText = "稍后",
                onDismiss = { confirmDialog = false },
            )
        },
    ) {
        SettingsPage(title = "功能", onBack = onBack) {
            Spacer(Modifier.height(8.dp))
            SettingsSectionTitle("体验")
            SettingsCard {
                ToggleRow(
                    title = "课表显示课程定位辅助线",
                    subtitle = "关闭后不显示课程之间的分界线",
                    value = showGridLines,
                    loaded = loaded,
                    onChanged = {
                        showGridLines = it
                        app.store.saveShowGridLines(it)
                    },
                )
                ToggleRow(
                    title = "课表显示学生姓名",
                    subtitle = "关闭后课表页仅显示周次，不显示姓名",
                    value = showStudentName,
                    loaded = loaded,
                    onChanged = {
                        showStudentName = it
                        app.store.saveShowStudentName(it)
                    },
                )
                ToggleRow(
                    title = "课表显示任课老师姓名",
                    subtitle = "关闭后课表仅显示课程名称和上课地点",
                    value = showTeacherName,
                    loaded = loaded,
                    onChanged = {
                        showTeacherName = it
                        app.store.saveShowTeacherName(it)
                    },
                )
                ToggleRow(
                    title = "显示考试倒计时",
                    subtitle = "关闭后考试卡片不显示剩余时间",
                    value = showExamCountdown,
                    loaded = loaded,
                    onChanged = {
                        showExamCountdown = it
                        app.store.saveShowExamCountdown(it)
                    },
                )
                ToggleRow(
                    title = "课表显示停课安排",
                    subtitle = "调停补课检测到停课时：开启=被停的课置灰显示，关闭=完全隐藏",
                    value = showCancelled,
                    loaded = loaded,
                    onChanged = {
                        showCancelled = it
                        scheduleDisplayPrefs.save(it)
                    },
                )
                ToggleRow(
                    title = "交互触感",
                    subtitle = "按钮按动、开关翻转、底部标签页切换、周次滑块跨档时给出轻微振动反馈（立即生效）",
                    value = hapticFeedback,
                    loaded = loaded,
                    onChanged = {
                        hapticFeedback = it
                        app.store.saveHapticFeedback(it)
                        // 写穿到全局触感通道：无需重启，下一次交互即生效
                        Haptics.enabled = it
                    },
                )
                ToggleRow(
                    title = "优先使用 https 通道",
                    subtitle = "关闭后优先使用 http 通道，连接失败时自动改用 https（需重启生效）",
                    value = preferHttps,
                    loaded = loaded,
                    onChanged = {
                        preferHttps = it
                        app.store.savePreferHttps(it)
                        restartPromptFor = "优先使用 https 通道"
                        confirmDialog = true
                    },
                )
                ToggleRow(
                    title = "自动检查更新",
                    subtitle = "每次启动时查询 GitHub Releases；关闭后不再自动检查，" +
                        "仍可在「关于 → 检查更新」手动检查",
                    value = autoCheckUpdate,
                    loaded = loaded,
                    onChanged = {
                        autoCheckUpdate = it
                        app.store.saveAutoCheckUpdate(it)
                    },
                )
            }

            Spacer(Modifier.height(16.dp))
            SettingsSectionTitle("提醒")
            SettingsCard {
                ToggleRow(
                    title = "每日课程摘要",
                    subtitle = DigestBuilder.settingSummaryText(morningDigest, MorningWorker.DIGEST_TIME),
                    value = morningDigest,
                    loaded = loaded,
                    onChanged = { next ->
                        morningDigest = next
                        app.store.saveMorningDigest(next)
                        MorningWorker.schedule(ctx, next)
                        // API 33+ 通知权限：开启时顺带请求（拒绝则通知静默失败，开关保持开）
                        if (next && Build.VERSION.SDK_INT >= 33) {
                            val granted = ContextCompat.checkSelfPermission(
                                ctx, Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                ToggleRow(
                    title = "课前 15 分钟提醒",
                    subtitle = "当天有课时在开课前 15 分钟本地提醒（重启后自动恢复）",
                    value = preClassReminder,
                    loaded = loaded,
                    onChanged = { next ->
                        preClassReminder = next
                        app.store.savePreClassReminder(next)
                        if (next && Build.VERSION.SDK_INT >= 33) {
                            val granted = ContextCompat.checkSelfPermission(
                                ctx, Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        // 立即按当前页面缓存重排/清空，不必等下次同步
                        com.jgcampus.notify.PreClassAlarmScheduler.reschedule(
                            ctx,
                            SchedulePageCache.coursesState.value,
                            SchedulePageCache.weekDatesState.value,
                            app.store.loadSkippedCourses(),
                            next,
                        )
                    },
                )
            }

            Spacer(Modifier.height(16.dp))
            SettingsSectionTitle("Beta")
            SettingsCard {
                ToggleRow(
                    title = "节假日调休（Beta）",
                    subtitle = "按官方放假与调休安排重排课表：放假日课程置灰，补班日显示被调走那天的课（需重启生效）",
                    value = holidayAdjust,
                    loaded = loaded,
                    onChanged = {
                        holidayAdjust = it
                        app.store.saveHolidayAdjust(it)
                        // 小部件按推送快照自行重排：立刻用页面缓存重推一次，
                        // 不必等课表页重建（用户此刻很可能停在设置页）
                        WidgetPusher.push(
                            ctx,
                            SchedulePageCache.coursesState.value,
                            SchedulePageCache.weekDatesState.value,
                            SchedulePageCache.courseColorIndexState.value,
                            app.store.loadSkippedCourses(),
                            it,
                        )
                        restartPromptFor = "节假日调休（Beta）"
                        confirmDialog = true
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    value: Boolean,
    loaded: Boolean,
    onChanged: (Boolean) -> Unit,
) {
    BasicComponent(
        title = title,
        summary = subtitle,
        endActions = {
            if (loaded) {
                LiquidGlassSwitch(
                    checked = value,
                    onCheckedChange = onChanged,
                    // 开关折射所在分组卡片色，避免捕获层自采样
                    backdropColor = settingsCardBase(),
                )
            }
        },
    )
}