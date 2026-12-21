/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.net

import com.jgcampus.data.cache.ScheduleCache
import com.jgcampus.data.model.GpaTrend
import com.jgcampus.data.model.GpaTrendBuilder
import com.jgcampus.data.model.Semester

/**
 * 绩点走势装载（成绩页走势卡数据源）：
 * 全学期（时间升序）成绩 → 逐学期组装。缓存优先，缺缓存的学期联网补并写回；
 * 单学期失败静默跳过（该学期为断点，对齐 APP_FLOW「考试/成绩失败为设计内静默降级」）。
 *
 * 绩点数值本身来自页面 jd（现恒空 → 全断点占位）；接入点见 [GpaTrendBuilder]。
 */
object GpaTrendLoader {

    suspend fun load(semesters: List<Semester>, cache: ScheduleCache, client: JgClient): GpaTrend? {
        // 时间升序（旧→新）；第3学期为教务预留短学期，不进成绩
        val asc = semesters.sortedBy { it.rank }.filter { it.isStandard }
        if (asc.isEmpty()) return null
        val gradesPerTerm = asc.map { sem ->
            val cached = runCatching { cache.loadGrades(sem) }.getOrNull()?.items
            if (!cached.isNullOrEmpty()) {
                cached
            } else {
                val fetched = runCatching { client.fetchGrades(sem) }.getOrNull()
                if (!fetched.isNullOrEmpty()) {
                    runCatching { cache.saveGrades(sem, fetched) }
                    fetched
                } else {
                    emptyList()
                }
            }
        }
        return GpaTrendBuilder.build(asc.map { it.tmId }, gradesPerTerm)
    }
}
