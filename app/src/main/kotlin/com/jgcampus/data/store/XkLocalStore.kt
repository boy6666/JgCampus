/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.store

import com.jgcampus.core.model.AssessmentComponent
import com.jgcampus.core.model.SyllabusVersion
import com.jgcampus.core.model.XkClassPage
import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.core.model.XkRound
import com.jgcampus.core.parser.SyllabusParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * 选课本地全量库（PRD §2.20，Task 15A.3）：
 * 课程班 + 大纲（按 baseName 关联课程库）按**学年学期键**（tmId，如 "20262"）落本地，
 * 首次全量拉取后离线可用；手动刷新走 [XkCollector.collectAll] 全量重拉。
 */
data class SyllabusEntry(
    val title: String,
    val url: String,
    val assessments: List<AssessmentComponent>,
)

/** 一个学年学期的选课全量数据（存储与 UI 消费单元）。 */
data class XkTermData(
    val termKey: String,
    val fetchedAt: LocalDate,
    val rounds: List<XkRound>,
    val classes: List<XkCourseClass>,
    /** key = baseName（课程班剥括号主干）；同课多版本大纲全关联。 */
    val syllabi: Map<String, List<SyllabusEntry>>,
)

/** 拉取进度（首拉引导卡渲染，Task 15A.7）。 */
enum class XkPhase { CLASSES, SYLLABUS }

data class XkProgress(val phase: XkPhase, val current: Int, val total: Int)

/** 一页课程班 + 该页 __VIEWSTATE（Random 进行中 POST 翻页链式传递）。 */
data class XkPageWithState(
    val page: XkClassPage,
    val viewState: String?,
)

/** 轮次名 → 学年学期键（"2026—2027学年第二学期通识选修课" → "20262"）。 */
object XkKeys {
    private val RE = Regex("""(\d{4})[—–-]\d{4}学年\s*第([一二三四五])学期""")
    private val CN_NUM = mapOf("一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5)

    /** 无学年模式（非学期轮次等）返回 null，调用方回退 "xk_<roundId>"。 */
    fun termKeyFromRoundName(name: String): String? {
        val m = RE.find(name) ?: return null
        val n = CN_NUM[m.groupValues[2]] ?: return null
        return "${m.groupValues[1]}$n"
    }
}

/** XkTermData JSON 编解码（损坏输入一律还原 null，对齐 CountdownCodec 约定）。 */
object XkCodec {

    fun toJson(data: XkTermData): String = JSONObject()
        .put("termKey", data.termKey)
        .put("fetchedAt", data.fetchedAt.toString())
        .put("rounds", JSONArray().apply { for (r in data.rounds) put(roundJson(r)) })
        .put("classes", JSONArray().apply { for (c in data.classes) put(classJson(c)) })
        .put("syllabi", JSONObject().apply {
            for ((k, entries) in data.syllabi) put(k, JSONArray().apply {
                for (e in entries) put(
                    JSONObject()
                        .put("title", e.title)
                        .put("url", e.url)
                        .put("assessments", JSONArray().apply {
                            for (a in e.assessments) put(
                                JSONObject()
                                    .put("component", a.component)
                                    .put("mode", a.mode)
                                    .put("percent", a.percent)
                                    .put("duration", a.duration)
                                    .put("standard", a.standard),
                            )
                        }),
                )
            })
        })
        .toString()

    fun fromJson(raw: String): XkTermData? = runCatching {
        val o = JSONObject(raw)
        val termKey = o.optString("termKey", "")
        val fetchedAt = LocalDate.parse(o.optString("fetchedAt"))
        if (termKey.isEmpty()) return null
        XkTermData(
            termKey = termKey,
            fetchedAt = fetchedAt,
            rounds = (0 until (o.optJSONArray("rounds")?.length() ?: 0)).mapNotNull { i ->
                val r = o.optJSONArray("rounds")!!.optJSONObject(i) ?: return@mapNotNull null
                XkRound(
                    id = r.optInt("id", 0),
                    name = r.optString("name", ""),
                    major = r.optString("major", ""),
                    grade = r.optString("grade", ""),
                    direction = r.optString("direction", ""),
                    creditMax = r.optInt("creditMax", 0),
                    result = r.optString("result", ""),
                    roundRule = r.optString("roundRule", ""),
                    start = r.optString("start", ""),
                    end = r.optString("end", ""),
                    entryState = r.optString("entryState", ""),
                    entryUrl = r.optString("entryUrl", ""),
                )
            },
            classes = (0 until (o.optJSONArray("classes")?.length() ?: 0)).mapNotNull { i ->
                val c = o.optJSONArray("classes")!!.optJSONObject(i) ?: return@mapNotNull null
                XkCourseClass(
                    id = c.optInt("id", 0),
                    roundId = c.optInt("roundId", 0),
                    name = c.optString("name", ""),
                    baseName = c.optString("baseName", ""),
                    credit = c.optDouble("credit", 0.0),
                    hours = c.optInt("hours", 0),
                    weeksText = c.optString("weeksText", ""),
                    teacher = c.optString("teacher", ""),
                    timeText = c.optString("timeText", ""),
                    day = c.optInt("day", 0),
                    startSection = c.optInt("startSection", 0),
                    endSection = c.optInt("endSection", 0),
                    room = c.optString("room", ""),
                    weeks = (0 until (c.optJSONArray("weeks")?.length() ?: 0))
                        .map { c.optJSONArray("weeks")!!.optInt(it) },
                    limit = c.optInt("limit", 0),
                    note = c.optString("note", ""),
                    preKnowledge = c.optString("preKnowledge", ""),
                    limitDesc = c.optString("limitDesc", ""),
                )
            },
            syllabi = buildMap {
                val s = o.optJSONObject("syllabi") ?: return@buildMap
                for (key in s.keys()) {
                    val arr = s.optJSONArray(key) ?: continue
                    put(key, (0 until arr.length()).mapNotNull { i ->
                        val e = arr.optJSONObject(i) ?: return@mapNotNull null
                        val aArr = e.optJSONArray("assessments")
                        SyllabusEntry(
                            title = e.optString("title", ""),
                            url = e.optString("url", ""),
                            assessments = (0 until (aArr?.length() ?: 0)).mapNotNull { k ->
                                val a = aArr!!.optJSONObject(k) ?: return@mapNotNull null
                                AssessmentComponent(
                                    component = a.optString("component", ""),
                                    mode = a.optString("mode", ""),
                                    percent = a.optInt("percent", 0),
                                    duration = a.optString("duration", ""),
                                    standard = a.optString("standard", ""),
                                )
                            },
                        )
                    })
                }
            },
        )
    }.getOrNull()

    private fun roundJson(r: XkRound) = JSONObject()
        .put("id", r.id)
        .put("name", r.name)
        .put("major", r.major)
        .put("grade", r.grade)
        .put("direction", r.direction)
        .put("creditMax", r.creditMax)
        .put("result", r.result)
        .put("roundRule", r.roundRule)
        .put("start", r.start)
        .put("end", r.end)
        .put("entryState", r.entryState)
        .put("entryUrl", r.entryUrl)

    private fun classJson(c: XkCourseClass) = JSONObject()
        .put("id", c.id)
        .put("roundId", c.roundId)
        .put("name", c.name)
        .put("baseName", c.baseName)
        .put("credit", c.credit)
        .put("hours", c.hours)
        .put("weeksText", c.weeksText)
        .put("teacher", c.teacher)
        .put("timeText", c.timeText)
        .put("day", c.day)
        .put("startSection", c.startSection)
        .put("endSection", c.endSection)
        .put("room", c.room)
        .put("weeks", JSONArray().apply { for (w in c.weeks) put(w) })
        .put("limit", c.limit)
        .put("note", c.note)
        .put("preKnowledge", c.preKnowledge)
        .put("limitDesc", c.limitDesc)
}

/**
 * 选课全量库存储：`filesDir/xk_store_v1/<termKey>.json`，原子写（.tmp + rename）。
 * 跨轮次合并：rounds 按 id 新值覆盖；classes 仅替换本次 roundId 的记录、他轮次保留；
 * syllabi 按 baseName 新值覆盖。
 */
class XkLocalStore(private val dir: File) {

    suspend fun save(
        termKey: String,
        rounds: List<XkRound>,
        roundId: Int,
        classes: List<XkCourseClass>,
        syllabi: Map<String, List<SyllabusEntry>>,
    ): Unit = withContext(Dispatchers.IO) {
        mergeWrite(termKey) { existing ->
            Triple(
                // rounds 按 id 新值覆盖
                (existing?.rounds.orEmpty().associateBy { it.id } +
                    rounds.associateBy { it.id }).values.toList(),
                // classes 仅替换本次 roundId 的记录、他轮次保留
                existing?.classes.orEmpty().filter { it.roundId != roundId } + classes,
                existing?.syllabi.orEmpty().toMutableMap().apply { putAll(syllabi) },
            )
        }
    }

    /** 仅合并大纲（不动类班数据；全轮次拉取后统一写大纲用）。 */
    suspend fun saveSyllabi(
        termKey: String,
        syllabi: Map<String, List<SyllabusEntry>>,
    ): Unit = withContext(Dispatchers.IO) {
        if (syllabi.isEmpty()) return@withContext
        mergeWrite(termKey) { existing ->
            Triple(
                existing?.rounds.orEmpty(),
                existing?.classes.orEmpty(),
                existing?.syllabi.orEmpty().toMutableMap().apply { putAll(syllabi) },
            )
        }
    }

    /** 读取-合并-原子写共用骨架。 */
    private suspend fun mergeWrite(
        termKey: String,
        merge: (XkTermData?) -> Triple<List<XkRound>, List<XkCourseClass>, Map<String, List<SyllabusEntry>>>,
    ) {
        dir.mkdirs()
        val existing = load(termKey)
        val (rounds, classes, syllabi) = merge(existing)
        val data = XkTermData(termKey, LocalDate.now(), rounds, classes, syllabi)
        writeAtomically(file(termKey), XkCodec.toJson(data))
    }

    /** 读取；无缓存或损坏返回 null。 */
    suspend fun load(termKey: String): XkTermData? = withContext(Dispatchers.IO) {
        val file = file(termKey)
        if (!file.exists()) return@withContext null
        runCatching { XkCodec.fromJson(file.readText()) }.getOrNull()
    }

    /** 最近拉取的学期数据（文件修改时间最新者）；目录为空/全损坏返回 null。 */
    suspend fun loadLatest(): XkTermData? = withContext(Dispatchers.IO) {
        val latest = dir.listFiles { f -> f.name.endsWith(".json") }
            ?.maxByOrNull { it.lastModified() } ?: return@withContext null
        runCatching { XkCodec.fromJson(latest.readText()) }.getOrNull()
    }

    private fun file(termKey: String) = File(dir, "$termKey.json")

    /**
     * 原子落盘（.tmp + move REPLACE_EXISTING，失败保留旧文件）。
     * 注意用 java.nio 的 Files.move：Windows JVM 下 File.renameTo 不能覆盖已存在文件
     * （Android/Linux 可），否则二次落库必炸（JVM 单测实证）。
     */
    private fun writeAtomically(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        try {
            java.nio.file.Files.move(
                tmp.toPath(), file.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (e: Exception) {
            tmp.delete()
            throw java.io.IOException("rename failed: ${file.name}", e)
        }
    }
}

/**
 * 全量拉取编排（Task 15A.3）：轮次课程班逐页拉全 → baseName 匹配课程库 →
 * 逐门大纲拉取（多版本全关联）→ 落库。抓取函数以 lambda 注入（app 层接 JgClient，
 * 测试用假实现）；进度回调按阶段触发（类班分页 CLASSES / 大纲逐门 SYLLABUS）。
 * ⚠️ 课程库页结构 15A.0 ① 待探——生产侧 courseLib 暂传空映射，探针到位后接线。
 */
class XkCollector(
    private val store: XkLocalStore,
    private val fetchRounds: suspend () -> List<XkRound>,
    private val fetchClassPage: suspend (entryUrl: String, page: Int, viewState: String?) -> XkPageWithState,
    private val courseLib: suspend () -> Map<String, List<SyllabusVersion>> = { emptyMap() },
    private val fetchSyllabusHtml: suspend (url: String) -> String = { "" },
    private val onProgress: (XkProgress) -> Unit = {},
) {

    companion object {
        /** 教务分页固定 30 条/页（实测）；MAX_PAGES 防御 total 异常时的死循环。 */
        const val MAX_PAGES = 30
    }

    /** 全量拉取并落库（单轮次刷新）。返回落库后的学期数据。 */
    suspend fun collectAll(roundId: Int): XkTermData {
        val rounds = fetchRounds()
        return collectRounds(rounds, listOf(roundId))
    }

    /**
     * 全轮次拉取并落库（2026-12-21 用户拍板：一次拉全部轮次——创新创业/通识/技能/专业
     * 一次入库，同 tmId 键合并；进度按累计类班数/累计 total 回调）。无轮次返回 null。
     */
    suspend fun collectAllRounds(): XkTermData? {
        val rounds = fetchRounds()
        if (rounds.isEmpty()) return null
        return collectRounds(rounds, rounds.map { it.id })
    }

    /** 多轮次拉取共用骨架：逐轮次分页 → 累计进度 → 每轮次落库 → 大纲统一关联。 */
    private suspend fun collectRounds(
        rounds: List<XkRound>,
        roundIds: List<Int>,
    ): XkTermData {
        val termKey = rounds.firstOrNull { it.id == roundIds.first() }
            ?.let { XkKeys.termKeyFromRoundName(it.name) }
            ?: ("xk_" + roundIds.joinToString("_"))

        // 1. 逐轮次课程班拉全（入口 URL 双态：未开始=view；进行中=Random，
        //    Random 翻页把上一页 __VIEWSTATE 链式传入）
        val classes = mutableListOf<XkCourseClass>()
        var fetchedTotal = 0
        for (roundId in roundIds) {
            val round = rounds.firstOrNull { it.id == roundId }
            val entryUrl = round?.entryUrl?.takeIf { it.isNotEmpty() }
                ?: "/student/index.php?c=Xk&a=view&id=$roundId"
            val first = fetchClassPage(entryUrl, 1, null)
            val roundClasses = mutableListOf<XkCourseClass>().apply { addAll(first.page.classes) }
            val roundTotal = first.page.total
            fetchedTotal += roundTotal
            classes.addAll(roundClasses)
            var viewState = first.viewState
            onProgress(XkProgress(XkPhase.CLASSES, classes.size, fetchedTotal))
            var page = 1
            while (roundClasses.size < roundTotal && page < MAX_PAGES) {
                page += 1
                val next = fetchClassPage(entryUrl, page, viewState)
                if (next.page.classes.isEmpty()) break
                roundClasses.addAll(next.page.classes)
                classes.addAll(next.page.classes)
                viewState = next.viewState
                onProgress(XkProgress(XkPhase.CLASSES, classes.size, fetchedTotal))
            }
            store.save(termKey, rounds, roundId, roundClasses, emptyMap())
        }

        // 2. baseName → 课程库 → 逐门大纲（多版本全关联；跨轮次按主干去重）
        val lib = courseLib()
        val syllabi = mutableMapOf<String, List<SyllabusEntry>>()
        val seenBaseNames = mutableSetOf<String>()
        for ((index, c) in classes.withIndex()) {
            if (seenBaseNames.add(c.baseName)) {
                val versions = lib[c.baseName].orEmpty()
                if (versions.isNotEmpty()) {
                    syllabi[c.baseName] = versions.map { v ->
                        SyllabusEntry(
                            title = v.title,
                            url = v.url,
                            assessments = SyllabusParser.parseAssessments(fetchSyllabusHtml(v.url)),
                        )
                    }
                }
            }
            onProgress(XkProgress(XkPhase.SYLLABUS, index + 1, classes.size))
        }
        store.saveSyllabi(termKey, syllabi)
        return store.load(termKey) ?: XkTermData(termKey, LocalDate.now(), rounds, classes, syllabi)
    }
}
