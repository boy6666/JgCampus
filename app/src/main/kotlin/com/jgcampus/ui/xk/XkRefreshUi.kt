/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jgcampus.ui.theme.TypeTokens
import com.jgcampus.ui.theme.semanticColors
import kotlinx.coroutines.delay

/**
 * 刷新节流冷却剩余秒数（null = 可刷新）。
 *
 * 每秒 tick 一次驱动倒计时文案；[lastRefreshAtMs] 变化时重启计时，
 * 页面销毁随 [LaunchedEffect] 一起取消（不留后台定时器）。
 * 只让调用方这一个小组件重组，不牵连整页。
 */
@Composable
internal fun rememberRefreshCooldown(lastRefreshAtMs: Long): Int? {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(lastRefreshAtMs) {
        while (true) {
            tick++
            if (XkRefreshGate(lastRefreshAtMs).canRefresh(System.currentTimeMillis())) break
            delay(1000L)
        }
    }
    return remember(lastRefreshAtMs, tick) {
        XkRefreshGate(lastRefreshAtMs).remainingSeconds(System.currentTimeMillis())
    }
}

/** 节流原因小字（教务红线，不解释用户会以为按钮坏了）。 */
internal const val RefreshThrottleReason =
    "60 秒内只能刷新一次：教务明文警告「脚本选课封系统」，高频刷新可能被判定异常"

/**
 * 刷新入口行（Task 15A.7）：冷却期**前置禁用**而不是点了再报错——
 * 冷却中显示「剩余 Ns 可刷新」倒计时 + 原因小字，可刷新时才可点。
 */
@Composable
internal fun XkRefreshRow(
    lastRefreshAtMs: Long,
    refreshing: Boolean,
    progressText: String?,
    errorText: String?,
    onRefresh: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sem = semanticColors()
    val remain = rememberRefreshCooldown(lastRefreshAtMs)
    val cooling = remain != null
    val enabled = !refreshing && !cooling
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = "拉取全部轮次数据",
                    onClick = onRefresh,
                )
                .semantics {
                    contentDescription = when {
                        refreshing -> "正在拉取全部轮次数据"
                        cooling -> "刷新已禁用，剩余 $remain 秒可刷新"
                        else -> "拉取全部轮次数据"
                    }
                }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    refreshing -> progressText ?: "拉取中…"
                    cooling -> "剩余 ${remain} 秒可刷新"
                    else -> "拉取全部轮次数据"
                },
                fontSize = TypeTokens.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) scheme.primary else scheme.onSurfaceVariant,
            )
        }
        if (cooling) {
            Text(
                RefreshThrottleReason,
                fontSize = TypeTokens.micro,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
        }
        errorText?.let {
            Text(
                it,
                fontSize = TypeTokens.labelLarge,
                color = sem.danger,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
