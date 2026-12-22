/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 语义色（Phase 1 视觉方向）：航海蓝唯一主色之外，收敛 4 个语义色 + 中性灰，
 * 浅深各一套。选课页状态/考核/冲突预检统一从这里取色，不再散落硬编码绿/橙。
 *
 * 每个语义色提供三件套：
 * - 主色（[success]/[warning]/[danger]/[info]）——用于图标或强调文字；
 * - 实底白字场景的 on 色（[onSuccess] 等）——「进行中」等实底胶囊；
 * - 容器淡底 + 深色文字（[successContainer]/[onSuccessContainer] 等）——「浅底+深字」三重编码。
 */
data class SemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
    val onNeutralContainer: Color,
)

// 语义色浅色：success 青碧绿 / warning 沙金 / danger 绯红(=M3 error) / info 海蓝(=primary)。
private val LightSemanticColors = SemanticColors(
    success = Color(0xFF0B7A66),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFD3EFE8),
    onSuccessContainer = Color(0xFF0A4A3E),
    warning = Color(0xFFA05A00),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFDEBD0),
    onWarningContainer = Color(0xFF5C3A00),
    danger = Color(0xFFB3261E),
    onDanger = Color(0xFFFFFFFF),
    dangerContainer = Color(0xFFF9DEDC),
    onDangerContainer = Color(0xFF410E0B),
    info = Seed,
    onInfo = Color(0xFFFFFFFF),
    infoContainer = Color(0xFFD5E8FA),
    onInfoContainer = Color(0xFF002B4E),
    neutral = Color(0xFF6B6B6B),
    neutralContainer = Color(0xFFEDEDED),
    onNeutralContainer = Color(0xFF3A3A3A),
)

private val DarkSemanticColors = SemanticColors(
    success = Color(0xFF4FD1B5),
    onSuccess = Color(0xFF00332B),
    successContainer = Color(0xFF143D35),
    onSuccessContainer = Color(0xFFB6F0E4),
    warning = Color(0xFFF0B357),
    onWarning = Color(0xFF3D2700),
    warningContainer = Color(0xFF4A320A),
    onWarningContainer = Color(0xFFFFE3B3),
    danger = Color(0xFFFFB4AB),
    onDanger = Color(0xFF690005),
    dangerContainer = Color(0xFF8C1D18),
    onDangerContainer = Color(0xFFF9DEDC),
    info = Seed,
    onInfo = Color(0xFF00324F),
    infoContainer = Color(0xFF0B3D5E),
    onInfoContainer = Color(0xFFC5E4FF),
    neutral = Color(0xFF9A9A9A),
    neutralContainer = Color(0xFF2B2B2B),
    onNeutralContainer = Color(0xFFD6D6D6),
)

/** 当前有效主题下的语义色（跟随系统/壁纸深浅，与 [appCardBase] 同一判定口径）。 */
@Composable
fun semanticColors(): SemanticColors =
    if (isSystemInDarkTheme()) DarkSemanticColors else LightSemanticColors

/** 圆角令牌（收敛 5 档 + 胶囊）。 */
object RadiusTokens {
    val xs = 6.dp      // 徽标
    val sm = 10.dp     // chips / 输入框
    val md = 16.dp     // 卡片
    val lg = 20.dp     // 玻璃长卡 / 课表容器
    val pill = 999.dp  // 状态胶囊 / 主 CTA
}

/** 间距（4dp 基准节奏）。 */
object SpacingTokens {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/** 字号阶梯。 */
object TypeTokens {
    val display = 28.sp
    val titleLarge = 24.sp
    val titleMedium = 16.sp
    val bodyLarge = 14.sp
    val bodyMedium = 13.sp
    val labelLarge = 12.sp
    val micro = 11.sp
}
