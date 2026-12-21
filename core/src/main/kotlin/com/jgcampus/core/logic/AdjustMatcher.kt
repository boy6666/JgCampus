/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

import com.jgcampus.core.model.AdjustRecord

/**
 * 调停补课记录 × 学生课程画像 匹配（补课实时课表 2026-12-21）。
 *
 * tbk 页为院级公告板（实测同页含 23/24/25 级多个教学班的记录），渲染前必须过滤出
 * 与登录学生相关的记录，否则满屏别人的课。双规则命中即算相关：
 * - 课程级：记录课程名主干（第一个括号前的文本）== 学生某门课名，且双方班号 token
 *   （"(N)班"）都存在时必须一致——1班/2班 不串；任一侧无班号不阻断（如合并班课名）
 * - 班级级：记录课程名包含学生班级画像的全部 token（如 "(24软件)"+"(2班)"）——
 *   Wdkc 课表不全（选课数据缺失）时按班级兜底
 */
object AdjustMatcher {

    /** 学生课程画像（Wdkc 课名 + 班级字段，均来自 app 层 Course）。 */
    data class StudentCourse(val name: String, val className: String)

    private val tokenRe = Regex("""\(([^)]+)\)""")
    private val banRe = Regex("""(\d+)班""")

    /** 班级画像 token 集合：" (24软件)(2班)" → {"(24软件)", "(2班)"}。 */
    fun classTokens(className: String): Set<String> =
        tokenRe.findAll(className).map { "(${it.groupValues[1]})" }.toSet()

    private fun banNo(s: String): String? = banRe.find(s)?.groupValues?.get(1)

    fun isPersonal(record: AdjustRecord, courses: List<StudentCourse>): Boolean {
        val name = record.courseName
        val base = name.substringBefore("(").trim()
        for (c in courses) {
            val courseName = c.name.trim()
            if (courseName.isEmpty() || base != courseName) continue
            val rb = banNo(name)
            val cb = banNo(c.className)
            if (rb == null || cb == null || rb == cb) return true
        }
        val tokens = courses.flatMap { classTokens(it.className) }.toSet()
        return tokens.isNotEmpty() && tokens.all { name.contains(it) }
    }

    /** 过滤出与该学生相关的记录（保持输入顺序）。 */
    fun personalRecords(records: List<AdjustRecord>, courses: List<StudentCourse>): List<AdjustRecord> =
        records.filter { isPersonal(it, courses) }
}
