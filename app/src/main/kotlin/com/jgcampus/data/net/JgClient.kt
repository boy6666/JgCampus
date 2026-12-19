package com.jgcampus.data.net

import com.jgcampus.JgApplication
import com.jgcampus.core.logic.WeekResolver
import com.jgcampus.core.net.JwClient
import com.jgcampus.core.net.JwSessionCheck
import com.jgcampus.core.parser.HomeParser
import com.jgcampus.core.parser.JwParser
import com.jgcampus.data.model.Course
import com.jgcampus.data.model.ExamRecord
import com.jgcampus.data.model.GradeRecord
import com.jgcampus.data.model.ScheduleResult
import com.jgcampus.data.model.Semester
import com.jgcampus.data.model.WeekDates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 嘉庚教务数据门面：包装 core 层 [JwClient]/[JwParser]，
 * 输出 UI 层（GzmtuView 移植）期望的正方同构模型。
 *
 * 学期编码映射：嘉庚 tm_id = 学年起始年 + 学期序号（20261 = 2026-2027 第1学期），
 * UI 层用正方编码（xnm+xqm，xqm: 3=第1学期 12=第2学期），在此双向转换。
 */
class JgClient(private val jw: JwClient) {

    /** 当前学期 tm_id（嘉庚编码，如 "20261"）。 */
    var currentTmId: String = "20261"

    // ---------- 学期编码转换 ----------

    fun Semester.toTmId(): String = xnm + when (xqm) {
        "3" -> "1"
        "12" -> "2"
        else -> "3"
    }

    // ---------- DailySync 依赖的接口 ----------

    suspend fun fetchSemesters(): List<Semester> = withContext(Dispatchers.IO) {
        val html = jw.fetchTimetableHtml(currentTmId)
        if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
        JwParser.parseSemesters(html).map { it.id.toAppSemester() }
            .ifEmpty { listOf(currentTmId.toAppSemester()) }
    }

    fun sortSemesters(sems: List<Semester>): List<Semester> =
        sems.sortedByDescending { it.rank }

    /**
     * 学年列表（正方语义的 xnm 值，如 "2026"）。
     * 嘉庚无独立学年下拉，从课表页学期下拉(tm_id)提取年份去重；
     * 拉不到时用 [currentYear] 往回推 [YEAR_WINDOW] 年兜底。
     */
    suspend fun fetchYearList(): List<String> = withContext(Dispatchers.IO) {
        val fromDropdown = runCatching {
            val html = jw.fetchTimetableHtml(currentTmId)
            if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
            JwParser.parseSemesters(html)
                .mapNotNull { it.id.take(4).toIntOrNull() }
                .distinct()
                .sortedDescending()
                .map { it.toString() }
        }.getOrDefault(emptyList())
        if (fromDropdown.isNotEmpty()) fromDropdown
        else {
            val now = java.time.LocalDate.now().year
            ((now - YEAR_WINDOW)..now).map { it.toString() }
        }
    }

    /** 生成候选学期列表（纯函数，对齐 GzmtuView 语义）：学年窗口内每学年只保留第1/2学期。 */
    fun buildSemesterCandidates(
        xnmValues: List<String>,
        currentYear: Int,
    ): List<Semester> {
        val years = sortedSetOf<Int>()
        for (v in xnmValues) {
            val y = v.toIntOrNull()
            if (y != null && y >= currentYear - YEAR_WINDOW && y <= currentYear) years.add(y)
        }
        val list = mutableListOf<Semester>()
        for (y in years) for (q in listOf("3", "12")) list.add(Semester(xnm = y.toString(), xqm = q))
        return sortSemesters(list)
    }

    /** 退出登录：请求教务登出地址（尽力而为），并清空本地会话。 */
    suspend fun logout() = withContext(Dispatchers.IO) {
        jw.logout()
        (jw.cookieJar as? com.jgcampus.app.vm.FileCookieJar)?.clear()
    }

    /** 备用通道（正方专用概念），嘉庚无此机制。 */
    val isScheduleFallbackActive: Boolean get() = false

    suspend fun fetchSchedule(sem: Semester): ScheduleResult = withContext(Dispatchers.IO) {
        val html = jw.fetchTimetableHtml(sem.toTmId())
        if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
        val courses = JwParser.parseTimetable(html).map { c ->
            Course(
                name = c.name,
                teacher = c.teacher,
                location = c.room,
                campus = "",
                className = c.clazz,
                dayOfWeek = c.day,
                sections = (c.startSection..c.endSection).toList(),
                weeks = c.weeks,
                weeksText = if (c.weeks.isEmpty()) "" else formatWeeks(c.weeks),
                credit = 0.0,
                type = "",
                rawTime = "${c.startSection}-${c.endSection}节",
            )
        }
        ScheduleResult(
            courses = courses,
            studentName = parseStudentName(html),
            semesterLabel = sem.label,
        )
    }

    /**
     * 开学日期（第 1 周周一）。嘉庚教务暂未找到可靠接口来源，
     * 先用已知学期常量表（手动确认后更新）；查不到返回 null，UI 落到第 1 周。
     */
    suspend fun fetchWeekDates(): WeekDates? = withContext(Dispatchers.IO) {
        KNOWN_TERM_START[currentTmId]?.let { (monday, weeks) ->
            val app = currentTmId.toAppSemester()
            WeekDates(
                week1Monday = java.time.LocalDate.parse(monday),
                weekCount = weeks,
                xnm = app.xnm,
                xqm = app.xqm,
            )
        }
    }

    suspend fun fetchExams(sem: Semester): List<ExamRecord> = withContext(Dispatchers.IO) {
        val html = jw.fetchExamHtml()
        if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
        JwParser.parseExams(html).map { e ->
            ExamRecord(
                kcmc = e.course.ifEmpty { e.name },
                ksmc = e.name,
                kssj = if (e.time.isNotBlank()) "${e.date}(${e.time})" else e.date,
                kkxy = "",
                xqmc = "",
                jxlmc = "",
                cdlbmc = "",
                cdmc = e.room,
                zwh = "",
            )
        }
    }

    suspend fun fetchGrades(sem: Semester): List<GradeRecord> = withContext(Dispatchers.IO) {
        val html = jw.fetchGradeHtml(sem.toTmId())
        if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
        JwParser.parseGrades(html).map { g ->
            GradeRecord(
                kch = "",
                kcmc = g.courseName,
                cj = g.score.ifEmpty { g.gradeLevel },
                xf = g.credit.toDoubleOrNull() ?: 0.0,
                jd = "",
                ksxz = "",
                kcxzmc = "",
                cjbz = "",
                jsxm = "",
            )
        }
    }

    /**
     * 调停补课记录（规格 §2「调停补课」）：直接透传 core [AdjustRecord]
     * （无正方同构模型需镜像；diff 与通知消费同一类型，规格 v1.1 Task 3.1）。
     */
    suspend fun fetchAdjust(): List<com.jgcampus.core.model.AdjustRecord> = withContext(Dispatchers.IO) {
        val html = jw.fetchAdjustHtml()
        if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
        JwParser.parseAdjust(html)
    }

    // ---------- 权威周次（规格 v1.1 §2.2） ----------

    /**
     * 首页权威周次（免登录，不依赖会话）：教务登录页「本学期第N周」，服务器计算、
     * 放假不计入教学周自动顺延。网络失败/无标记返回 null（上层沿用缓存兜底）。
     */
    suspend fun fetchCurrentWeek(): Int? = withContext(Dispatchers.IO) {
        runCatching { HomeParser.parseCurrentWeek(jw.fetchHomeHtml()) }.getOrNull()
    }

    /** 第三级兜底：KNOWN_TERM_START 固定开学日推算（不知假期，仅当首页与缓存都拿不到时用）。 */
    fun currentWeekFromKnownTermStart(today: java.time.LocalDate = java.time.LocalDate.now()): Int? =
        KNOWN_TERM_START[currentTmId]?.let { (monday, _) ->
            WeekResolver.weekFromTermStart(java.time.LocalDate.parse(monday), today)
        }

    // ---------- 辅助 ----------

    private fun String.toAppSemester(): Semester {
        val xnm = take(4)
        val xqm = when (drop(4)) {
            "1" -> "3"
            "2" -> "12"
            else -> "16"
        }
        return Semester(xnm, xqm)
    }

    /** 会话判定：反向检查登录页特征（正向 tm_id/daycss 会误伤考试页/考勤页，2026-12-19 修复）。 */
    private fun isLoggedInHtml(html: String): Boolean = !JwSessionCheck.isLoggedOut(html)

    /** 从课表页顶栏解析学生姓名（如"欢迎您，吴友诚"）。 */
    private fun parseStudentName(html: String): String {
        val m = Regex("""欢迎[^，,]*[，,]\s*([^<\s]{2,8})<""").find(html)
        return m?.groupValues?.get(1)?.trim() ?: ""
    }

    /** 周次集合 → 紧凑文本（供 weeksText 展示）。 */
    private fun formatWeeks(weeks: List<Int>): String {
        if (weeks.isEmpty()) return ""
        val parts = mutableListOf<String>()
        var start = weeks.first()
        var prev = start
        for (w in weeks.drop(1)) {
            if (w == prev + 1) {
                prev = w
            } else {
                parts += if (start == prev) "$start" else "$start-$prev"
                start = w; prev = w
            }
        }
        parts += if (start == prev) "$start" else "$start-$prev"
        return parts.joinToString(",") + "周"
    }

    companion object {
        /** 学年回溯窗口（收录/候选学期时最多往前推几年）。 */
        const val YEAR_WINDOW = 5

        /** 已确认的学期开学日期表（第1周周一, 总周数）——待校历核实后维护。 */
        val KNOWN_TERM_START: Map<String, Pair<String, Int>> = mapOf(
            // "20261" to ("2026-09-07" to 20),  // 占位：待确认
        )
    }
}
