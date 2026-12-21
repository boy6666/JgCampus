/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.notify

import com.jgcampus.core.logic.DigestLesson
import java.time.LocalDateTime

/** 课前提醒触发时刻计算（纯函数）。 */
object PreClassAlarm {

    /** 提前量：开课前 15 分钟。 */
    const val LEAD_MINUTES = 15L

    /**
     * 今日课 → (触发时刻, 课程) 列表：触发点 = 开课 − 15 分钟。
     * 已开课或触发点已过（错过窗口）的不排；按触发时刻升序。
     */
    fun triggers(
        lessons: List<DigestLesson>,
        now: LocalDateTime,
    ): List<Pair<LocalDateTime, DigestLesson>> = lessons
        .map { lesson -> now.toLocalDate().atTime(lesson.start).minusMinutes(LEAD_MINUTES) to lesson }
        .filter { (at, _) -> at.isAfter(now) }
        .sortedBy { (at, _) -> at }
}
