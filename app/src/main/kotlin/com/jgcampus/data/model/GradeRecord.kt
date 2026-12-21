/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.model

import org.json.JSONObject

/** 成绩记录（手机版成绩接口返回项）。 */
data class GradeRecord(
    val courseCode: String, // 课程号
    val courseName: String, // 课程名称
    val score: String,      // 成绩（"85"、"优秀"、"无" 等）
    val credit: Double,     // 学分
    val gradePoint: String, // 绩点（"3.5"、"无"）
    val examNature: String, // 考试性质
    val courseNature: String, // 课程性质
    val scoreNote: String,  // 成绩备注
    val teacher: String,    // 教师姓名
) {
    /** 绩点数值（无法解析返回 null）。 */
    val gpaValue: Double?
        get() = gradePoint.toDoubleOrNull()

    /**
     * 挂科判定：成绩低于 50 分，或成绩注明「不及格」。
     * 挂科课程不产生学分，统计时整条排除（总学分与加权绩点的分母都不含它）。
     */
    val failed: Boolean
        get() {
            val s = score.trim()
            if (s == "不及格") return true
            return s.toDoubleOrNull()?.let { it < 50.0 } == true
        }

    companion object {
        fun fromJson(json: JSONObject): GradeRecord = GradeRecord(
            courseCode = json.optString("kch"),
            courseName = json.optString("kcmc"),
            score = json.optString("cj"),
            credit = json.optString("xf").toDoubleOrNull() ?: 0.0,
            gradePoint = json.optString("jd"),
            examNature = json.optString("ksxz"),
            courseNature = json.optString("kcxzmc"),
            scoreNote = json.optString("cjbz"),
            teacher = json.optString("jsxm"),
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("kch", courseCode); put("kcmc", courseName); put("cj", score)
        put("xf", credit.toString()); put("jd", gradePoint)
        put("ksxz", examNature); put("kcxzmc", courseNature)
        put("cjbz", scoreNote); put("jsxm", teacher)
    }
}

/** 成绩统计。 */
data class GradeStats(val totalCredits: Double, val avgGpa: Double)

/** 计算成绩统计：总学分 + 学分加权平均绩点（挂科课程不计学分，也不进绩点加权）。 */
fun computeGradeStats(records: List<GradeRecord>): GradeStats {
    var credits = 0.0
    var weighted = 0.0
    for (r in records) {
        if (r.failed) continue
        // 成绩页无绩点列（绩点恒空）：百分制按教务绩点页官方公式折算，等级制不计
        val g = r.gpaValue ?: com.jgcampus.core.logic.GpaPoints.fromScore(r.score)
        if (g != null && r.credit > 0) {
            credits += r.credit
            weighted += g * r.credit
        }
    }
    return GradeStats(
        totalCredits = credits,
        avgGpa = if (credits > 0) weighted / credits else 0.0,
    )
}
