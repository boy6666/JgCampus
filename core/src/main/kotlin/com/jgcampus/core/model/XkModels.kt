/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.model

/**
 * 选课轮次（`?c=Xk&a=index` 一行，2026-12-21 probe 契约，规格 v0.1 §2b）。
 * 状态门控由 UI 按 entryState + start/end + 服务器时间推导。
 */
data class XkRound(
    val id: Int,             // 详情/进入链接 id（进行中会换成 Random 系新 id）
    val name: String,        // 选课名称
    val major: String,       // 专业（"不限"=全校平台）
    val grade: String,       // 年级，如 2024
    val direction: String,   // 方向
    val creditMax: Int,      // 学分上限
    val result: String,      // 选课结果原文：未发布/…
    val roundRule: String,   // 轮次原则，如 "1 (随机筛选)"
    val start: String,       // 开始时间 "2026-12-21 12:00"
    val end: String,         // 结束时间
    val entryState: String,  // 进入列原文：未开始 / 进入（按钮「进 入」归一）
    /** 进入/详情入口相对 URL（"…c=Xk&a=view&id=N" 或进行中 "…a=Random&id=N"，2026-12-21 实测双态）。 */
    val entryUrl: String = "",
)

/** 课程班（轮次详情一行 + 折叠行备注），时间地点解析与课表同源格式。 */
data class XkCourseClass(
    val id: Int,             // 序号（轮次内全局连续 1..total，跨页不断号）
    val roundId: Int,
    val name: String,        // 完整名称（含分类标签尾巴）
    val baseName: String,    // 剥括号尾巴主干，送课程库匹配（Task 15A.3）
    val credit: Double,
    val hours: Int,          // 计划学时
    val weeksText: String,   // 起止周原文，如 "1-15"
    val teacher: String,
    val timeText: String,    // 上课时间地点原文，教室可"待定"
    val day: Int,            // 解析：1=周一..7=周日；无法解析=0
    val startSection: Int,
    val endSection: Int,
    val room: String,        // 可为 "待定"；无法解析=""
    val weeks: List<Int>,    // 解析自 timeText 周次段；无法解析=空
    val limit: Int,          // 限选人数
    /** 已报名人数（Random 进行中布局独有；view 未开始布局无此列 → -1 未知）。 */
    val enrolled: Int = -1,
    val note: String,        // 折叠行：备注信息
    val preKnowledge: String, // 折叠行：预前知识
    val limitDesc: String,   // 折叠行：限制描述
)

/** 轮次详情一页（30 条/页，`&page=` 实证）。 */
data class XkClassPage(
    val roundId: Int,
    val page: Int,
    val total: Int,          // p_total，全轮次总班数（如 188）
    val classes: List<XkCourseClass>,
)
