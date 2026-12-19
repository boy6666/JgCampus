/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（包名替换、嘉庚教务
 * 数据源适配、文案与交互调整等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
package com.jgcampus.data.model

/**
 * 学年学期（嘉庚教务 tm_id 编码：学年起始年 + 学期序号）。
 * 20261 = 2026-2027 学年第一学期；tmId 数值顺序天然等于学期时间顺序
 * （20252 < 20261 < 20262 < 20271），正方 xnm/xqm 翻译层已删（2026-12-19 Phase 3.6A）。
 */
data class Semester(val tmId: String) {

    /** 学年起始年（tmId 前 4 位，如 "2026"）。 */
    val yearStart: String
        get() = if (tmId.length >= 4) tmId.take(4) else ""

    /** 学期序号（tmId 第 5 位起："1"=第1学期，"2"=第2学期，预留 "3"=短学期）。 */
    val termNo: String
        get() = if (tmId.length > 4) tmId.drop(4) else ""

    val yearRange: String
        get() {
            val start = yearStart.toIntOrNull() ?: 0
            return "$start-${start + 1}"
        }

    val label: String
        get() = "$yearRange 第${termNo}学期"

    /** 仅第1/2学期。第3学期（序号 3）是教务预留的短学期，不进课表、考试与成绩。 */
    val isStandard: Boolean
        get() = termNo == "1" || termNo == "2"

    /** 学期时间序号：直接取 tmId 数值（非法格式为 0，排序沉底）。 */
    val rank: Int
        get() = tmId.toIntOrNull() ?: 0
}
