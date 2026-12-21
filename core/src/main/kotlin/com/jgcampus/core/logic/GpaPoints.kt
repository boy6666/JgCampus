/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

import kotlin.math.pow

/**
 * 官方绩点折算（数据源：教务系统「绩点查询」页 ?c=Search&a=gpa 的说明原文，
 * 2026-12-20 实测抓取，与该页展示的总 GPA 口径一致）：
 *
 *   课程绩点 = 4 − 3×(100−X)²/1600（60≤X≤100）；100 分对应 4.0，60 分对应 1.0，60 分以下绩点 0。
 *   加权学分绩点 GPA = Σ(课程绩点×学分) ÷ Σ课程学分（结果四舍五入两位，由展示层处理）。
 *
 * 等级成绩（优/良/合格…）教务未给出折算规则 → 返回 null，
 * 调用方按「未知绩点不计学分、不进加权」的既有合同排除（GpaCalculator / computeGradeStats）。
 */
object GpaPoints {

    /** 百分制成绩字符串 → 绩点；非数字/域外（<0 或 >100）返回 null。60 以下返回 0.0。 */
    fun fromScore(score: String): Double? {
        val x = score.trim().toDoubleOrNull() ?: return null
        if (x < 0.0 || x > 100.0) return null
        if (x < 60.0) return 0.0
        return 4.0 - 3.0 * (100.0 - x).pow(2) / 1600.0
    }
}
