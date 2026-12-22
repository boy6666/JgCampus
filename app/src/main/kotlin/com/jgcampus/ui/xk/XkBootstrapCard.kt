/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jgcampus.ui.glass.PageGlassCard
import com.jgcampus.ui.theme.RadiusTokens
import com.jgcampus.ui.theme.TypeTokens
import com.jgcampus.ui.theme.semanticColors

/**
 * 首次拉取引导卡（Task 15A.7，PRD §2.20）：未拉数据时引导全量拉取
 * （课程班 7 页 + 大纲 n/188 进度），完成后离线可用；刷新受 60s 节流门约束。
 * 视觉规范：玻璃容器卡 + primary 实底胶囊主 CTA。
 *
 * 节流（第二轮）：冷却期由本卡自己每秒 tick 算倒计时——按钮前置禁用 + 显示
 * 「剩余 Ns 可刷新」+ 原因小字，不再「点了才报错」；倒计时状态只让本卡重组。
 */
@Composable
fun XkBootstrapCard(
    progressText: String?,
    /** 上次刷新尝试的时间戳（0=从未刷新）：用于算 60s 冷却倒计时。 */
    lastRefreshAtMs: Long,
    errorText: String?,
    busy: Boolean,
    onStart: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sem = semanticColors()
    val remain = rememberRefreshCooldown(lastRefreshAtMs)
    val cooling = remain != null
    val enabled = !busy && !cooling
    PageGlassCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "搭建你的下学期课表",
                fontSize = TypeTokens.titleMedium,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "首次拉取会读取全部选课轮次的课程班（创新创业/通识/技能/专业，各约 7 页）" +
                    "与执行大纲，之后离线可用；拉取一次即可，手动刷新限 60 秒一次。",
                fontSize = TypeTokens.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(RadiusTokens.pill))
                    .background(if (enabled) scheme.primary else sem.neutralContainer)
                    .clickable(
                        enabled = enabled,
                        role = Role.Button,
                        onClickLabel = "拉取全部轮次数据",
                        onClick = onStart,
                    )
                    .semantics {
                        contentDescription = when {
                            busy -> "正在拉取全部轮次数据"
                            cooling -> "刷新已禁用，剩余 $remain 秒可刷新"
                            else -> "拉取全部轮次数据"
                        }
                    }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when {
                        busy -> progressText ?: "拉取中…"
                        cooling -> "剩余 ${remain} 秒可刷新"
                        else -> "拉取全部轮次数据"
                    },
                    fontSize = TypeTokens.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) scheme.onPrimary else sem.onNeutralContainer,
                )
            }
            if (cooling) {
                Spacer(Modifier.height(10.dp))
                Text(
                    RefreshThrottleReason,
                    fontSize = TypeTokens.micro,
                    color = scheme.onSurfaceVariant,
                )
            }
            errorText?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, fontSize = TypeTokens.labelLarge, color = sem.danger)
            }
        }
    }
}
