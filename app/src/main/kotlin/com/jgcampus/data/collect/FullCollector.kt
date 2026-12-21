/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.collect

import android.os.SystemClock
import com.jgcampus.JgApplication
import com.jgcampus.ui.exams.ExamPageCache
import com.jgcampus.ui.schedule.SchedulePageCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * 完整收录（规格：补齐历史学期的课表/考试/成绩到磁盘缓存）。
 *
 * - 手动入口：课表搜索页「完整收录」按钮（二次确认）；
 * - 自动入口（用户拍板 2026-12-20）：**重登成功后静默跑一次**，覆盖本地已有记录——
 *   v0.4 学期编码重构作废旧缓存后磁盘只剩当前学期，学期下拉回退磁盘时就会「只剩一个学期」，
 *   自动收录把历史学期写回磁盘，学期下拉在有网/无网两种状态下都能恢复完整。
 * - 全程共用 [RequestPacer]（请求起点间隔 ≥200ms，每秒不超过 5 次）；
 *   空结果不落盘（不污染缓存），已有记录在拿到非空新数据时原样覆盖。
 */
/** 自动收录并发闸门：一轮进行中时再触发直接跳过（登录成功事件可能重复发射）。 */
class AutoCollectGate {
    private val running = java.util.concurrent.atomic.AtomicBoolean(false)

    /** 未运行时占住闸门返回 true；已在运行返回 false。 */
    fun begin(): Boolean = running.compareAndSet(false, true)

    /** 一轮结束（含失败路径，调用方放 finally）复位闸门。 */
    fun end() {
        running.set(false)
    }
}

object FullCollector {

    /** 自动收录专用闸门（进程级单例语义，由 [autoCollect] 持有）。 */
    internal val autoGate = AutoCollectGate()

    /**
     * 重登成功后的静默自动收录：闸门内跑一轮完整收录，失败静默（不吵刚进门的用户）。
     * 返回 true 表示本轮由本次触发执行（false = 已有一轮在进行，跳过）。
     */
    suspend fun autoCollect(app: JgApplication): Boolean {
        if (!autoGate.begin()) return false
        try {
            runCatching { collectAllData(app) { } }
            runCatching { refreshSemesterListsFromDisk(app) }
            return true
        } finally {
            autoGate.end()
        }
    }

    /** 请求起点最小间隔 200ms（≈每秒最多 5 次），完整收录期间共用同一个节拍器。 */
    internal class RequestPacer(private val minIntervalMs: Long = 200L) {
        private var lastAt = 0L

        suspend fun await() {
            if (lastAt > 0) {
                val wait = lastAt + minIntervalMs - SystemClock.elapsedRealtime()
                if (wait > 0) delay(wait)
            }
            lastAt = SystemClock.elapsedRealtime()
        }
    }

    data class CollectSummary(
        val semesters: Int,
        val courses: Int,
        val exams: Int,
        val grades: Int,
        val failures: Int,
    )

    /** 完整收录写盘后立即刷新课表/考试页的学期列表，免得用户重启才看到新收录的学期。 */
    suspend fun refreshSemesterListsFromDisk(app: JgApplication) {
        val cached = app.cache.loadCachedSemestersWithData()
            .ifEmpty { app.cache.loadCachedSemesters() }
        if (cached.isEmpty()) return
        val merged = (cached + listOfNotNull(SchedulePageCache.selectedState.value))
            .distinct()
        val sorted = app.client.sortSemesters(merged)
        SchedulePageCache.semestersState.value = sorted
        ExamPageCache.semestersState.value = sorted
    }

    /**
     * 完整收录：重新读取教务的学年列表，对每个候选学期拉取课程、考试、成绩并写入本地缓存。
     * 所有网络请求共用 [RequestPacer]，起点间隔 ≥200ms（每秒不超过 5 次）；
     * 课程为空的学期不再请求考试/成绩。单个学期/单项失败只计数、不中断其余学期；
     * 空结果不落盘，避免污染已有缓存与列表。
     */
    suspend fun collectAllData(
        app: JgApplication,
        onProgress: (String) -> Unit,
    ): CollectSummary {
        val pacer = RequestPacer()
        pacer.await()
        val years = app.client.fetchYearList()
        val candidates = app.client.buildSemesterCandidates(years, LocalDate.now().year, app.client.loadEnrollmentYear())
        if (candidates.isEmpty()) throw IllegalStateException("未获取到学期列表")

        var semesters = 0
        var courses = 0
        var exams = 0
        var grades = 0
        var failures = 0
        candidates.forEachIndexed { index, sem ->
            onProgress("正在收录 ${sem.label}（${index + 1}/${candidates.size}）…")
            var saved = false
            // 课程为空（有效的“无课学期”）即停止该学期的考试/成绩请求：
            // 这类学期没有可收录的数据，继续请求只会制造无意义的失败计数
            var scheduleKnownEmpty = false
            try {
                pacer.await()
                val result = app.client.fetchSchedule(sem)
                if (result.courses.isNotEmpty()) {
                    app.cache.save(sem, result)
                    courses += result.courses.size
                    saved = true
                } else {
                    scheduleKnownEmpty = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failures++
            }
            if (!scheduleKnownEmpty) {
                try {
                    pacer.await()
                    val items = app.client.fetchExams(sem)
                    if (items.isNotEmpty()) {
                        app.cache.saveExams(sem, items)
                        exams += items.size
                        saved = true
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failures++
                }
                try {
                    pacer.await()
                    val items = app.client.fetchGrades(sem)
                    if (items.isNotEmpty()) {
                        app.cache.saveGrades(sem, items)
                        grades += items.size
                        saved = true
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failures++
                }
            }
            if (saved) semesters++
        }
        return CollectSummary(semesters, courses, exams, grades, failures)
    }
}
