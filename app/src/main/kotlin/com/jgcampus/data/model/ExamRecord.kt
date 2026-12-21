/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.model

import org.json.JSONObject
import java.time.LocalDateTime

/**
 * 考试信息记录（PC 端「考试信息查询」返回项）。
 * 本校不下发 jxlmc/zwh，场地名称已含楼栋（如 B11-212）；xqmc 为空时用 cdxqmc（场地校区）兜底。
 */
data class ExamRecord(
    val courseName: String, // 课程名称
    val examName: String,   // 考试名称
    val examTime: String,   // 考试时间，如 "2026-07-13(14:30-16:30)"
    val college: String,    // 开课学院
    val campus: String,     // 校区
    val building: String,   // 楼号（PC 接口不返回时为空）
    val roomType: String,   // 场地类别
    val location: String,   // 场地名称
    val seatNo: String,     // 座位号（本校不下发）
) {
    companion object {
        fun fromJson(json: JSONObject): ExamRecord = ExamRecord(
            courseName = json.optString("kcmc"),
            examName = json.optString("ksmc"),
            examTime = json.optString("kssj"),
            college = json.optString("kkxy"),
            campus = json.optString("xqmc").ifEmpty { json.optString("cdxqmc") },
            building = json.optString("jxlmc"),
            roomType = json.optString("cdlbmc"),
            location = json.optString("cdmc"),
            seatNo = json.optString("zwh"),
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("kcmc", courseName); put("ksmc", examName); put("kssj", examTime)
        put("kkxy", college); put("xqmc", campus); put("jxlmc", building)
        put("cdlbmc", roomType); put("cdmc", location); put("zwh", seatNo)
    }
}

/** 解析考试开始时间（格式 "2026-07-13(14:30-16:30)"）；无法解析返回 null。 */
fun parseExamStart(kssj: String): LocalDateTime? {
    val m = Regex("""(\d{4})-(\d{2})-(\d{2})\((\d{2}):(\d{2})""").find(kssj) ?: return null
    return try {
        LocalDateTime.of(
            m.groupValues[1].toInt(),
            m.groupValues[2].toInt(),
            m.groupValues[3].toInt(),
            m.groupValues[4].toInt(),
            m.groupValues[5].toInt(),
        )
    } catch (e: Exception) {
        null
    }
}

/** 考试倒计时文案：剩余 X 天/小时/分钟；已过（负值）返回 null 表示不显示。 */
fun examCountdownText(start: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): String? {
    val seconds = java.time.Duration.between(now, start).seconds
    if (seconds > 0) {
        val days = seconds / 86400
        val hours = seconds / 3600
        val minutes = seconds / 60
        return when {
            days > 0 -> "剩余 $days 天"
            hours > 0 -> "剩余 $hours 小时"
            else -> "剩余 $minutes 分钟"
        }
    }
    return null
}

/** 格式化考试日期，如 "2026-07-13"；解析失败原样返回。 */
fun formatExamDate(kssj: String): String {
    val m = Regex("""(\d{4})-(\d{2})-(\d{2})""").find(kssj) ?: return kssj
    return m.value
}
