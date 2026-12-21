/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.model

/** 课程库一门课（`?c=Kc&a=index` 一行，2026-12-21 实测，Task 15A.0 ①）。 */
data class KcCourse(
    val code: String,        // 课程代码
    val name: String,        // 中文名称（可能与课程班主干名带括号后缀差异，匹配层归一）
    val credit: Double,
    val unit: String,        // 管理单位
    /** 指导版大纲链接（dgv2/dgv3，绝对相对路径 `/student/index.php?c=Kc&a=dgvN&kc_id=M`）。 */
    val syllabusUrls: List<String>,
)
