/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（包名替换、嘉庚教务
 * 数据源适配、文案与交互调整等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
package com.jgcampus.ui.schedule

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.JgApplication
import com.jgcampus.data.color.ensureCourseColorIndex
import com.jgcampus.data.model.skipKey
import com.jgcampus.ui.glass.GlassTopBar
import com.jgcampus.ui.glass.LocalAppBackdrop
import com.jgcampus.ui.glass.LocalDialogBackdrop
import com.jgcampus.ui.glass.LocalPageBackgroundBackdrop
import com.jgcampus.ui.glass.LocalTopBarTitleAlphaValue
import com.jgcampus.ui.glass.KyantMiuixBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton as MiuixGlassIconButton
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Loop
import com.jgcampus.widget.WidgetPusher
import com.jgcampus.data.model.Course
import com.jgcampus.data.model.semanticTextToRows
import com.jgcampus.data.pref.LastSemesterStore
import com.jgcampus.core.logic.AdjustMatcher
import com.jgcampus.core.model.AdjustRecord
import com.jgcampus.data.store.TodoItem
import com.jgcampus.data.store.TodoPrefs
import com.jgcampus.ui.todo.TodoOrdering
import com.jgcampus.data.model.HolidayAdjustCalendar
import com.jgcampus.data.model.Semester
import com.jgcampus.data.model.WeekDates
import com.jgcampus.data.model.usableFor
import com.jgcampus.data.net.JgClient
import com.jgcampus.data.net.JgException
import com.jgcampus.ui.LocalHostSuppressed
import com.jgcampus.ui.LocalNavRailHostsActions
import com.jgcampus.ui.LocalPageHost
import com.jgcampus.ui.ScreenScaffold
import androidx.activity.compose.BackHandler
import com.jgcampus.ui.sync.DailySync
import com.jgcampus.ui.sync.SyncPhase
import com.jgcampus.ui.wallpaper.Wallpaper
import com.jgcampus.ui.glass.GlassDialog
import com.jgcampus.ui.glass.Haptics
import com.jgcampus.ui.glass.LiquidSlider
import com.jgcampus.ui.theme.schedulePageBase
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** 课表页：PageView 滑动切周 + 学期/周次面板 + 更多菜单。 */
/**
 * 课表页跨切页状态缓存：AnimatedContent 切走时页面销毁、remember 全部重置，
 * 返回时会闪现"正在获取课表/本学期暂无课程"并重新走加载——数据恢复与回写
 * 都走这个缓存，切回时立即呈现上次数据（initLoad 见缓存时跳过重复加载）。
 */
internal object SchedulePageCache {
    // snapshot state：MainActivity 冷启动预热（IO 线程写入）自动驱动 UI 更新，
    // 页面销毁重建时数据天然保留，无需 remember 层与回写
    val semestersState = mutableStateOf<List<Semester>>(emptyList())
    val selectedState = mutableStateOf<Semester?>(null)
    val coursesState = mutableStateOf<List<Course>>(emptyList())
    val studentNameState = mutableStateOf("")
    val weekDatesState = mutableStateOf<WeekDates?>(null)
    val courseColorIndexState = mutableStateOf<Map<String, Int>?>(null)
    val loadedState = mutableStateOf(false)
    val loadingState = mutableStateOf(true)
    /** 全屏错误态文案（无缓存可展示时由每日同步写入；有缓存时错误只体现在底栏芯片上） */
    val errorState = mutableStateOf<String?>(null)
    /** PC 课表接口失联、备用通道只拿到当前学期：提示可完整收录（进程内只弹一次） */
    val fallbackNoticeState = mutableStateOf(false)
    /**
     * 全局「更多」菜单（侧栏右上角/顶栏）在任意页面切换学期：递增后，
     * 课表页在场则立即重载；不在场时已置 [loadedState] = false，进入时由 initLoad 接管。
     */
    val semesterVersionState = mutableIntStateOf(0)
    var semesterVersionConsumed: Int = 0
    /** 全局「更多」菜单的手动刷新请求：课表页在场强制重载，不在场时进入后补做 */
    val refreshVersionState = mutableIntStateOf(0)
    var refreshVersionConsumed: Int = 0

    /** 底栏长按快调周次：课表页到场时注册（0 = 不可用/「全部」页） */
    val quickWeekState = mutableIntStateOf(0)
    val quickWeekCountState = mutableIntStateOf(0)
    var quickWeekSelect: ((Int) -> Unit)? = null
    /** 快调条是否展开：仅此期间全量预组合周页，避免拖累主 tab 切换 */
    val quickWeekActiveState = mutableStateOf(false)

    /** 登出时清空（下个会话重新加载） */
    fun reset() {
        semestersState.value = emptyList()
        selectedState.value = null
        coursesState.value = emptyList()
        studentNameState.value = ""
        weekDatesState.value = null
        courseColorIndexState.value = null
        errorState.value = null
        fallbackNoticeState.value = false
        quickWeekState.intValue = 0
        quickWeekCountState.intValue = 0
        quickWeekSelect = null
        quickWeekActiveState.value = false
        loadedState.value = false
        loadingState.value = true
    }
}

/**
 * 默认学期兜底（无「上次使用」记录时的升级过渡）：优先「今天落在其周次范围内」的在授学期，
 * 都没有再取最新缓存学期——且绝不取超过日期推算当前学期（[maxRank]）的未来学期，
 * 避免默认落到未发布的新学期（无校历 → 周次双失效 → 全部页）。
 */
internal fun pickDefaultSemester(
    sems: List<Semester>,
    weekOfToday: (Semester) -> Int?,
    maxRank: Int = Int.MAX_VALUE,
): Semester? {
    val eligible = sems.filter { it.rank <= maxRank }
    return eligible.firstOrNull { weekOfToday(it) != null } ?: eligible.firstOrNull()
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    onLogout: () -> Unit,
    onNavigate: (Int) -> Unit = {},
    /** 每日同步判定会话已失效：芯片被点时回登录页（不清凭据，登录页会预填学号） */
    onRelogin: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val app = JgApplication.deps(ctx)
    val lastSemesterStore = remember { LastSemesterStore(ctx) }
    val scope = rememberCoroutineScope()

    // 数据状态直接委托页面缓存（跨切页/冷启动预热共享；登出时 reset）
    var semesters by SchedulePageCache.semestersState
    var selected by SchedulePageCache.selectedState
    var courses by SchedulePageCache.coursesState
    var studentName by SchedulePageCache.studentNameState
    var loading by SchedulePageCache.loadingState
    var error by SchedulePageCache.errorState
    var weekDates by SchedulePageCache.weekDatesState
    var courseColorIndex by SchedulePageCache.courseColorIndexState
    // 今日待办徽标（PRD §2.11）：今日未完成待办数 + 临近截止标红；点徽标经 onNavigate(13) 开待办页
    var todos by remember { mutableStateOf<List<TodoItem>>(emptyList()) }
    LaunchedEffect(Unit) { TodoPrefs(ctx).flow().collect { todos = it } }
    val todayTodos = TodoOrdering.todayItems(todos, LocalDateTime.now())
    val todoBadgeUrgent = todayTodos.any { TodoOrdering.isUrgent(it, LocalDateTime.now()) }
    // 调停补课实时课表（PRD §2.11）：baseline 由每日同步/2h 轮询写好，这里只读+匹配+转行号
    var adjustRecords by remember { mutableStateOf<List<AdjustRecord>>(emptyList()) }
    LaunchedEffect(Unit) {
        adjustRecords = runCatching { app.store.loadAdjustBaseline() }.getOrDefault(emptyList())
    }
    val studentCourses = courses.map { AdjustMatcher.StudentCourse(it.name, it.className) }
    val adjustCards = remember(adjustRecords, courses) {
        AdjustMatcher.personalRecords(adjustRecords, studentCourses).mapNotNull { r ->
            val date = runCatching { LocalDate.parse(r.date) }.getOrNull() ?: return@mapNotNull null
            val rows = semanticTextToRows(r.section)
            if (rows.isEmpty()) return@mapNotNull null
            AdjustCard(date, rows.first(), rows.last(), r.type, r.courseName, r.room)
        }
    }
    val cancelMarks = remember(adjustRecords, courses) {
        val marks = mutableMapOf<String, MutableSet<Int>>()
        for (r in adjustRecords) {
            if (r.type != "停课") continue
            if (!AdjustMatcher.isPersonal(r, studentCourses)) continue
            val date = runCatching { LocalDate.parse(r.date) }.getOrNull() ?: continue
            val rows = semanticTextToRows(r.section)
            if (rows.isEmpty()) continue
            val key = "$date|${r.courseName.substringBefore("(").trim()}"
            marks.getOrPut(key) { mutableSetOf() }.addAll(rows)
        }
        marks as Map<String, Set<Int>>
    }
    // 显示开关走 DataStore Flow 订阅：设置页切换后立即生效，无需重启
    var showStudentName by remember { mutableStateOf(false) }
    var showTeacherName by remember { mutableStateOf(true) }
    var showGridLines by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        app.store.displayPrefsFlow().collect { p ->
            showStudentName = p.showStudentName
            showTeacherName = p.showTeacherName
            showGridLines = p.showGridLines
        }
    }
    // 停课显示开关：显示（置灰）或完全隐藏；仅当存在本人相关停课记录时按钮才出现
    var showCancelled by rememberSaveable { mutableStateOf(true) }
    // 节假日调休（beta，默认关）：开启后课表按官方放假/补班重排
    var holidayAdjust by remember { mutableStateOf(false) }
    var showWeekJump by remember { mutableStateOf(false) }
    // 周次跳转对话框：先在对话框内选周次（暂存），点确认才提交
    var pendingWeekF by remember { mutableFloatStateOf(1f) }
    // 会话失效/同步失败不再常驻角落芯片：阶段一到就弹一次说明对话框
    var showSyncFailInfo by remember { mutableStateOf(false) }
    var showReloginInfo by remember { mutableStateOf(false) }
    val syncPrompt = DailySync.prompt.value
    LaunchedEffect(syncPrompt) {
        when (syncPrompt) {
            SyncPhase.NeedLogin -> {
                showReloginInfo = true
                DailySync.prompt.value = null
            }
            SyncPhase.Failed -> {
                showSyncFailInfo = true
                DailySync.prompt.value = null
            }
            else -> {}
        }
    }
    // 每日同步的变化清单：进程级状态，切页/返回后仍会提示一次，直到用户确认
    val pendingChanges = DailySync.changed.value
    val fallbackNotice by SchedulePageCache.fallbackNoticeState

    val weekCount = weekDates?.weekCount ?: 20
    // 权威周次（首页免登录校正）：WeekDates 拿不到时的当周定位来源（规格 v1.1 §2.2）。
    // 学期校验：缓存必须标注当前学期，跨学期/旧版无标记一律不用（防错位定位）
    var authWeek by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        authWeek = runCatching {
            JgClient.usableAuthWeek(
                app.store.loadCurrentWeek()?.first,
                app.store.loadCurrentWeekTmId(),
            )
        }.getOrNull()
    }
    // 快调条展开时才全量预组合周页（切换 tab 时不背这份组合成本）
    val quickWeekActive by SchedulePageCache.quickWeekActiveState
    val pagerState = rememberPagerState(pageCount = { weekCount + 1 }, initialPage = 1)
    val currentPage = pagerState.currentPage // 0=全部，1..N=周
    val thisWeek = (weekDates?.weekOf(LocalDate.now()) ?: authWeek)?.coerceIn(1, weekCount)
    // 返回手势优先回本周课表（再次返回才交给外层：切 tab / 退出）；
    // 对话框与二级页浮层打开时让位，避免在浮层背后偷偷翻周
    val host = LocalPageHost.current
    BackHandler(
        enabled = thisWeek != null && currentPage != thisWeek &&
            !host.dialogActive && !LocalHostSuppressed.current,
    ) {
        scope.launch { pagerState.animateScrollToPage(thisWeek!!) }
    }

    // 定位当周：跳转不能写在取数分支里——冷启动预热（MainActivity）、缓存秒开、
    // 当日新鲜缓存直接 return 这几条路径都不经过 fetchAndApply，写漏的表现就是
    // 「打开软件停在第 1 周」。统一由这一个 effect 消费周次来源：任何一条路径把
    // 周次送进状态都会定位一次，换学期（WeekDates 换实例）同理。
    // 周次来源优先级：WeekDates（开学日推算） > 权威周次（首页「本学期第N周」）。
    // 两者都没有 → 定位「全部」页（不过滤周次）——绝不停在第 1 周假装是本周，
    // 否则单双周课会被整周隐藏（2026-12-17 用户反馈「周四周五课全没了」的根因）。
    LaunchedEffect(weekDates, authWeek) {
        val target = weekDates?.weekOf(LocalDate.now()) ?: authWeek
        pagerState.scrollToPage(target?.coerceIn(1, weekCount) ?: 0)
    }

    // 记住上次使用的学期：冷启动恢复 + 用户切换学期时落盘（写点统一在这一个 effect）
    LaunchedEffect(selected) {
        selected?.let { lastSemesterStore.save(it.tmId) }
    }

    // 底栏长按快调周次：把当前周/总周数与翻页入口交给外壳底栏；
    // 「全部」页不给快调（0 = 不可用），避免长按后无位移却跳出全部页
    LaunchedEffect(currentPage, weekCount) {
        SchedulePageCache.quickWeekState.intValue =
            if (currentPage in 1..weekCount) currentPage else 0
    }
    // 快调翻页走合并管道：拖动侧可能每帧上报周次，这里每 ~16ms（一帧）
// 真正 scrollToPage 一次；周页已全量预组合，换页几乎没有组合成本
    val quickWeekCommits = remember { Channel<Int>(Channel.CONFLATED) }
    LaunchedEffect(pagerState, weekCount) {
        for (target in quickWeekCommits) {
            pagerState.scrollToPage(target.coerceIn(1, weekCount))
            delay(16)
        }
    }
    DisposableEffect(pagerState, weekCount, quickWeekCommits) {
        SchedulePageCache.quickWeekCountState.intValue = weekCount
        SchedulePageCache.quickWeekSelect = { w -> quickWeekCommits.trySend(w) }
        onDispose {
            SchedulePageCache.quickWeekSelect = null
            SchedulePageCache.quickWeekCountState.intValue = 0
            SchedulePageCache.quickWeekState.intValue = 0
        }
    }

    // 打开对话框时把当前值同步为暂存初值（周次跳转：全部页归到第 1 周）
    LaunchedEffect(showWeekJump) {
        if (showWeekJump) {
            pendingWeekF = currentPage.coerceIn(1, weekCount).toFloat()
        }
    }

    suspend fun ensureColorIndex(cs: List<Course>) {
        courseColorIndex = ensureCourseColorIndex(app.store, cs)
    }

    // 「不上了」标记集（Course.skipKey()）：课表半透明 + 小部件隐藏该课该天安排
    var skippedKeys by remember {
        mutableStateOf(app.store.loadSkippedCourses())
    }

    /** 推送桌面小部件数据（课表/开学日/颜色变化后的唯一出口，失败静默）。
     *  调休开关直接同步读偏好：小部件按当天日期自行重排，必须与开关当前值一致。 */
    fun pushWidget(cs: List<Course>, wd: WeekDates?) {
        WidgetPusher.push(ctx, cs, wd, courseColorIndex, skippedKeys, app.store.loadHolidayAdjust())
    }

    /** 标记/撤销某节课「不上了」（仅该日期当天）：持久化 + 半透明 + 小部件隐藏该课当天安排。 */
    fun toggleSkip(c: Course, date: LocalDate) {
        val key = c.skipKey(date)
        val next = if (key in skippedKeys) skippedKeys - key else skippedKeys + key
        skippedKeys = next
        scope.launch { app.store.saveSkippedCourses(next) }
        pushWidget(courses, weekDates)
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    suspend fun fetchAndApply(sem: Semester) {
        val prevWd = app.cache.load(sem)?.weekDates
        val (result, wd) = coroutineScope {
            val r = async { app.client.fetchSchedule(sem) }
            val w = async { app.client.fetchWeekDates() }
            r.await() to w.await()
        }
        // 诊断：教务实际返回的课表内容（课程数 + 全部课名，用于远程定位数据问题）
        android.util.Log.d(
            "ScheduleDiag",
            "fetchSchedule(${sem.label}) -> ${result.courses.size} 门: " +
                result.courses.joinToString("/") { "${it.name}(周${it.dayOfWeek}第${it.sections.firstOrNull()}节)" },
        )
        // 周次日期取失败/页面标着别的学期时沿用同学期上一份缓存：
        // 一次请求抖动不能把开学日抹掉（小部件与自动定位都靠它）
        val matchWd = wd.usableFor(sem, SchedulePageCache.semestersState.value.firstOrNull())
            ?: prevWd
        app.cache.save(sem, result, matchWd)
        // 手动/每日同步后顺带刷新调停补课基线读数（写盘由 DailySync/轮询负责，这里只重读）
        adjustRecords = runCatching { app.store.loadAdjustBaseline() }.getOrDefault(emptyList())
        courses = result.courses
        studentName = result.studentName
        weekDates = matchWd
        loading = false
        error = null
        ensureColorIndex(result.courses)
        pushWidget(result.courses, matchWd)
    }

    suspend fun loadSchedule(forceRefresh: Boolean = false) {
        val sem = selected ?: return
        val cached = app.cache.load(sem)
        if (!forceRefresh && cached != null && cached.fetchedAt == LocalDate.now()) {
            courses = cached.result.courses
            studentName = cached.result.studentName
            weekDates = cached.weekDates
            loading = false
            error = null
            ensureColorIndex(cached.result.courses)
            pushWidget(cached.result.courses, cached.weekDates)
            return
        }
        if (!forceRefresh && cached != null) {
            // 跨天旧缓存：先展示，后台更新
            courses = cached.result.courses
            studentName = cached.result.studentName
            weekDates = cached.weekDates
            loading = false
            error = null
            ensureColorIndex(cached.result.courses)
            pushWidget(cached.result.courses, cached.weekDates)
            scope.launch { runCatching { fetchAndApply(sem) } }
            return
        }
        loading = true
        error = null
        try {
            fetchAndApply(sem)
        } catch (e: JgException) {
            loading = false
            error = e.message
        } catch (e: Exception) {
            loading = false
            error = "网络错误：$e"
        }
    }

    /**
     * 只读盘：把该学期的磁盘缓存铺到页面上。返回值表示"读到过缓存文件"，
     * 与"有没有课"无关（空课表也是有效数据，不该继续转圈）。
     * 联网一律交给 [com.jgcampus.ui.sync.DailySync]，页面不再自己发请求。
     */
    suspend fun hydrateFromCache(): Boolean {
        val sems = app.cache.loadCachedSemestersWithData()
            .ifEmpty { app.cache.loadCachedSemesters() }
        if (sems.isEmpty()) return false
        semesters = sems
        // 冷启动默认学期：上次使用的（持久化记录，且不得是未来学期——混显时代的污染记录自动失效）
        // > 在授学期（今天落在其周次内）> 最新缓存学期（同样封顶）。
        // 首次使用无任何缓存时本函数返回 false，页面保持空白等每日同步（用户拍板 2026-12-20）。
        val currentRank = Semester(JgClient.guessCurrentTmId()).rank
        val weekOfToday = sems.associate { it.tmId to app.cache.load(it)?.weekDates?.weekOf(LocalDate.now()) }
        val sem = selected ?: run {
            val last = lastSemesterStore.load()?.takeIf { Semester(it).rank <= currentRank }
            val picked = last?.let { id -> sems.firstOrNull { it.tmId == id } }
                ?: pickDefaultSemester(sems, { s -> weekOfToday[s.tmId] }, currentRank)
            picked.also { selected = it }
        } ?: return false
        val cached = app.cache.load(sem) ?: return false
        courses = cached.result.courses
        studentName = cached.result.studentName
        weekDates = cached.weekDates
        ensureColorIndex(cached.result.courses)
        pushWidget(cached.result.courses, cached.weekDates)
        return true
    }

    suspend fun initLoad() {
        holidayAdjust = app.store.loadHolidayAdjust()
        // 切页返回：数据已从页面缓存恢复，所见即缓存
        if (SchedulePageCache.loadedState.value && courses.isNotEmpty()) {
            // 冷启动预热只搬课表与 loaded，颜色映射可能为空；不补的话首屏先画课名哈希
            // 兜底色，等每日同步写回映射色时整页换色
            if (courseColorIndex == null) ensureColorIndex(courses)
            loading = false
            return
        }
        // 当天首次打开不再全屏等课表：有旧缓存就先摆旧课表，同步进度落在底栏槽的芯片上。
        // 只有"连一个缓存文件都没有"（新装/清空数据后首启）才留在全屏加载，
        // 由每日同步决定结局——成功写入课程或写入全屏错误态。
        if (hydrateFromCache()) {
            SchedulePageCache.loadedState.value = true
            error = null
            loading = false
        } else {
            loading = DailySync.isRunning
        }
    }


    // 初始化完成后消费「更多」菜单（任意页面可达）留下的换学期/刷新请求：
    // 课表页在场时立即执行；不在场时换学期已置 loadedState=false，由上面的 initLoad 接管
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        initLoad()
        initialized = true
    }
    LaunchedEffect(
        initialized,
        SchedulePageCache.semesterVersionState.value,
        SchedulePageCache.refreshVersionState.value,
    ) {
        if (!initialized) return@LaunchedEffect
        if (SchedulePageCache.semesterVersionState.value > SchedulePageCache.semesterVersionConsumed) {
            SchedulePageCache.semesterVersionConsumed = SchedulePageCache.semesterVersionState.value
            loading = true
            loadSchedule() // 换学期重载（内部可能自动定位当前周）
        }
        if (SchedulePageCache.refreshVersionState.value > SchedulePageCache.refreshVersionConsumed) {
            SchedulePageCache.refreshVersionConsumed = SchedulePageCache.refreshVersionState.value
            loadSchedule(forceRefresh = true)
        }
    }

    // 侧栏展开时搜索/设置入口在侧栏，顶栏「更多」不再重复绘制
    val railHostsActions = LocalNavRailHostsActions.current

    // 课程详情对话框的选中课程与所在日期（ScheduleGrid 点击回调提升；"全部"页日期为 null）
    var detailCourse by remember { mutableStateOf<com.jgcampus.data.model.Course?>(null) }
    var detailDate by remember { mutableStateOf<LocalDate?>(null) }
    // 调课变化明细对话框（Task 3.3）：提示条与 overlay 对话框共用，声明在函数体作用域
    var showAdjustDialog by remember { mutableStateOf(false) }

    ScreenScaffold(
        // 页面自己的玻璃浮层（对话框等，主窗口坐标；全局「更多」菜单由外壳提供）
        overlay = {
        // 调课变化明细（Task 3.3）：提示条点按展开，关闭即消费掉摘要
        GlassDialog(
            visible = showAdjustDialog,
            onDismissRequest = { showAdjustDialog = false; DailySync.adjustSummaries.value = emptyList() },
            title = "调课变化",
            textString = DailySync.adjustSummaries.value.take(5).joinToString("\n") +
                if (DailySync.adjustSummaries.value.size > 5) "\n…等 ${DailySync.adjustSummaries.value.size} 条变化" else "",
            confirmText = "知道了",
            onConfirm = {
                showAdjustDialog = false
                DailySync.adjustSummaries.value = emptyList()
            },
            dismissText = null,
            onDismiss = {
                showAdjustDialog = false
                DailySync.adjustSummaries.value = emptyList()
            },
        )
        // 每日同步发现数据变了：玻璃对话框（原来的 Toast 会被切页销毁、也压不住底栏）
        GlassDialog(
            visible = pendingChanges.isNotEmpty(),
            onDismissRequest = { DailySync.changed.value = emptyList() },
            title = "数据有更新",
            textString = "本次同步检测到${pendingChanges.joinToString("、")}发生变化，" +
                "请留意最新的课程与安排。",
            confirmText = "知道了",
            onConfirm = { DailySync.changed.value = emptyList() },
            dismissText = null,
            onDismiss = { DailySync.changed.value = emptyList() },
        )
        // 备用通道只拿到当前学期：提示可完整收录补齐历史学期（等课表加载完再弹，不挡加载态）
        GlassDialog(
            visible = fallbackNotice && !loading,
            onDismissRequest = { SchedulePageCache.fallbackNoticeState.value = false },
            title = "学期列表不完整",
            textString = "教务 PC 课表接口暂不可用，已改用手机版备用通道，目前只能获取当前学期。" +
                "完整收录可补齐其他学期的课程、考试与成绩。",
            confirmText = "去完整收录",
            onConfirm = {
                SchedulePageCache.fallbackNoticeState.value = false
                onNavigate(12)
            },
            dismissText = "知道了",
            onDismiss = { SchedulePageCache.fallbackNoticeState.value = false },
        )
        // 会话失效：直接弹框引导重新登录（不再挂常驻芯片）
        GlassDialog(
            visible = showReloginInfo,
            onDismissRequest = { showReloginInfo = false },
            title = "需要重新登录",
            textString = "登录状态已失效。重新登录后才能继续同步课表、考试与成绩。",
            confirmText = "重新登录",
            onConfirm = {
                showReloginInfo = false
                onRelogin()
            },
            dismissText = "稍后",
            onDismiss = { showReloginInfo = false },
        )
        // 同步失败：说清楚现在看到的是缓存，并按需再跑一次
        GlassDialog(
            visible = showSyncFailInfo,
            onDismissRequest = { showSyncFailInfo = false },
            title = "同步失败",
            textString = "离线模式：展示本地缓存数据，联网后自动更新。",
            confirmText = "再试一次",
            onConfirm = {
                showSyncFailInfo = false
                DailySync.start(app)
            },
            dismissText = "关闭",
            onDismiss = { showSyncFailInfo = false },
        )
        // 周次跳转（液态玻璃对话框，两步式：先选周次，点「跳转」才提交）
        GlassDialog(
            visible = showWeekJump,
            onDismissRequest = { showWeekJump = false },
            title = "周次跳转",
            text = {
                val caption = MaterialTheme.colorScheme.onSurfaceVariant
                val week = pendingWeekF.roundToInt().coerceIn(1, weekCount)
                val currentWeek = weekDates?.weekOf(LocalDate.now())
                Text(
                    "周次 · 第 $week 周" + if (week == currentWeek) "（当前周）" else "",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = caption,
                )
                Spacer(Modifier.height(16.dp))
                // 采样对话框面板底色（GlassDialog 提供的纯色折射源）：
                // 滑块只折射对话框自身背景，不再透出下方课卡颜色
                LiquidSlider(
                    value = { pendingWeekF },
                    onValueChange = { v ->
                        // 每跨一整周振一次（与上方「第 N 周」读数同档位，连续拖动不会每像素都响）
                        val prev = pendingWeekF.roundToInt().coerceIn(1, weekCount)
                        val next = v.roundToInt().coerceIn(1, weekCount)
                        if (next != prev) Haptics.tick()
                        pendingWeekF = v
                    },
                    valueRange = 1f..weekCount.toFloat(),
                    visibilityThreshold = 0.01f,
                    backdrop = LocalDialogBackdrop.current ?: LocalAppBackdrop.current,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                )
            },
            confirmText = "跳转",
            onConfirm = {
                showWeekJump = false
                val targetWeek = pendingWeekF.roundToInt().coerceIn(1, weekCount)
                scope.launch { pagerState.scrollToPage(targetWeek) }
            },
            dismissText = "取消",
            onDismiss = { showWeekJump = false },
        )
    // 课程详情（玻璃对话框，从 ScheduleGrid 提升到 overlay 主窗口坐标）
    detailCourse?.let { c ->
        val date = detailDate
        val isSkipped = date != null && c.skipKey(date) in skippedKeys
        // 调休开启时该日可能整体放假/补班：手动「不上了」在放假日已无意义
        val holidayName = date?.let { if (holidayAdjust) HolidayAdjustCalendar.holidayName(it) else null }
        val makeup = date?.let { if (holidayAdjust) HolidayAdjustCalendar.makeupOf(it) else null }
        GlassDialog(
            visible = true,
            onDismissRequest = { detailCourse = null; detailDate = null },
            title = c.name,
            text = {
                val rows = mutableListOf(
                    "教师" to c.teacher,
                    "教室" to listOf(c.location, c.campus).filter { it.isNotEmpty() }.joinToString(" "),
                    "节次" to c.rawTime,
                    "周次" to c.weeksText,
                    "教学班" to c.className,
                    "课程性质" to c.type,
                    "学分" to (if (c.credit > 0) c.credit.toString() else ""),
                )
                // 按天标记：明示「不上了」只作用于这一次课
                if (date != null) {
                    rows.add(0, "本次日期" to "${date.monthValue}月${date.dayOfMonth}日")
                }
                when {
                    holidayName != null -> rows.add(0, "当天安排" to "${holidayName}放假，本节停课")
                    makeup != null -> {
                        val src = makeup.replaysDate
                        rows.add(
                            0,
                            "当天安排" to "调休补班，补 ${src.monthValue}月${src.dayOfMonth}日" +
                                "（周${"一二三四五六日"[src.dayOfWeek.value - 1]}）的课",
                        )
                    }
                }
                rows.filter { it.second.isNotEmpty() }.forEach { (label, value) ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.width(72.dp))
                        Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            },
            // 「不上了」：仅该日期当天半透明 + 小部件不显示；再次点击同卡可「要上课」恢复。
            // "全部"页无具体日期，无法确定是哪一次课 → 不提供标记按钮
            neutralText = if (date == null || holidayName != null) null else if (isSkipped) "要上课" else "不上了",
            neutralColor = if (isSkipped) Color(0xFF34B87A) else Color(0xFFFC3C57),
            onNeutral = {
                if (date != null) toggleSkip(c, date)
                detailCourse = null
                detailDate = null
            },
            confirmText = "关闭",
            onConfirm = { detailCourse = null; detailDate = null },
        )
    }        },
    ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (Wallpaper.shown) Color.Transparent else schedulePageBase(),
                    ),
            ) {
                // 页内常驻顶栏（随页面参与切页/push 动画；玻璃按钮折射顶栏局部内容）。
                // 周次选择器与学期标题同行（titleTrailing），对齐紧凑顶栏
                GlassTopBar(
                    title = selected?.label ?: "课表",
                    // 壁纸显示期间顶栏不再铺不透明底：否则课表上方会出现一条实心色带
                    backgroundColor = if (Wallpaper.shown) Color.Transparent else schedulePageBase(),
                    // 顶栏直接落在壁纸上：标题/后缀按背板亮度自适应取深墨或亮墨
                    contentColor = Wallpaper.adaptiveInk(MaterialTheme.colorScheme.onSurface),
                    titleTrailing = {
                        // 侧栏折叠胶囊压在顶栏中央：后缀随标题同步淡出并按需停用点击
                        val titleAlpha = LocalTopBarTitleAlphaValue.current
                        Row(
                            Modifier
                                .clickable(enabled = titleAlpha > 0.5f) {
                                    if (semesters.isNotEmpty()) showWeekJump = true
                                }
                                .padding(vertical = 4.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val sub = buildString {
                                if (showStudentName && studentName.isNotEmpty()) {
                                    append(studentName); append(" · ")
                                }
                                append(if (currentPage == 0) "全部课程" else "第 $currentPage 周")
                            }
                            val subInk = Wallpaper.adaptiveInk(
                                MaterialTheme.colorScheme.onSurfaceVariant,
                                variant = true,
                            ).copy(alpha = titleAlpha)
                            Text(sub, fontSize = 12.sp, color = subInk)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Filled.UnfoldMore, null, Modifier.size(14.dp), tint = subInk)
                        }
                    },
                    // 与系统相册对齐：右侧按钮离屏幕边缘留 18dp（默认 8dp 太贴边）
                    trailingEndPadding = 18.dp,
                    // 宽屏侧栏展开时「更多」入口在侧栏右上角，顶栏不再重复绘制
                    trailing = if (railHostsActions) {
                        null
                    } else {
                        {
                            // Miuix 玻璃按钮：既作全局菜单锚点（外壳统一创建的 host.moreAnchor），
                            // 打开期间由 anchor 隐藏本体并绘制替身，收起时缩回原位。
                            // 采样页面背景（底色/壁纸/压暗），不含页面内容与玻璃自身：
                            // 顶栏局部捕获层是透明的，玻璃材质拿不到背景、深浅色都显不出来。
                            val pageBackground = LocalPageBackgroundBackdrop.current
                            val moreBackdrop = remember(pageBackground) {
                                pageBackground?.let { KyantMiuixBackdrop(it) }
                            }
                            MiuixGlassIconButton(
                                onClick = {
                                    Haptics.tap()
                                    host.openMore(host.moreAnchor)
                                },
                                modifier = Modifier.glassPopupAnchor(host.moreAnchor, cornerRadius = 18.dp),
                                backdrop = moreBackdrop,
                                size = 36.dp,
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    "更多",
                                    Modifier
                                        .size(18.dp)
                                        .glassPopupAnchorContent(host.moreAnchor),
                                )
                            }
                        }
                    },
                )
                // 假期横幅 / 距放假倒数 + 权威周次灰字（规格 v1.1 §2.17）：
                // HolidayAdjustCalendar 离线表驱动，不联网；周次来自首页免登录校正（DailySync）。
                // 与「数据有更新」对话框互不相干；壁纸模式下提高不透明度保证可读。
                HolidayWeekBanner(app = app)
                // 天气卡（PRD §2.15）：Open-Meteo 低频缓存，辅助「要不要带伞」；失败静默不显示
                WeatherCard()
                // 调课变化提示条（Task 3.3）：DailySync diff 摘要，点按展开明细
                if (DailySync.adjustSummaries.value.isNotEmpty()) {
                    AdjustChangeBanner(
                        count = DailySync.adjustSummaries.value.size,
                        onClick = { Haptics.tap(); showAdjustDialog = true },
                    )
                }

                // 停课显示开关：仅当存在本人相关的停课记录时出现（选中=置灰显示，取消=完全隐藏）
                if (cancelMarks.isNotEmpty()) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                        FilterChip(
                            selected = showCancelled,
                            onClick = {
                                Haptics.tap()
                                showCancelled = !showCancelled
                            },
                            label = { Text("显示停课 ${cancelMarks.size}", fontSize = 12.sp) },
                        )
                    }
                }

                // 离线不再有页内横幅：当日同步失败只由底栏那颗「同步失败」芯片说明，
                // 点它才展开说明对话框（避免横幅与芯片同时出现）。
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        loading -> Column(
                            Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(16.dp))
                            Text("正在获取课表，首次可能需检测可用学期...")
                        }
                        error != null -> Column(
                            Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(12.dp))
                            Text(error!!, textAlign = TextAlign.Center, fontSize = 14.sp)
                            Spacer(Modifier.height(16.dp))
                            FilledTonalButton(onClick = {
                                error = null
                                loading = true
                                DailySync.start(app)
                            }) { Text("重试") }
                        }
                        courses.isEmpty() -> Column(
                            Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Outlined.EventBusy, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                            Spacer(Modifier.height(12.dp))
                            Text("本学期暂无课程")
                        }
                        else -> {
                            val wd = weekDates
                            Box(Modifier.fillMaxSize()) {
                                HorizontalPager(
                                    state = pagerState,
                                    // 快调条展开时全量预组合所有周页（拖动换页零组合成本）；
                                    // 平时只组合相邻页，避免切 tab 回来时重组 20 个周页
                                    beyondViewportPageCount = if (quickWeekActive) weekCount else 1,
                                    modifier = Modifier.fillMaxSize(),
                                ) { page ->
                                    if (page == 0) {
                                        ScheduleGrid(
                                            courses = courses,
                                            showTeacherName = showTeacherName,
                                            showGridLines = showGridLines,
                                            courseColorIndex = courseColorIndex,
                                            skippedKeys = skippedKeys,
                                            onCourseDetail = { c, d -> detailCourse = c; detailDate = d },
                                        )
                                    } else {
                                        val dates = wd?.let { (1..7).map { d -> it.dateOf(page, d) } }
                                        ScheduleGrid(
                                            courses = courses,
                                            currentWeek = page,
                                            currentWeekDates = dates,
                                            showTeacherName = showTeacherName,
                                            showGridLines = showGridLines,
                                            courseColorIndex = courseColorIndex,
                                            skippedKeys = skippedKeys,
                                            holidayAdjust = holidayAdjust,
                                            weekDates = wd,
                                            todoBadgeCount = todayTodos.size,
                                            todoBadgeUrgent = todoBadgeUrgent,
                                            onTodoBadgeTap = { onNavigate(13) },
                                            adjustCards = adjustCards,
                                            cancelMarks = cancelMarks,
                                            hideCancelled = !showCancelled,
                                            onCourseDetail = { c, d -> detailCourse = c; detailDate = d },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
}

/** 警示红：与考试页「回顾中」按钮同色（同步失败 / 重新登录芯片的底色） */
