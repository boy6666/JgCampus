/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.model

/** 一节课（一次排课单元）：星期几 × 节次段 × 周次 × 地点 */
data class Course(
    val name: String,        // 课程名，如 "软件质量与测试"
    val clazz: String,       // 班级，如 "(24软件)(1班)"，可空
    val teacher: String,     // 教师
    val room: String,        // 教室，如 "主5#408"
    val day: Int,            // 星期几 1=周一..7=周日
    val startSection: Int,   // 起始节（1-14，含午1/午2）
    val endSection: Int,     // 结束节
    val weeks: List<Int>,    // 上课周次集合（解析单双周/多段后的具体周）
)

/** 学期信息 */
data class Semester(val id: String, val label: String)

/** 调停补课记录 */
data class AdjustRecord(
    val type: String,        // 调课/停课/补课
    val courseName: String,
    val teacher: String,
    val weekDesc: String,    // 调/停课周描述
    val day: String,         // 星期
    val section: String,     // 节次
    val date: String,        // 日期
    val room: String,
)

/** 考试安排 */
data class Exam(
    val name: String,
    val date: String,
    val day: String,
    val period: String,      // 考试时段
    val time: String,
    val room: String,
    val course: String,
    val status: String,
)

/** 成绩记录 */
data class Grade(
    val courseName: String,
    val credit: String,
    val score: String,
    val gradeLevel: String,  // 等级（优秀等，可空）
    val midterm: String,
    val finalExam: String,
)

/** 宿舍用电记录（xyfw /home/electric.html，Phase 9；一条 = 一个房间一天的用电）。 */
data class ElectricRecord(
    val room: String,          // 房间号（如 DEMO-0101）
    val date: String,          // YYYY-MM-DD
    val usageKwh: Double,      // 当日用量（度/吨）
    val usageFee: Double,      // 当日用量（元）
    val balance: Double,       // 缴费余额（元）
    val totalUsage: Double,    // 总用量（度/吨）
    val totalPurchase: Double, // 总购量（度/吨）
    val unitPrice: Double,     // 单价（元/度）
)
