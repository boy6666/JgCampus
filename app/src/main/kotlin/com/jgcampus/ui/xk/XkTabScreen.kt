/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.JgApplication
import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.core.model.XkRound
import com.jgcampus.data.model.kDefaultSectionTimes
import com.jgcampus.data.store.KcCourseLibLoader
import com.jgcampus.data.store.XkLocalStore
import com.jgcampus.data.store.XkPhase
import com.jgcampus.data.store.XkTermData
import com.jgcampus.data.store.XkCollector
import com.jgcampus.data.store.XkProgress
import com.jgcampus.ui.ScreenScaffold
import com.jgcampus.ui.schedule.ScheduleGrid
import java.io.File
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * 选课搭建器首屏（PRD §2.20，Task 15A.4）：底栏第 4 tab「选课」。
 * 首屏 = 轮次状态条（倒计时以教务服务器时间为准）+ 学分按轮次分类小计 vs 上限 +
 * 候选清单展开 + 下学期课表网格（复用 ScheduleGrid）。
 * 红线：App 无任何选课提交入口；去教务深链常驻（Task 15A.7 加显式引导卡）。
 * 真正选课仍在教务系统完成——本页只做规划与冲突预检。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XkTabScreen() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val app = JgApplication.deps(ctx)
    val scope = rememberCoroutineScope()

    var termData by remember { mutableStateOf<XkTermData?>(null) }
    var serverTime by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    // 已选课程班 id（DataStore 持久化，Task 15A.6）
    val selectedIds = remember { mutableStateListOf<Int>() }
    val selectionPrefs = remember { com.jgcampus.data.store.XkSelectionPrefs(app) }
    // 筛选（Task 15A.5）：本地即搜 + chips
    var filterOpen by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(XkFilter()) }
    // 轮次类型切换（2026-12-21 用户反馈）：null=全部轮次；候选列表按它预过滤
    var activeRoundId by remember { mutableStateOf<Int?>(null) }
    // 课程班详情（Task 15A.6）：null=关闭
    var detailId by remember { mutableStateOf<Int?>(null) }
    var timetableCourses by remember { mutableStateOf(emptyList<com.jgcampus.data.model.Course>()) }

    fun persistSelection() {
        scope.launch { runCatching { selectionPrefs.save(selectedIds.toList()) } }
    }

    val store = remember { XkLocalStore(File(app.filesDir, "xk_store_v1")) }
    // 大纲数据源 = 课程库按需检索（feat/xk-syllabus-sync，2026-12-22 用户拍板）：
    // 主干名 filter 服务端检索（约 400 请求/2 分钟）而非全量 240 页索引
    // （KcCourseLibLoader 全量方案保留在库中备查，未接线）。
    val collector = remember {
        XkCollector(
            store = store,
            fetchRounds = { app.client.fetchXkIndex().rounds },
            fetchClassPage = { entryUrl, page, viewState ->
                app.client.fetchXkClasses(entryUrl, page, viewState)
            },
            searchCourseLib = { kw ->
                runCatching { app.client.searchCourseLib(kw) }.getOrDefault(emptyList())
            },
            fetchSyllabusHtml = { url -> app.client.fetchSyllabusHtml(url) },
            onProgress = { p ->
                progressText = when (p.phase) {
                    XkPhase.CLASSES -> "类班 ${p.current}/${p.total}"
                    XkPhase.SYLLABUS -> "大纲匹配 ${p.current}/${p.total}"
                }
            },
        )
    }

    LaunchedEffect(Unit) {
        termData = runCatching { store.loadLatest() }.getOrNull()
        runCatching { selectionPrefs.flow().firstOrNull() }.getOrNull()?.let {
            selectedIds.clear()
            selectedIds.addAll(it)
        }
        loading = false
    }

    // 刷新节流（Task 15A.7）：60s 防脚本误判；时间戳 saveable 跨进程保留
    var lastRefreshAt by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableLongStateOf(0L)
    }

    fun refresh() {
        val gate = XkRefreshGate(lastRefreshAt)
        val now = System.currentTimeMillis()
        if (!gate.canRefresh(now)) {
            errorText = "刷新过于频繁（60 秒限一次），${gate.remainingSeconds(now)} 秒后可再试"
            return
        }
        if (refreshing) return
        lastRefreshAt = now
        scope.launch {
            refreshing = true
            errorText = null
            try {
                val snapshot = app.client.fetchXkIndex()
                serverTime = snapshot.serverTime
                progressText = "拉取全部轮次课程班…"
                // 断点续拉：尚无完整数据（首拉中断）接着补；有数据=全部刷新全量覆盖
                val resume = termData == null
                val data = collector.collectAllRounds(resume = resume)
                    ?: throw IllegalStateException("当前没有可用的选课轮次")
                termData = data
                progressText = null
            } catch (e: Exception) {
                progressText = null
                errorText = e.message ?: "拉取失败"
            } finally {
                refreshing = false
            }
        }
    }

    ScreenScaffold {
        if (loading) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            return@ScreenScaffold
        }
        val data = termData
        if (data == null || data.rounds.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                XkBootstrapCard(
                    progressText = progressText,
                    throttleText = XkRefreshGate(lastRefreshAt)
                        .remainingSeconds(System.currentTimeMillis())?.let { "$it 秒后可再刷新" },
                    errorText = errorText,
                    busy = refreshing,
                    onStart = { refresh() },
                )
            }
            return@ScreenScaffold
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // 轮次状态条
            data.rounds.forEach { round ->
                RoundStatusRow(round, serverTime)
                HorizontalDivider(Modifier.padding(start = 16.dp))
            }
            // 学分合计条（按轮次分类小计 vs 上限，超限红字）
            val subtotals = creditSubtotals(
                rounds = data.rounds,
                selected = data.classes.filter { it.id in selectedIds },
            )
            if (subtotals.isNotEmpty()) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    subtotals.forEach { s ->
                        val scheme = MaterialTheme.colorScheme
                        Text(
                            "${roundShortName(s.roundName)} ${s.label}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (s.overLimit) scheme.error else scheme.onSurfaceVariant,
                            modifier = Modifier
                                .background(
                                    (if (s.overLimit) scheme.error else scheme.primary).copy(alpha = 0.10f),
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            // 候选清单展开
            val selected = data.classes.filter { it.id in selectedIds }
            if (selected.isNotEmpty()) {
                Text(
                    "已选 ${selected.size} 门（点击移除）",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                selected.forEach { cls ->
                    SelectedClassRow(
                        cls = cls,
                        clashed = findClashPairs(selected).any {
                            it.firstId == cls.id || it.secondId == cls.id
                        },
                        onTap = { detailId = cls.id },
                    )
                }
                HorizontalDivider()
            }
            // 轮次类型切换（创新创业/通识/技能/专业…）：候选列表按它预过滤
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                androidx.compose.material3.FilterChip(
                    selected = activeRoundId == null,
                    onClick = { activeRoundId = null },
                    label = { Text("全部轮次", fontSize = 12.sp) },
                )
                data.rounds.forEach { r ->
                    androidx.compose.material3.FilterChip(
                        selected = activeRoundId == r.id,
                        onClick = { activeRoundId = r.id },
                        label = { Text(roundShortName(r.name), fontSize = 12.sp) },
                    )
                }
            }
            // 选课筛选（Task 15A.5）：搜索+星期/节次/老师/有无闭卷 → 结果列表
            val syllabi = data.syllabi
            val pool = data.classes.filter { activeRoundId == null || it.roundId == activeRoundId }
            val filtered = applyFilter(pool, filter, syllabi)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { filterOpen = !filterOpen }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (filterOpen) "收起筛选" else "筛选课程",
                    fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                filterSummary(filter, filtered.size)?.let {
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (filterOpen) {
                XkFilterPanel(
                    filter = filter,
                    teachers = teacherOptions(data.classes),
                    onChanged = { filter = it },
                )
                HorizontalDivider()
            }
            if (filter.isActive) {
                filtered.forEach { cls ->
                    XkResultRow(
                        cls = cls,
                        badge = examBadge(cls, syllabi),
                        noSyllabus = cls.baseName in data.unmatchedBaseNames,
                        alreadySelected = cls.id in selectedIds,
                        onTap = { detailId = cls.id },
                        onAdd = {
                            if (cls.id !in selectedIds) {
                                selectedIds.add(cls.id)
                                persistSelection()
                            }
                        },
                    )
                }
                HorizontalDivider()
            }
            // 刷新入口（60s 节流；2026-12-22 用户拍板：全部刷新=类班+匹配+大纲全量覆盖）
            Text(
                if (refreshing) (progressText ?: "刷新中…") else "全部刷新",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable(enabled = !refreshing) { refresh() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
            errorText?.let {
                Text(
                    it,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            // 下学期课表网格（复用课表渲染；周次不筛——下学期未开课，全部展示）。
            // ⚠️ 必须给确定高度：本页外层是 verticalScroll Column（给孩子的 maxHeight=∞），
            // 而 ScheduleGrid 内部自带 verticalScroll + BoxWithConstraints 直传约束——
            // 无界嵌入会在测量阶段抛 IllegalStateException（垂直滚动套垂直滚动，
            // 2026-12-21 真机实证）。612dp = 表头 40 + 13 行 × 紧凑行高下限 44。
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp + 44.dp * kDefaultSectionTimes.size),
            ) {
                ScheduleGrid(
                    courses = selected.map { toGridCourse(it) },
                    showTeacherName = true,
                )
            }
            Spacer(Modifier.height(24.dp))
        }

        // 课程班详情（Task 15A.6）：大纲多版本+考核表+冲突预检+添加/移除/换班。
        // 已有课表源暂空（下学期课表发布后接线，纯函数合同已测——13C.3 反向复用）
        data.classes.firstOrNull { it.id == detailId }?.let { detailCls ->
            val selectedNow = data.classes.filter { it.id in selectedIds }
            CourseClassDetailDialog(
                cls = detailCls,
                syllabusEntries = data.syllabi[detailCls.baseName].orEmpty(),
                clashTexts = clashTexts(
                    detailCls,
                    selectedNow.filter { it.id != detailCls.id },
                    timetableCourses,
                ),
                alreadySelected = detailCls.id in selectedIds,
                siblings = data.classes.filter { it.baseName == detailCls.baseName },
                onDismiss = { detailId = null },
                onToggleSelect = {
                    if (detailCls.id in selectedIds) selectedIds.remove(detailCls.id)
                    else selectedIds.add(detailCls.id)
                    persistSelection()
                    detailId = null
                },
                onSwapTo = { target ->
                    val next = swapClass(selectedIds.toList(), detailCls.id, target.id)
                    selectedIds.clear()
                    selectedIds.addAll(next)
                    persistSelection()
                    detailId = null
                },
            )
        }
    }
}

/** 轮次状态行：名称 + 三态门控倒计时（服务器时间为锚）。 */
@Composable
private fun RoundStatusRow(round: XkRound, serverTime: String?) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val status = deriveRoundStatus(round, serverTime)
    val scheme = MaterialTheme.colorScheme
    val phaseColor = when (status.phase) {
        XkRoundPhase.NOT_STARTED -> scheme.onSurfaceVariant
        XkRoundPhase.ONGOING -> Color(0xFF34C759)
        XkRoundPhase.ENDED -> scheme.outline
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            round.name,
            fontSize = 14.sp, fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                status.countdownText,
                fontSize = 12.sp, fontWeight = FontWeight.Medium, color = phaseColor,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "上限 ${round.creditMax} 学分 · ${round.roundRule}",
                fontSize = 12.sp, color = scheme.onSurfaceVariant,
            )
        }
        if (status.phase == XkRoundPhase.ONGOING) {
            // 状态门控（PRD §2.20）：进行中=「去教务系统选课」深链显著。
            // 红线：App 无任何选课提交入口，正式选课只在教务系统完成。
            Spacer(Modifier.height(4.dp))
            Text(
                "去教务系统选课 →",
                fontSize = 13.sp, fontWeight = FontWeight.Medium,
                color = Color(0xFF34C759),
                modifier = Modifier
                    .clickable {
                        runCatching {
                            // 红线：仅深链跳转教务（轮次入口双态 URL），App 内无任何提交动作
                            val path = round.entryUrl.ifEmpty {
                                "/student/index.php?c=Xk&a=index"
                            }
                            val intent = android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("http://jw.xujc.com$path"),
                            )
                            ctx.startActivity(intent)
                        }
                    }
                    .background(
                        Color(0xFF34C759).copy(alpha = 0.12f),
                        RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/** 已选课程班行：撞课红字提示；点击移除（15A.6 换长按+换班）。 */
@Composable
private fun SelectedClassRow(cls: XkCourseClass, clashed: Boolean, onTap: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                cls.baseName,
                fontSize = 14.sp, fontWeight = FontWeight.Medium,
                color = if (clashed) scheme.error else scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${cls.credit} 学分",
                fontSize = 12.sp, color = scheme.onSurfaceVariant,
            )
        }
        Text(
            buildString {
                append(cls.teacher.ifEmpty { "教师待定" })
                append(" · ")
                append(cls.timeText.ifEmpty { "时间待定" })
                append(" · 限 ")
                append(cls.limit)
            },
            fontSize = 12.sp, color = scheme.onSurfaceVariant,
        )
    }
}

/** 轮次名缩略：取「学期」后缀前的类型段（"2026—2027学年第二学期通识选修课"→"通识选修课"）。 */
private fun roundShortName(name: String): String =
    Regex("""学年第?.{1,2}学期(.+)$""").find(name)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
        ?: name
