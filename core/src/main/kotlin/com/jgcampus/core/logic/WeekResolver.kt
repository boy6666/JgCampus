/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 周次三级兜底链（规格 v1.1 §2.2）。
 *
 * 首页权威值（教务登录页「本学期第N周」，服务器计算、假期自动跳过）永远最优先；
 * 拉取失败沿用上次权威缓存；缓存也没有才用固定开学日推算（不知假期，仅兜底）。
 */
object WeekResolver {

    /** 合理学期周数上限。 */
    private const val MAX_WEEK = 30

    /**
     * @param fetched  本次首页拉取的权威周次（null = 拉取失败/无标记）
     * @param cached   上次权威缓存值（null = 无）
     * @param fallback 固定开学日推算值（null = 无开学日期）
     */
    fun resolve(fetched: Int?, cached: Int?, fallback: Int?): Int? =
        fetched ?: cached ?: fallback

    /**
     * 固定开学日推算当前教学周（第 1 周周一起算，每 7 天进一周）。
     * 开学前或推算结果超出合理范围（1..30 周）返回 null。
     */
    fun weekFromTermStart(week1Monday: LocalDate, today: LocalDate): Int? {
        if (today.isBefore(week1Monday)) return null
        val weeks = ChronoUnit.WEEKS.between(week1Monday, today).toInt() + 1
        return weeks.takeIf { it in 1..MAX_WEEK }
    }
}
