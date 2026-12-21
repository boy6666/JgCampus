/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.model

/** 「六、考核要求」表一行（Task 15A.2）。 */
data class AssessmentComponent(
    val component: String, // 构成：出勤/平时/期中/期末
    val mode: String,      // 方式：闭卷/开卷/考查/论文…；可空
    val percent: Int,      // 比例（%）
    val duration: String,  // 时长原文，如 "90分钟"；可空
    val standard: String,  // 标准原文（作业与课堂表现/课程论文…）；可空
)

/** 执行大纲版本（同课多版本全关联，正文拉取见 Task 15A.3）。 */
data class SyllabusVersion(
    val title: String,
    val url: String,
)
