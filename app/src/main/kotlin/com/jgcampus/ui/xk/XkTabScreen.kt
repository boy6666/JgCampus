/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jgcampus.JgApplication
import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.core.model.XkRound
import com.jgcampus.data.model.kDefaultSectionTimes
import com.jgcampus.data.store.KcCourseLibLoader
import com.jgcampus.data.store.XkCollector
import com.jgcampus.data.store.XkLocalStore
import com.jgcampus.data.store.XkSelectionPrefs
import com.jgcampus.data.store.XkTermData
import com.jgcampus.ui.ScreenScaffold
import com.jgcampus.ui.TabletUi
import com.jgcampus.ui.glass.GlassTopBar
import com.jgcampus.ui.glass.PageGlassCard
import com.jgcampus.ui.schedule.ScheduleGrid
import com.jgcampus.ui.theme.RadiusTokens
import com.jgcampus.ui.theme.TypeTokens
import com.jgcampus.ui.theme.appPageBase
import com.jgcampus.ui.theme.semanticColors
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Snackbar
import top.yukonga.miuix.kmp.basic.SnackbarColors
import top.yukonga.miuix.kmp.basic.SnackbarData
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarVisuals

/**
 * 选课搭建器首屏（PRD §2.20，Task 15A.4）：底栏第 4 tab「选课」。
 * 首屏 = 轮次状态条（倒计时以教务服务器时间为准）+ 学分按轮次分类小计 vs 上限 +
 * 候选清单展开 + 下学期课表网格（复用 ScheduleGrid）。
 * 红线：App 无任何选课提交入口；去教务深链常驻（Task 15A.7 加显式引导卡）。
 * 真正选课仍在教务系统完成——本页只做规划与冲突预检。
 *
 * 结构（第二轮深化）：
 * - 页内常驻顶栏 [GlassTopBar]「选课」（对齐学习/课表页），加载中/未拉数据/正常列表三态都在，
 *   固定在 Column 顶部占位（不叠层），状态栏内衬由顶栏自己处理——页面侧不再加 statusBarsPadding；
 * - 外层改 [LazyColumn]：188 个课程班不再一次性组合，只组合视口内的行；
 * - 四段分区（轮次 / 已选 / 选课池 / 课表）各带 stickyHeader 分区标题；
 * - 平板（[TabletUi] 开启且 ≥600dp）左右双栏：左栏列表、右栏课表常驻；
 * - 移除已选课程可撤销（底部 Snackbar「已移除《X》· 撤销」）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XkTabScreen() {
    val ctx = LocalContext.current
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
    val selectionPrefs = remember { XkSelectionPrefs(app) }
    // 筛选（Task 15A.5）：本地即搜 + chips
    var filterOpen by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(XkFilter()) }
    // 轮次类型切换（2026-12-21 用户反馈）：null=全部轮次；候选列表按它预过滤
    var activeRoundId by remember { mutableStateOf<Int?>(null) }
    // 课程班详情（Task 15A.6）：null=关闭
    var detailId by remember { mutableStateOf<Int?>(null) }
    var timetableCourses by remember { mutableStateOf(emptyList<com.jgcampus.data.model.Course>()) }
    // 移除撤销条：非 null 时页面底部显示「已移除《X》· 撤销」
    var undo by remember { mutableStateOf<XkUndo?>(null) }

    fun persistSelection() {
        scope.launch { runCatching { selectionPrefs.save(selectedIds.toList()) } }
    }

    /** 加入已选（幂等）：结果卡「添加」与撤销共用。 */
    fun addSelected(cls: XkCourseClass) {
        if (cls.id !in selectedIds) {
            selectedIds.add(cls.id)
            persistSelection()
        }
    }

    /**
     * 移除已选 + 可撤销：移除后弹 Snackbar，4 秒内点「撤销」恢复。
     * 撤销只需把 id 加回——已选列表按 data.classes 的顺序渲染，视觉顺序自动复原。
     */
    fun removeSelected(cls: XkCourseClass) {
        if (!selectedIds.remove(cls.id)) return
        persistSelection()
        undo = XkUndo(message = "已移除《${cls.baseName}》") { addSelected(cls) }
    }

    val store = remember { XkLocalStore(File(app.filesDir, "xk_store_v1")) }
    // 课程库索引（Phase 15A.0 ①③ 接线）：全量抓一次缓存 24h/7 天，主干名→多版本大纲链接；
    // awaitTurn 让收集器的 dgv2 正文逐门抓取与索引抓取共用同一节拍器（≈5 req/s 上限）
    val kcLib = remember {
        KcCourseLibLoader(
            cacheFile = File(app.filesDir, "kc_lib_index.json"),
            fetchPage = { page -> app.client.fetchKcCourseLibPage(page) },
        )
    }
    val collector = remember {
        XkCollector(
            store = store,
            fetchRounds = { app.client.fetchXkIndex().rounds },
            fetchClassPage = { entryUrl, page, viewState ->
                app.client.fetchXkClasses(entryUrl, page, viewState)
            },
            fetchSyllabusHtml = { url ->
                kcLib.awaitTurn()
                app.client.fetchSyllabusHtml(url)
            },
            courseLib = { kcLib.load() },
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
    var lastRefreshAt by rememberSaveable { mutableLongStateOf(0L) }

    // 撤销条 4 秒后自动消失（undo 变化即重置计时；页面销毁随 LaunchedEffect 一起取消）
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(UndoSnackbarMillis)
            undo = null
        }
    }

    fun refresh() {
        val gate = XkRefreshGate(lastRefreshAt)
        val now = System.currentTimeMillis()
        // 冷却期入口已前置禁用（XkRefreshRow / XkBootstrapCard），这里只做最后一道兜底
        if (!gate.canRefresh(now)) return
        if (refreshing) return
        lastRefreshAt = now
        scope.launch {
            refreshing = true
            errorText = null
            try {
                val snapshot = app.client.fetchXkIndex()
                serverTime = snapshot.serverTime
                progressText = "拉取全部轮次课程班…"
                val data = collector.collectAllRounds()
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
            // 顶栏三态常驻（加载中/未拉数据/正常列表）：顶栏在 Column 顶部占位、不叠层，
            // 状态栏内衬由 GlassTopBar 内部处理，页面侧不再重复加 statusBarsPadding
            Column(Modifier.fillMaxSize()) {
                GlassTopBar(title = "选课")
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            return@ScreenScaffold
        }
        val data = termData
        if (data == null || data.rounds.isEmpty()) {
            Column(Modifier.fillMaxSize()) {
                GlassTopBar(title = "选课")
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    XkBootstrapCard(
                        progressText = progressText,
                        lastRefreshAtMs = lastRefreshAt,
                        errorText = errorText,
                        busy = refreshing,
                        onStart = { refresh() },
                    )
                }
            }
            return@ScreenScaffold
        }

        val selected = data.classes.filter { it.id in selectedIds }
        val clashPairs = findClashPairs(selected)
        val syllabi = data.syllabi
        val pool = data.classes.filter { activeRoundId == null || it.roundId == activeRoundId }
        val filtered = applyFilter(pool, filter, syllabi)
        val subtotals = creditSubtotals(rounds = data.rounds, selected = selected)

        // 平板双栏（TabletUi Beta 开关 + ≥600dp）：左列表 / 右课表常驻；手机保持单列
        val isTwoPane = TabletUi.enabled.value && LocalConfiguration.current.screenWidthDp >= 600

        // 列表内容（LazyListScope 扩展）：双栏时课表移出列表（右栏常驻），单列时作为末尾分区
        val listContent: LazyListScope.(showSchedule: Boolean) -> Unit = { showSchedule ->
            // ── 概览：轮次状态条 + 学分小计 ──
            // 注意：key 必须唯一——课程班 id 取自教务表格序号（分页可能重复），
            // 直接拿 id 当 key 会撞 key 抛 IllegalArgumentException，故拼上区间内下标。
            stickyHeader(key = "h-rounds") { SectionHeader("选课轮次") }
            itemsIndexed(data.rounds, key = { i, r -> "round-$i-${r.id}" }) { _, round ->
                RoundStatusRow(round, serverTime)
                HorizontalDivider(Modifier.padding(start = 16.dp))
            }
            if (subtotals.isNotEmpty()) {
                item(key = "credits") {
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        subtotals.forEach { CreditChip(it) }
                    }
                }
            }

            // ── 已选：行可进详情，行尾「移除」按钮可撤销 ──
            if (selected.isNotEmpty()) {
                stickyHeader(key = "h-selected") {
                    SectionHeader("已选 ${selected.size} 门", trailing = "点行看详情 · 移除可撤销")
                }
                itemsIndexed(selected, key = { i, c -> "sel-$i-${c.id}" }) { _, cls ->
                    SelectedClassRow(
                        cls = cls,
                        clashed = clashPairs.any { it.firstId == cls.id || it.secondId == cls.id },
                        onTap = { detailId = cls.id },
                        onRemove = { removeSelected(cls) },
                    )
                }
                item(key = "sel-divider") { HorizontalDivider() }
            }

            // ── 选课池：轮次 chips + 筛选面板 + 课程班结果 ──
            stickyHeader(key = "h-pool") { SectionHeader("选课池", trailing = "${filtered.size} 门") }
            item(key = "round-chips") {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    XkFilterChip(
                        label = "全部轮次",
                        selected = activeRoundId == null,
                        onClick = { activeRoundId = null },
                    )
                    data.rounds.forEach { r ->
                        XkFilterChip(
                            label = roundShortName(r.name),
                            selected = activeRoundId == r.id,
                            onClick = { activeRoundId = r.id },
                        )
                    }
                }
            }
            // 选课筛选（Task 15A.5）：搜索+星期/节次/老师/有无闭卷 → 结果列表
            item(key = "filter-toggle") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (filterOpen) "收起筛选面板" else "展开筛选面板",
                        ) { filterOpen = !filterOpen }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (filterOpen) "收起筛选" else "筛选课程",
                        fontSize = TypeTokens.bodyLarge, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    filterSummary(filter, filtered.size)?.let {
                        Text(it, fontSize = TypeTokens.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (filterOpen) {
                item(key = "filter-panel") {
                    XkFilterPanel(
                        filter = filter,
                        teachers = teacherOptions(data.classes),
                        onChanged = { filter = it },
                    )
                }
            }
            // 选课池(D)：默认展示全部课程班，筛选只是收窄手段（修复「不筛就没课」）。
            if (filtered.isEmpty()) {
                item(key = "pool-empty") {
                    Text(
                        if (pool.isEmpty()) "该轮次暂无课程班" else "没有符合条件的课程班",
                        fontSize = TypeTokens.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            } else {
                itemsIndexed(filtered, key = { i, c -> "pool-$i-${c.id}" }) { _, cls ->
                    XkResultRow(
                        cls = cls,
                        badge = examBadge(cls, syllabi),
                        alreadySelected = cls.id in selectedIds,
                        onTap = { detailId = cls.id },
                        onAdd = { addSelected(cls) },
                    )
                }
            }
            item(key = "refresh") {
                XkRefreshRow(
                    lastRefreshAtMs = lastRefreshAt,
                    refreshing = refreshing,
                    progressText = progressText,
                    errorText = errorText,
                    onRefresh = { refresh() },
                )
            }

            // ── 课表（单列时在列表末尾；双栏时移到右栏常驻）──
            if (showSchedule) {
                stickyHeader(key = "h-schedule") { SectionHeader("下学期课表") }
                item(key = "schedule") {
                    XkScheduleCard(selected, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
            }
            item(key = "tail") { Spacer(Modifier.height(24.dp)) }
        }

        // 顶栏固定在顶部（不随列表滚动），内容区占剩余高度：
        // 顶栏在 Column 里占位、不叠层，所以下面的 stickyHeader 分区标题不会被它盖住。
        Column(Modifier.fillMaxSize()) {
            GlassTopBar(title = "选课")
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (isTwoPane) {
                    Row(Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = rememberLazyListState(),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                        ) { listContent(false) }
                        // 右栏：课表常驻（自身可滚动，避免矮屏溢出）
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .navigationBarsPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            XkScheduleCard(selected)
                        }
                    }
                } else {
                    LazyColumn(
                        state = rememberLazyListState(),
                        modifier = Modifier.fillMaxSize(),
                        // 底部留白：玻璃底栏（54dp 圆钮 + 浮动边距）与手势条
                        contentPadding = PaddingValues(bottom = 100.dp),
                    ) { listContent(true) }
                }
                // 撤销条：贴底（底栏上方），只占自身尺寸，不拦截列表触摸
                XkUndoSnackbar(
                    undo = undo,
                    onUndo = {
                        undo?.onUndo()
                        undo = null
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = if (isTwoPane) 24.dp else 96.dp),
                )
            }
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
                    if (detailCls.id in selectedIds) removeSelected(detailCls) else addSelected(detailCls)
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

/** 撤销条停留时长（毫秒）：够看清 + 够点到「撤销」，又不至于挡视线。 */
private const val UndoSnackbarMillis = 4000L

/** 撤销条数据：移除已选课程后短暂显示，点「撤销」恢复。 */
private data class XkUndo(val message: String, val onUndo: () -> Unit)

/**
 * 移除撤销条（Miuix [Snackbar] 视觉 + 自建轻量宿主）：
 * 不用 Miuix 的 SnackbarHost——它内含 LazyColumn 会撑满整屏并吃掉滚动/点击；
 * 这里只用一个贴底的 Box，内容尺寸由 Snackbar 自身决定，其余区域触摸穿透。
 * Snackbar 自带 liveRegion，读屏会播报「已移除《X》」。
 */
@Composable
private fun XkUndoSnackbar(
    undo: XkUndo?,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 退场动画期间仍需绘制上一次的内容（undo 已置 null）
    var last by remember { mutableStateOf<XkUndo?>(null) }
    SideEffect { if (undo != null) last = undo }
    AnimatedVisibility(
        visible = undo != null,
        modifier = modifier,
        enter = slideInVertically { it / 2 } + fadeIn(),
        exit = slideOutVertically { it / 2 } + fadeOut(),
    ) {
        val shown = undo ?: last
        if (shown != null) {
            val scheme = MaterialTheme.colorScheme
            val data = remember(shown) { XkUndoSnackbarData(shown.message, onUndo) }
            Snackbar(
                data = data,
                colors = SnackbarColors(
                    // 反色条：浅色主题深底浅字、深色主题浅底深字（对齐 Miuix 默认 snackbar 观感）
                    containerColor = scheme.inverseSurface,
                    contentColor = scheme.inverseOnSurface,
                    actionContainerColor = scheme.primary,
                    actionContentColor = scheme.onPrimary,
                    dismissActionContentColor = scheme.inverseOnSurface.copy(alpha = 0.6f),
                ),
            )
        }
    }
}

/** [Snackbar] 的数据源：动作=撤销；自动消失由页面侧计时（宿主不自带计时）。 */
private class XkUndoSnackbarData(
    message: String,
    private val onAction: () -> Unit,
) : SnackbarData {
    override val visuals = SnackbarVisuals(
        message = message,
        actionLabel = "撤销",
        withDismissAction = false,
        duration = SnackbarDuration.Custom(UndoSnackbarMillis),
    )

    override suspend fun dismiss() = Unit

    override suspend fun performAction() = onAction()
}

/**
 * sticky 分区标题：不透明页面基色底（滚动内容从下方穿过时被遮住）+ heading 语义。
 */
@Composable
private fun SectionHeader(text: String, trailing: String? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(appPageBase())
            .semantics { heading() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = TypeTokens.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(trailing, fontSize = TypeTokens.labelLarge, color = scheme.onSurfaceVariant)
        }
    }
}

/**
 * 下学期课表卡（复用课表渲染；周次不筛——下学期未开课，全部展示）。
 * 玻璃只做容器卡（视觉规范），30 色彩虹课程卡保留不改。
 * ⚠️ 必须给确定高度：外层是 LazyColumn item / verticalScroll（给孩子的 maxHeight=∞），
 * 而 ScheduleGrid 内部自带 verticalScroll + BoxWithConstraints 直传约束——
 * 无界嵌入会在测量阶段抛 IllegalStateException（垂直滚动套垂直滚动，2026-12-21 真机实证）。
 * 612dp = 表头 40 + 13 行 × 紧凑行高下限 44。
 */
@Composable
private fun XkScheduleCard(
    selected: List<XkCourseClass>,
    modifier: Modifier = Modifier,
) {
    PageGlassCard(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .height(40.dp + 44.dp * kDefaultSectionTimes.size),
        ) {
            ScheduleGrid(
                courses = selected.map { toGridCourse(it) },
                showTeacherName = true,
            )
        }
    }
}

/** 轮次状态行：名称 + 三态门控倒计时胶囊（服务器时间为锚）+ 进行中深链 CTA。 */
@Composable
private fun RoundStatusRow(round: XkRound, serverTime: String?) {
    val ctx = LocalContext.current
    val status = deriveRoundStatus(round, serverTime)
    val scheme = MaterialTheme.colorScheme
    val sem = semanticColors()
    var openError by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            round.name,
            fontSize = TypeTokens.bodyLarge, fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundStatusPill(status.phase, status.countdownText)
            Spacer(Modifier.width(8.dp))
            Text(
                "上限 ${round.creditMax} 学分 · ${round.roundRule}",
                fontSize = TypeTokens.labelLarge, color = scheme.onSurfaceVariant,
            )
        }
        if (status.phase == XkRoundPhase.ONGOING) {
            // 状态门控（PRD §2.20）：进行中=「去教务系统选课」深链显著（success 实底胶囊）。
            // 红线：App 无任何选课提交入口，正式选课只在教务系统完成——仅深链跳转。
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(RadiusTokens.pill))
                    .background(sem.success)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "在浏览器打开教务系统",
                    ) {
                        runCatching {
                            val path = round.entryUrl.ifEmpty {
                                "/student/index.php?c=Xk&a=index"
                            }
                            val intent = android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("http://jw.xujc.com$path"),
                            )
                            ctx.startActivity(intent)
                            openError = null
                        }.onFailure {
                            openError = "未能打开教务系统，请手动访问 jw.xujc.com"
                        }
                    }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp)
                    .semantics {
                        contentDescription = "去教务系统选课（外部链接，${roundShortName(round.name)}）"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = sem.onSuccess,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "去教务系统选课",
                        fontSize = TypeTokens.bodyLarge, fontWeight = FontWeight.Medium,
                        color = sem.onSuccess,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("→", fontSize = TypeTokens.bodyLarge, color = sem.onSuccess)
                }
            }
            openError?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, fontSize = TypeTokens.micro, color = sem.danger)
            }
        }
    }
}

/** 轮次状态胶囊：未开始=info 淡底 / 进行中=success 实底白字 / 已结束=neutral 灰底。 */
@Composable
private fun RoundStatusPill(phase: XkRoundPhase, text: String) {
    val sem = semanticColors()
    val (bg, fg) = when (phase) {
        XkRoundPhase.NOT_STARTED -> sem.infoContainer to sem.onInfoContainer
        XkRoundPhase.ONGOING -> sem.success to sem.onSuccess
        XkRoundPhase.ENDED -> sem.neutralContainer to sem.onNeutralContainer
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(RadiusTokens.pill))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 状态点：颜色 + 文案 + 图标三重编码
        Box(
            Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(fg),
        )
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = TypeTokens.labelLarge, fontWeight = FontWeight.Medium, color = fg)
    }
}

/** 学分 chip：正常 primaryContainer 底 / 超限 danger 淡底 + 深色文字 +「超限」三重编码。 */
@Composable
private fun CreditChip(s: XkCreditSubtotal) {
    val scheme = MaterialTheme.colorScheme
    val sem = semanticColors()
    val over = s.overLimit
    val bg = if (over) sem.dangerContainer else scheme.primaryContainer
    val fg = if (over) sem.onDangerContainer else scheme.onPrimaryContainer
    Row(
        Modifier
            .clip(RoundedCornerShape(RadiusTokens.xs))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (over) {
            Text("超限 ", fontSize = TypeTokens.labelLarge, fontWeight = FontWeight.Medium, color = fg)
        }
        Text(
            "${roundShortName(s.roundName)} ${s.label}",
            fontSize = TypeTokens.labelLarge,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}

/**
 * 已选课程班行：左区（≥48dp）点击进详情，行尾「移除」独立 48dp 热区（两者间隔 8dp，
 * 触摸区不重叠）；撞课用 danger 红字 + ⚠ 三重编码。
 */
@Composable
private fun SelectedClassRow(
    cls: XkCourseClass,
    clashed: Boolean,
    onTap: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sem = semanticColors()
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(RadiusTokens.sm))
                .clickable(role = Role.Button, onClickLabel = "查看课程班详情", onClick = onTap)
                .semantics {
                    contentDescription = buildString {
                        append("《${cls.baseName}》")
                        if (clashed) append("，与已选课程时间冲突")
                        append("，${cls.credit} 学分")
                    }
                }
                .padding(vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (clashed) {
                    Text("⚠", fontSize = TypeTokens.micro, color = sem.danger)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    cls.baseName,
                    fontSize = TypeTokens.bodyLarge, fontWeight = FontWeight.Medium,
                    color = if (clashed) sem.danger else scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${cls.credit} 学分",
                    fontSize = TypeTokens.labelLarge, color = scheme.onSurfaceVariant,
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
                fontSize = TypeTokens.labelLarge, color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        // 移除：48dp 热区（minimumInteractiveComponentSize 撑布局，视觉胶囊仍 34dp 高）
        Box(
            Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(RadiusTokens.pill))
                .background(sem.neutralContainer)
                .clickable(role = Role.Button, onClickLabel = "移除后可撤销", onClick = onRemove)
                .semantics { contentDescription = "移除《${cls.baseName}》" }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "移除",
                fontSize = TypeTokens.labelLarge,
                fontWeight = FontWeight.Medium,
                color = sem.onNeutralContainer,
                maxLines = 1,
            )
        }
    }
}

/** 轮次名缩略：取「学期」后缀前的类型段（"2026—2027学年第二学期通识选修课"→"通识选修课"）。 */
private fun roundShortName(name: String): String =
    Regex("""学年第?.{1,2}学期(.+)$""").find(name)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
        ?: name
