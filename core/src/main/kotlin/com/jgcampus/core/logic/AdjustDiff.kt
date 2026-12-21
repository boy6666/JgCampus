/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

import com.jgcampus.core.model.AdjustRecord

/**
 * 调停补课 diff（规格 v1.1 Task 3.2）。
 *
 * 记录身份 = type + 课程班名称 + 周 + 星期 + 节次 + 日期（教室/教师变更仍是同一条记录）。
 * - 旧记录为空（首基线）→ 返回空：首次抓到的全量当作基线，不轰炸通知；
 * - 新增（旧无此身份）→ 通知；
 * - 变更（身份相同但教师/教室不同）→ 通知；
 * - 消失（旧有新无）→ 不通知：补课完成/记录过期是常态，勿扰。
 */
object AdjustDiff {

    private fun keyOf(r: AdjustRecord): String =
        "${r.type}|${r.courseName}|${r.weekDesc}|${r.day}|${r.section}|${r.date}"

    /** 需通知的中文摘要列表。 */
    fun compute(old: List<AdjustRecord>, new: List<AdjustRecord>): List<String> {
        if (old.isEmpty()) return emptyList()
        val oldByKey = old.associateBy { keyOf(it) }
        val out = mutableListOf<String>()
        for (r in new) {
            val prev = oldByKey[keyOf(r)]
            when {
                prev == null -> out.add(
                    "${r.weekDesc} ${r.day} ${r.section} ${r.courseName} " +
                        "${if (r.type == "补课") "新增补课" else "新增${r.type}"}：教室 ${r.room}" +
                        if (r.date.isNotBlank()) "（${r.date}）" else "",
                )
                prev.teacher != r.teacher || prev.room != r.room -> out.add(
                    "${r.weekDesc} ${r.day} ${r.section} ${r.courseName} " +
                        buildString {
                            if (prev.teacher != r.teacher) append("教师调整：${prev.teacher} → ${r.teacher}")
                            if (prev.room != r.room) {
                                if (isNotEmpty()) append("，")
                                append("教室调整：${prev.room} → ${r.room}")
                            }
                        },
                )
            }
        }
        return out
    }
}
