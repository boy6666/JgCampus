/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

import java.time.LocalTime

/** 摘要输入：当天要上的一节课（调用方已完成周次/星期/隐藏过滤与节次→时刻换算）。 */
data class DigestLesson(
    val name: String,
    val room: String,
    val start: LocalTime,   // 首节上课时刻（排序与展示用）
    val startSection: Int,  // 起始节（含午1=51/午2=52）
    val endSection: Int,
)

/** 通知文案（标题 + 正文）。 */
data class Digest(val title: String, val body: String)

/**
 * 每日课程摘要文案（PRD §2.13）：早晨推送「几节课 / 首课时间地点」。
 * 纯函数，节次→时刻换算由调用方负责（嘉庚作息表在 app 层维护）。
 */
object DigestBuilder {

    private val TIME_FMT = "%02d:%02d"

    /** 文案：有课 → 「今天共 N 节课 · 首课 HH:mm《课名》@教室」；无课/假期各有文案。 */
    fun build(lessons: List<DigestLesson>, isSchoolOff: Boolean = false): Digest {
        val body = if (lessons.isEmpty()) {
            if (isSchoolOff) "假期中，今天没有课" else "今天没有课，好好休息"
        } else {
            val sorted = lessons.sortedWith(compareBy({ it.start }, { it.startSection }, { it.name }))
            val total = lessons.sumOf { it.endSection - it.startSection + 1 }
            val first = sorted.first()
            val hm = TIME_FMT.format(first.start.hour, first.start.minute)
            "今天共 $total 节课 · 首课 $hm《${first.name}》@${first.room}"
        }
        return Digest(title = "今日课程", body = body)
    }

    /** 设置页条目摘要：开启显示推送时刻，关闭显示「已关闭」。 */
    fun settingSummaryText(enabled: Boolean, time: LocalTime): String =
        if (enabled) "每天 ${TIME_FMT.format(time.hour, time.minute)} 推送今日课程" else "已关闭"
}
