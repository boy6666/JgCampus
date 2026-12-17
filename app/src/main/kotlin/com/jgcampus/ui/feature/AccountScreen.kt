/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（包名替换、嘉庚教务
 * 数据源适配、文案与交互调整等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
package com.jgcampus.ui.feature

import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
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
import com.jgcampus.data.net.ZFClient
import com.jgcampus.ui.ScreenScaffold
import com.jgcampus.ui.glass.GlassDialog
import com.jgcampus.ui.settings.SettingsAccents
import com.jgcampus.ui.settings.SettingsEntryIcon
import com.jgcampus.ui.settings.SettingsMiuixRow
import com.jgcampus.ui.settings.SettingsCard
import com.jgcampus.ui.settings.SettingsPage
import com.jgcampus.ui.settings.copyToClipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 账号二级页：账号信息、教务系统地址（可复制）、退出登录。
 * 与设置主页同一 Miuix 设计语言（折叠顶栏 + 叠色图标分组卡）。
 */
@Composable
fun AccountScreen(
    app: JgApplication,
    onLogout: () -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    var username by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf(ZFClient.DEFAULT_BASE_URL) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        username = app.store.loadCredentials()?.username ?: ""
        baseUrl = app.store.loadBaseUrl() ?: ZFClient.DEFAULT_BASE_URL
    }

    // 二级页：隐藏玻璃底栏 + 玻璃对话框挂主窗口 overlay 槽
    ScreenScaffold(
        hideBottomBar = true,
        overlay = {
            GlassDialog(
                visible = showLogoutConfirm,
                onDismissRequest = { showLogoutConfirm = false },
                title = "退出登录",
                textString = "将清除本机保存的账号密码与登录状态，确定退出吗？",
                confirmText = "退出",
                onConfirm = {
                    showLogoutConfirm = false
                    // 先清本地凭据立即退出（不等服务器接口，避免假死）
                    CoroutineScope(Dispatchers.Main).launch {
                        app.store.clearCredentials()
                        onLogout()
                        // 后台通知服务器登出（失败静默）
                        CoroutineScope(Dispatchers.IO).launch {
                            runCatching { app.client.logout() }
                        }
                    }
                },
                dismissText = "取消",
                onDismiss = { showLogoutConfirm = false },
            )
        },
    ) {
        SettingsPage(title = "账号", onBack = onBack) {
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                SettingsMiuixRow(
                    title = if (username.isEmpty()) "未登录" else username,
                    summary = "广州航海学院 · 正方教务账号",
                    icon = MiuixIcons.Symbol.ContactsCircle.toImageVector(),
                    accent = SettingsAccents.Blue,
                    showChevron = false,
                )
                BasicComponent(
                    title = "教务系统地址",
                    summary = baseUrl,
                    startAction = {
                        SettingsEntryIcon(
                            MiuixIcons.Symbol.Link.toImageVector(),
                            SettingsAccents.Blue,
                        )
                    },
                    endActions = {
                        Icon(
                            MiuixIcons.Symbol.Copy.toImageVector(),
                            "复制",
                            Modifier.size(17.dp),
                            tint = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    },
                    onClick = {
                        ctx.copyToClipboard("教务系统地址", baseUrl)
                        Toast.makeText(ctx, "教务系统地址已复制", Toast.LENGTH_SHORT).show()
                    },
                )
            }

            Spacer(Modifier.height(16.dp))
            SettingsCard {
                BasicComponent(
                    title = "退出登录",
                    titleColor = BasicComponentDefaults.titleColor(
                        color = MiuixTheme.colorScheme.error,
                    ),
                    onClick = { showLogoutConfirm = true },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}