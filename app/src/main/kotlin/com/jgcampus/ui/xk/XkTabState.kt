/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.core.model.XkRound
import com.jgcampus.data.model.Course
import com.jgcampus.core.logic.sectionToGridRow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 选课搭建器首屏状态纯函数（Task 15A.4，PRD §2.20）。
 * UI 只消费这里的输出（状态门控/学分小计/冲突对），渲染细节在 XkTabScreen。
 */

/** 轮次三态门控。 */
enum class XkRoundPhase { NOT_STARTED, ONGOING, ENDED }

/** 轮次状态 + 倒计时文案（以教务服务器时间为锚，绝不用本机时间）。 */
data class XkRoundStatus(
    val phase: XkRoundPhase,
    val countdownText: String,
)

private val TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

/** 教务轮次起止时间无秒（"2026-12-21 12:00"），与服务器时间（有秒）分别解析。 */
private val TIME_FORMAT_NO_SEC = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun parseTime(text: String?): LocalDateTime? {
    if (text.isNullOrBlank()) return null
    val t = text.trim()
    return runCatching { LocalDateTime.parse(t, TIME_FORMAT) }
        .recoverCatching { LocalDateTime.parse(t, TIME_FORMAT_NO_SEC) }
        .getOrNull()
}

/**
 * 轮次状态推导：
 * - 服务器时间 < start → 未开始（倒计时「距开始」）；start ≤ 服务器时间 ≤ end → 进行中（「剩余」）；> end → 已结束；
 * - 服务器时间拿不到（离线/未拉）→ 回退「进入」列文案：「未开始」→ 未开始，否则按进行中处理
 *   （已结束无法从文案判定，宁可当作进行中让深链可点）。
 */
fun deriveRoundStatus(round: XkRound, serverTimeText: String?): XkRoundStatus {
    val start = parseTime(round.start)
    val end = parseTime(round.end)
    val now = parseTime(serverTimeText)
    if (now != null && start != null && end != null) {
        return when {
            now.isBefore(start) -> XkRoundStatus(
                XkRoundPhase.NOT_STARTED,
                "距开始 ${durationText(start, now)}",
            )
            now.isAfter(end) -> XkRoundStatus(XkRoundPhase.ENDED, "已结束")
            else -> XkRoundStatus(
                XkRoundPhase.ONGOING,
                "剩余 ${durationText(end, now)}",
            )
        }
    }
    return if (round.entryState.contains("未开始")) {
        XkRoundStatus(XkRoundPhase.NOT_STARTED, "未开始")
    } else {
        XkRoundStatus(XkRoundPhase.ONGOING, "进行中")
    }
}

/** 两个时刻的整段时长文案："2天3小时" / "5小时" / "不足1小时"。 */
private fun durationText(target: LocalDateTime, from: LocalDateTime): String {
    var minutes = java.time.Duration.between(from, target).toMinutes()
    if (minutes < 0) minutes = 0
    val days = minutes / (24 * 60)
    val hours = (minutes % (24 * 60)) / 60
    return when {
        days > 0 -> if (hours > 0) "${days}天${hours}小时" else "${days}天"
        hours > 0 -> "${hours}小时"
        else -> "不足1小时"
    }
}

/** 学分小计条目：某轮次已选学分 vs 上限（超限红字）。 */
data class XkCreditSubtotal(
    val roundId: Int,
    val roundName: String,
    val addedCredits: Double,
    val creditMax: Int,
) {
    val overLimit: Boolean get() = addedCredits > creditMax
    val label: String get() = "已选 $addedCredits/$creditMax 学分"
}

/** 已选课程班按轮次聚合小计（只列有已选的轮次，roundId 降序）。 */
fun creditSubtotals(
    rounds: List<XkRound>,
    selected: List<XkCourseClass>,
): List<XkCreditSubtotal> {
    if (selected.isEmpty()) return emptyList()
    return selected.groupBy { it.roundId }
        .map { (roundId, classes) ->
            val round = rounds.firstOrNull { it.id == roundId }
            XkCreditSubtotal(
                roundId = roundId,
                roundName = round?.name ?: "轮次 $roundId",
                addedCredits = classes.sumOf { it.credit },
                creditMax = round?.creditMax ?: 0,
            )
        }
        .sortedByDescending { it.roundId }
}

/** 冲突对（红边渲染参数）：firstId < secondId。 */
data class XkClashPair(val firstId: Int, val secondId: Int)

/**
 * 已选课程班两两求交：星期相同（day>0）× 节次段相交 × 周次相交。
 * 周次缺失（解析失败/待定）保守判冲突——宁可多提示不漏报。
 */
fun findClashPairs(classes: List<XkCourseClass>): List<XkClashPair> {
    val pairs = mutableListOf<XkClashPair>()
    for (i in classes.indices) {
        for (j in i + 1 until classes.size) {
            val a = classes[i]
            val b = classes[j]
            if (a.day <= 0 || a.day != b.day) continue
            val sectionsOverlap = a.startSection <= b.endSection && b.startSection <= a.endSection
            if (!sectionsOverlap) continue
            val weeksOverlap = a.weeks.isEmpty() || b.weeks.isEmpty() ||
                a.weeks.any { w -> b.weeks.contains(w) }
            if (!weeksOverlap) continue
            val (first, second) = if (a.id <= b.id) a.id to b.id else b.id to a.id
            pairs.add(XkClashPair(first, second))
        }
    }
    return pairs
}

/** 已选课程班 → 网格 Course（sections 用 sectionToGridRow 行号映射；周次空 = 每周）。 */
fun toGridCourse(cls: XkCourseClass): Course = Course(
    name = cls.baseName.ifEmpty { cls.name },
    teacher = cls.teacher,
    location = cls.room,
    campus = "",
    className = "",
    dayOfWeek = cls.day,
    sections = (sectionToGridRow(cls.startSection)..sectionToGridRow(cls.endSection)).toList(),
    weeks = cls.weeks,
    weeksText = if (cls.weeks.isEmpty()) "" else cls.weeksText,
    credit = cls.credit,
    type = "",
    rawTime = cls.timeText,
)

/**
 * 刷新节流门（Task 15A.7，PRD §2.20 红线）：手动刷新间隔 60s——教务明文警告
 * 「脚本选课封系统」，高频刷新可能被判定为异常行为。lastAttemptAtMs=0 表示从未刷过。
 */
data class XkRefreshGate(
    val lastAttemptAtMs: Long,
    val minIntervalMs: Long = 60_000L,
) {
    fun canRefresh(nowMs: Long): Boolean =
        lastAttemptAtMs <= 0L || nowMs - lastAttemptAtMs >= minIntervalMs

    /** 记录本次尝试（无论成功失败——防误判按尝试算）。 */
    fun record(nowMs: Long): XkRefreshGate = copy(lastAttemptAtMs = nowMs)

    /** 拦下时的剩余秒数（向上取整）；可刷新返回 null。 */
    fun remainingSeconds(nowMs: Long): Int? =
        if (canRefresh(nowMs)) null
        else {
            val remainMs = minIntervalMs - (nowMs - lastAttemptAtMs)
            (((remainMs + 999L) / 1000L)).toInt()
        }
}
