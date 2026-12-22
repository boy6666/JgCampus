/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.net

import com.jgcampus.JgApplication
import com.jgcampus.core.logic.WeekResolver
import com.jgcampus.core.logic.sectionToGridRow
import com.jgcampus.core.net.JwClient
import com.jgcampus.core.net.JwSessionCheck
import com.jgcampus.core.net.XkPaging
import com.jgcampus.core.parser.HomeParser
import com.jgcampus.core.parser.KcParser
import com.jgcampus.core.parser.JwParser
import com.jgcampus.core.parser.KcParser
import com.jgcampus.core.parser.XkParser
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
 * 输出 UI 层使用的模型。
 *
 * 学期编码：嘉庚原生 tm_id（学年起始年 + 学期序号，如 20261 = 2026-2027 第1学期），
 * 全链单编码无翻译（2026-12-19 Phase 3.6A，正方 xnm/xqm 映射已删）。
 */
class JgClient(private val jw: JwClient) {

    // ---------- DailySync 依赖的接口 ----------

    suspend fun fetchSemesters(): List<Semester> = withContext(Dispatchers.IO) {
        val html = jw.fetchTimetableHtml(guessCurrentTmId())
        if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
        JwParser.parseSemesters(html).map { Semester(it.id) }
            .ifEmpty { listOf(Semester(guessCurrentTmId())) }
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
            val html = jw.fetchTimetableHtml(guessCurrentTmId())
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

    /** 生成候选学期列表（纯函数）：学年窗口内每学年只保留第1/2学期（tm_id 序号 1/2）。
     *  [enrollYear] 学号反推的入学年作候选下界；缺省（学号不可得）回退 YEAR_WINDOW 年窗口。 */
    fun buildSemesterCandidates(
        years: List<String>,
        currentYear: Int,
        enrollYear: Int? = null,
    ): List<Semester> {
        val lower = enrollYear ?: (currentYear - YEAR_WINDOW)
        val valid = sortedSetOf<Int>()
        for (v in years) {
            val y = v.toIntOrNull()
            if (y != null && y >= lower && y <= currentYear) valid.add(y)
        }
        val list = mutableListOf<Semester>()
        for (y in valid) for (q in listOf("1", "2")) list.add(Semester("$y$q"))
        return sortSemesters(list)
    }

    /** 学号 → 入学年（启发式，详见 [enrollmentYearFrom]）；cookie 读不到或学号不可用时返回 null。 */
    fun loadEnrollmentYear(): Int? =
        (jw.cookieJar as? com.jgcampus.app.vm.FileCookieJar)
            ?.cookieValue("jgxy_jw_user")
            ?.let { enrollmentYearFrom(it) }

    /** 退出登录：请求教务登出地址（尽力而为），并清空本地会话。 */
    suspend fun logout() = withContext(Dispatchers.IO) {
        jw.logout()
        (jw.cookieJar as? com.jgcampus.app.vm.FileCookieJar)?.clear()
    }

    /** 备用通道（正方专用概念），嘉庚无此机制。 */
    val isScheduleFallbackActive: Boolean get() = false

    suspend fun fetchSchedule(sem: Semester): ScheduleResult = withContext(Dispatchers.IO) {
        // Wdkc（我的课程）为主源：每行一条独立排课，无网格 rowspan/多段格，不丢段（2026-12-19 起）；
        // 节次为语义编号（午1=51），网格行号映射在门面层做（sectionToGridRow）
        val html = jw.fetchMyCoursesHtml(sem.tmId)
        if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
        // 学期混显修复（2026-12-20 实测）：教务对未发布学期无视 tm_id、原样返回当前学期页
        //（tm_id=20262/20261/无参数 三份响应 MD5 相同）。以响应页下拉选中值为准——
        // 不一致 = 请求学期未发布，抛错拒绝入库（不得把 A 学期数据缓存成 B 学期）。
        val actualTmId = JwParser.parseSelectedTmId(html)
        if (actualTmId != null && actualTmId != sem.tmId) {
            throw JgException("该学期（${sem.tmId}）课表尚未发布，教务返回的是 ${actualTmId} 的数据")
        }
        val courses = JwParser.parseMyCourses(html).map { c ->
            val startRow = sectionToGridRow(c.startSection)
            val endRow = sectionToGridRow(c.endSection)
            Course(
                name = c.name,
                teacher = c.teacher,
                location = c.room,
                campus = "",
                className = c.clazz,
                dayOfWeek = c.day,
                sections = (startRow..endRow).toList(),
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
        val tmId = guessCurrentTmId()
        KNOWN_TERM_START[tmId]?.let { (monday, weeks) ->
            WeekDates(
                week1Monday = java.time.LocalDate.parse(monday),
                weekCount = weeks,
                tmId = tmId,
            )
        }
    }

    suspend fun fetchExams(sem: Semester): List<ExamRecord> = withContext(Dispatchers.IO) {
        val html = jw.fetchExamHtml()
        if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
        JwParser.parseExams(html).map { e ->
            ExamRecord(
                courseName = e.course.ifEmpty { e.name },
                examName = e.name,
                examTime = if (e.time.isNotBlank()) "${e.date}(${e.time})" else e.date,
                college = "",
                campus = "",
                building = "",
                roomType = "",
                location = e.room,
                seatNo = "",
            )
        }
    }

    suspend fun fetchGrades(sem: Semester): List<GradeRecord> = withContext(Dispatchers.IO) {
        val html = jw.fetchGradeHtml(sem.tmId)
        if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
        JwParser.parseGrades(html).map { g ->
            GradeRecord(
                courseCode = "",
                courseName = g.courseName,
                score = g.score.ifEmpty { g.gradeLevel },
                credit = g.credit.toDoubleOrNull() ?: 0.0,
                gradePoint = "",
                examNature = "",
                courseNature = "",
                scoreNote = "",
                teacher = "",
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

    // ---------- 选课（Phase 15，PRD §2.20） ----------

    /** 选课索引快照：轮次列表 + 顶部服务器时间（倒计时锚点，UI 不得用本机时间）。 */
    data class XkIndexSnapshot(
        val rounds: List<com.jgcampus.core.model.XkRound>,
        val serverTime: String?,
    )

    /**
     * 选课轮次索引。会话失效判定：登录页特征 + Xk 专属「拒绝访问此页面 (403)」守卫页
     * （选课页未登录/无权限时返回它，结构与正常页完全不同，2026-12-21 probe）。
     */
    suspend fun fetchXkIndex(): XkIndexSnapshot = withContext(Dispatchers.IO) {
        val html = jw.fetchXkIndexHtml()
        ensureJwSession(html)
        XkIndexSnapshot(
            rounds = XkParser.parseRounds(html),
            serverTime = XkParser.parseServerTime(html),
        )
    }

    /**
     * 课程班一页（entryUrl 驱动，2026-12-21 实测双态）：
     * - 第 1 页：GET entryUrl（view 与 Random 形态 GET 均有效）；
     * - 第 N 页：view → GET entryUrl&page=N；Random → POST 翻页
     *   （XkPaging.pageForm，__EVENTTARGET 恒为 Page，绝不构造 Add——红线）。
     */
    suspend fun fetchXkClasses(
        entryUrl: String,
        page: Int,
        viewState: String? = null,
    ): com.jgcampus.data.store.XkPageWithState = withContext(Dispatchers.IO) {
        val html: String = when {
            page <= 1 -> jw.fetchRawHtml(entryUrl)
            entryUrl.contains("a=Random") -> {
                val vs = viewState
                    ?: throw IllegalStateException("Random 页翻页缺少 __VIEWSTATE（应取自上一页）")
                jw.postFormRelative("/student/index.php?c=Xk&a=Random", XkPaging.pageForm(vs, page))
            }
            else -> jw.fetchRawHtml("$entryUrl&page=$page")
        }
        ensureJwSession(html)
        val roundId = Regex("""[?&]id=(\d+)""").find(entryUrl)
            ?.groupValues?.get(1)?.toIntOrNull() ?: 0
        com.jgcampus.data.store.XkPageWithState(
            page = XkParser.parseClassPage(html, roundId),
            viewState = XkParser.extractViewState(html),
        )
    }

    /** 执行大纲正文抓取（相对路径自动解析为教务绝对地址）。 */
    suspend fun fetchSyllabusHtml(url: String): String = withContext(Dispatchers.IO) {
        jw.fetchRawHtml(url)
    }

    // ---------- 课程库（Phase 15A.0 ①，开卷/闭卷数据源） ----------

    /**
     * 课程库按需检索（`filter` 服务端包含匹配，GBK 编码，2026-12-22 实测）。
     * 会话守卫同选课页；403/登录页 → sessionExpired。
     * （feat/xk-syllabus-sync 主线：collectRounds 大纲阶段逐主干名检索）
     */
    suspend fun searchCourseLib(keyword: String): List<com.jgcampus.core.model.KcCourse> =
        withContext(Dispatchers.IO) {
            val html = jw.fetchCourseLibSearchHtml(keyword)
            ensureJwSession(html)
            KcParser.parseCourseLib(html).courses
        }

    /**
     * 课程库索引一页（`?c=Kc&a=index`，20 条/页，全库约 4798 门/240 页）。
     * Kc 属 /student/ 区需登录，会话判定与教务页一致；解析交给 core [KcParser]
     * （p_curpage 自校验在加载器层做，见 KcCourseLibLoader——全量方案保留未接线）。
     */
    suspend fun fetchKcCourseLibPage(page: Int): com.jgcampus.core.parser.KcParser.CourseLibPage =
        withContext(Dispatchers.IO) {
            val html = jw.fetchKcIndexHtml(page)
            if (!isLoggedInHtml(html)) throw JgException("会话已失效", sessionExpired = true)
            KcParser.parseCourseLib(html)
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
        KNOWN_TERM_START[guessCurrentTmId()]?.let { (monday, _) ->
            WeekResolver.weekFromTermStart(java.time.LocalDate.parse(monday), today)
        }

    // ---------- 辅助 ----------

    /** 会话判定：反向检查登录页特征（正向 tm_id/daycss 会误伤考试页/考勤页，2026-12-19 修复）。 */
    private fun isLoggedInHtml(html: String): Boolean = !JwSessionCheck.isLoggedOut(html)

    /** 选课页统一会话守卫：登录页特征 + 403 拒绝守卫页（XkParser.isRejected）。 */
    private fun ensureJwSession(html: String) {
        if (isLoggedInHtml(html) && !XkParser.isRejected(html)) return
        throw JgException("会话已失效", sessionExpired = true)
    }

    /** 从课表页顶栏解析学生姓名（如"欢迎您，吴友诚"）；Wdkc 页欢迎语是学号（DEMO24006，9 字符）。 */
    private fun parseStudentName(html: String): String {
        val m = Regex("""欢迎[^，,]*[，,]\s*([^<\s]{2,12})<""").find(html)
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

        /**
         * 本地日期推算当前学期 tm_id（纯函数，零网络依赖）：
         * 9-12 月 → 今年+「1」；1 月 → 去年+「1」（跨了公历年、学年未跨）；
         * 2-8 月 → 去年+「2」（含暑假，指向刚结束的学期）。
         * 仅作课表页敲门砖 / 下拉解析失败兜底 / 开学日查表 key；
         * 同步目标学期仍以教务下拉里最大学期为准（不一致时信教务）。
         */
        fun guessCurrentTmId(today: java.time.LocalDate = java.time.LocalDate.now()): String {
            val y = today.year
            return when (today.monthValue) {
                in 9..12 -> "${y}1"
                1 -> "${y - 1}1"
                else -> "${y - 1}2"
            }
        }

        /**
         * 学号反推入学年（纯函数，启发式）：取第一段连续数字的前两位为年份后两位
         * （swe24006 → 2024）。越界（<2010 或 >[thisYear]）或无数字返回 null——
         * 学号格式存在特例（交换生等），只作候选下界约束，不作权威。
         */
        fun enrollmentYearFrom(studentId: String, thisYear: Int = java.time.LocalDate.now().year): Int? {
            val digits = Regex("""\d{2,}""").find(studentId)?.value ?: return null
            val year = 2000 + (digits.take(2).toIntOrNull() ?: return null)
            return if (year in 2010..thisYear) year else null
        }

        /**
         * 权威周次缓存的学期可用性校验（纯函数）：缓存必须标注当前学期才可用来定位本周，
         * 别的学期/旧版无标记（null）一律不用——否则跨学期会拿旧学期周次错位定位。
         */
        fun usableAuthWeek(
            week: Int?,
            cachedTmId: String?,
            currentTmId: String = guessCurrentTmId(),
        ): Int? = week?.takeIf { cachedTmId == currentTmId }

        /** 已确认的学期开学日期表（第1周周一, 总周数）——待校历核实后维护。 */
        val KNOWN_TERM_START: Map<String, Pair<String, Int>> = mapOf(
            // "20261" to ("2026-09-07" to 20),  // 占位：待确认
        )
    }
}
