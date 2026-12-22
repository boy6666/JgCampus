package com.jgcampus.data.store

import com.jgcampus.core.model.AssessmentComponent
import com.jgcampus.core.model.SyllabusVersion
import com.jgcampus.core.model.KcCourse
import com.jgcampus.core.model.XkClassPage
import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.core.model.XkRound
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/**
 * 选课本地全量库（Task 15A.3）：
 * - XkCodec 往返/损坏容错；XkKeys 轮次名→学年学期键；
 * - XkLocalStore 按 tmId 键存储，跨轮次合并（同 roundId 重拉覆盖，他轮次保留）；
 * - XkCollector 全量编排：分页循环→进度回调→baseName 匹配课程库→逐门大纲（多版本全关联）→落库。
 */
class XkLocalStoreTest {

    private fun tmpDir(): File = Files.createTempDirectory("xk-store-test").toFile()

    private fun round(id: Int, name: String = "2026—2027学年第二学期通识选修课") = XkRound(
        id = id, name = name, major = "软件工程", grade = "2024", direction = "不限",
        creditMax = 6, result = "未发布", roundRule = "1 (随机筛选)",
        start = "2026-12-21 12:00", end = "2026-12-23 12:00", entryState = "未开始",
        entryUrl = "/student/index.php?c=Xk&a=Random&id=$id",
    )

    private fun klass(id: Int, roundId: Int = 461, baseName: String = "《道德经》导读") = XkCourseClass(
        id = id, roundId = roundId,
        name = "$baseName (人文艺术类-人文类) / (人类文明与人文关怀)",
        baseName = baseName, credit = 2.0, hours = 32, weeksText = "1-15",
        teacher = "何定攀", timeText = "周四7-8节(每周)(待定)(1-15周)",
        day = 4, startSection = 7, endSection = 8, room = "待定",
        weeks = (1..15).toList(), limit = 80, note = "", preKnowledge = "", limitDesc = "",
    )

    private val closedA = listOf(
        AssessmentComponent("出勤", "", 10, "", ""),
        AssessmentComponent("平时", "考查", 20, "", "作业与课堂表现"),
        AssessmentComponent("期中", "闭卷", 20, "90分钟", ""),
        AssessmentComponent("期末", "闭卷", 50, "90分钟", ""),
    )

    // ---- XkKeys ----

    @Test
    fun `termKey - 真实轮次名推学年学期`() {
        assertEquals("20262", XkKeys.termKeyFromRoundName("2026—2027学年第二学期通识选修课"))
        assertEquals("20261", XkKeys.termKeyFromRoundName("2026—2027学年第一学期专业选修课"))
    }

    @Test
    fun `termKey - 无学年模式返回 null`() {
        assertNull(XkKeys.termKeyFromRoundName("软件工程专业选修课"))
    }

    // ---- XkCodec ----

    @Test
    fun `codec 往返 - 轮次课程班大纲全字段`() {
        val data = XkTermData(
            termKey = "20262",
            fetchedAt = LocalDate.of(2026, 12, 21),
            rounds = listOf(round(461), round(460, "2026—2027学年第二学期技能选修课")),
            classes = listOf(klass(1), klass(2, baseName = "《周易》入门")),
            syllabi = mapOf(
                "Java企业级Web应用技术" to listOf(
                    SyllabusEntry("2024级执行大纲", "http://jw.xujc.com/ds?id=101", closedA),
                    SyllabusEntry("2025级执行大纲", "http://jw.xujc.com/ds?id=102", listOf(AssessmentComponent("期末", "开卷", 40, "", ""))),
                ),
            ),
        )
        val back = XkCodec.fromJson(XkCodec.toJson(data))!!
        assertEquals(data.termKey, back.termKey)
        assertEquals(data.fetchedAt, back.fetchedAt)
        assertEquals(data.rounds, back.rounds)
        assertEquals(data.classes, back.classes)
        assertEquals(data.syllabi, back.syllabi)
    }

    @Test
    fun `codec 容错 - 损坏输入还原 null 与空结构`() {
        assertNull(XkCodec.fromJson("not json"))
        assertNull(XkCodec.fromJson("{}"))
    }

    // ---- XkLocalStore 合并语义 ----

    @Test
    fun `store 跨轮次合并 - 同 key 两轮次类共存`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        store.save("20262", listOf(round(461)), 461, listOf(klass(1), klass(2)), emptyMap())
        store.save(
            "20262", listOf(round(460, "2026—2027学年第二学期技能选修课")), 460,
            listOf(klass(1, roundId = 460, baseName = "嵌入式系统"), klass(2, roundId = 460, baseName = "安卓开发")),
            emptyMap(),
        )
        val data = store.load("20262")!!
        assertEquals(setOf(461, 460), data.rounds.map { it.id }.toSet())
        assertEquals(4, data.classes.size)
        assertTrue(data.classes.any { it.roundId == 461 } && data.classes.any { it.roundId == 460 })
    }

    @Test
    fun `store 重拉覆盖 - 同 roundId 替换他轮次保留`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        store.save("20262", listOf(round(461)), 461, listOf(klass(1), klass(2)), emptyMap())
        store.save(
            "20262", listOf(round(460, "x")), 460,
            listOf(klass(1, roundId = 460, baseName = "嵌入式系统")), emptyMap(),
        )
        // 461 重拉：只留 1 条新数据
        store.save("20262", listOf(round(461)), 461, listOf(klass(9, baseName = "新课程")), mapOf("新课程" to listOf(SyllabusEntry("2025级执行大纲", "u", closedA))))
        val data = store.load("20262")!!
        assertEquals(2, data.classes.size)
        assertEquals(listOf(9), data.classes.filter { it.roundId == 461 }.map { it.id })
        assertEquals(listOf(1), data.classes.filter { it.roundId == 460 }.map { it.id })
        // 大纲：新键写入，旧键保留（本次没拉 460 的大纲）
        assertTrue(data.syllabi.containsKey("新课程"))
        assertEquals(closedA, data.syllabi["新课程"]!!.first().assessments)
    }

    @Test
    fun `store 容错 - 空目录 load null`() = runBlocking {
        assertNull(XkLocalStore(tmpDir()).load("20262"))
    }

    // ---- XkCollector 编排 ----

    private val url461 = "/student/index.php?c=Xk&a=Random&id=461"

    private class FakeCollector(
        store: XkLocalStore,
        /** key = "entryUrl#page"。 */
        private val pages: Map<String, XkClassPage>,
        rounds: List<XkRound>,
        /** key = 检索词 → 课程库命中。 */
        private val searchResults: Map<String, List<KcCourse>> = emptyMap(),
        /** key = 大纲 url → 正文 HTML。 */
        private val syllabusByTitle: Map<String, String> = emptyMap(),
    ) {
        val progress = mutableListOf<XkProgress>()
        val searchCalls = mutableListOf<String>()
        val collector = XkCollector(
            store = store,
            fetchRounds = { rounds },
            fetchClassPage = { entryUrl, page, _ ->
                XkPageWithState(pages.getValue("$entryUrl#$page"), viewState = null)
            },
            searchCourseLib = { kw ->
                searchCalls.add(kw)
                searchResults[kw] ?: emptyList()
            },
            fetchSyllabusHtml = { url -> syllabusByTitle[url] ?: "" },
            onProgress = { progress.add(it) },
            syllabusPacerMs = 0L,
        )
    }

    @Test
    fun `collector 分页循环与进度 - 45 班两页`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        val page1 = XkClassPage(461, 1, 45, (1..30).map { klass(it) })
        val page2 = XkClassPage(461, 2, 45, (31..45).map { klass(it) })
        val fake = FakeCollector(store, mapOf("$url461#1" to page1, "$url461#2" to page2), listOf(round(461)))
        val data = fake.collector.collectAll(461)
        assertEquals(45, data.classes.size)
        assertEquals(
            listOf(
                XkProgress(XkPhase.CLASSES, 30, 45),
                XkProgress(XkPhase.CLASSES, 45, 45),
            ),
            fake.progress.filter { it.phase == XkPhase.CLASSES },
        )
    }

    private fun kc(id: Int, name: String, vararg urls: String) = KcCourse(
        code = "C$id", name = name, credit = 2.0, unit = "", syllabusUrls = urls.toList(),
    )

    private fun closedHtml(): String =
        javaClass.classLoader.getResourceAsStream("syllabus_closed_sample.html")!!
            .readBytes().toString(Charsets.UTF_8)

    @Test
    fun `collector 大纲关联 - 检索命中多版本全关联`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        val classes = listOf(
            klass(1, baseName = "《道德经》导读"),
            klass(2, baseName = "Java企业级Web应用技术"),
            klass(3, baseName = "无可匹配大纲课"),
        )
        val page1 = XkClassPage(461, 1, 3, classes)
        val fake = FakeCollector(
            store, mapOf("$url461#1" to page1), listOf(round(461)),
            searchResults = mapOf(
                "《道德经》导读" to listOf(kc(11, "《道德经》导读", "/student/index.php?c=Kc&a=dgv2&kc_id=11")),
                "Java企业级Web应用技术" to listOf(
                    kc(12, "Java企业级Web应用技术", "/student/index.php?c=Kc&a=dgv2&kc_id=12", "/student/index.php?c=Kc&a=dgv3&kc_id=12"),
                ),
            ),
            syllabusByTitle = mapOf(
                "/student/index.php?c=Kc&a=dgv2&kc_id=11" to closedHtml(),
                "/student/index.php?c=Kc&a=dgv2&kc_id=12" to closedHtml(),
                "/student/index.php?c=Kc&a=dgv3&kc_id=12" to closedHtml(),
            ),
        )
        val data = fake.collector.collectAll(461)
        // 单版本：4 行考核要求
        assertEquals(4, data.syllabi["《道德经》导读"]!!.first().assessments.size)
        // dgv2+dgv3 多版本全关联：2 个版本条目
        assertEquals(2, data.syllabi["Java企业级Web应用技术"]!!.size)
        // 未命中的课进 unmatched（无数据标签）
        assertTrue(data.unmatchedBaseNames.contains("无可匹配大纲课"))
        assertTrue(!data.syllabi.containsKey("无可匹配大纲课"))
        // SYLLABUS 进度逐门回调（n/唯一主干数）
        assertEquals(
            (1..3).map { XkProgress(XkPhase.SYLLABUS, it, 3) },
            fake.progress.filter { it.phase == XkPhase.SYLLABUS },
        )
    }

    @Test
    fun `断点续拉 - 已有大纲跳过检索`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        val page1 = XkClassPage(461, 1, 1, listOf(klass(1, baseName = "《道德经》导读")))
        store.save("20262", listOf(round(461)), 461, listOf(klass(1, baseName = "《道德经》导读")), emptyMap())
        store.saveSyllabi("20262", mapOf("《道德经》导读" to listOf(SyllabusEntry("2.0版大纲", "u1", closedA))))
        val fake = FakeCollector(
            store, mapOf("$url461#1" to page1), listOf(round(461)),
            searchResults = mapOf("《道德经》导读" to listOf(kc(11, "《道德经》导读", "u1"))),
        )
        val data = fake.collector.collectAllRounds(resume = true)!!
        assertTrue(!fake.searchCalls.contains("《道德经》导读")) // 跳过检索
        assertTrue(data.syllabi.containsKey("《道德经》导读"))   // 缓存保留
    }

    @Test
    fun `全部刷新 - resume=false 不跳过全量重拉`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        val page1 = XkClassPage(461, 1, 1, listOf(klass(1, baseName = "《道德经》导读")))
        store.save("20262", listOf(round(461)), 461, listOf(klass(1, baseName = "《道德经》导读")), emptyMap())
        store.saveSyllabi("20262", mapOf("《道德经》导读" to listOf(SyllabusEntry("旧版", "old", emptyList()))))
        val fake = FakeCollector(
            store, mapOf("$url461#1" to page1), listOf(round(461)),
            searchResults = mapOf("《道德经》导读" to listOf(kc(11, "《道德经》导读", "u1"))),
            syllabusByTitle = mapOf("u1" to closedHtml()),
        )
        val data = fake.collector.collectAllRounds(resume = false)!!
        assertTrue(fake.searchCalls.contains("《道德经》导读")) // 重拉
        assertEquals(closedA, data.syllabi["《道德经》导读"]!!.first().assessments) // 覆盖
    }

    @Test
    fun `三层兜底 - 全名失败前缀命中`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        val page1 = XkClassPage(461, 1, 1, listOf(klass(1, baseName = "Web前端框架技术")))
        val fake = FakeCollector(
            store, mapOf("$url461#1" to page1), listOf(round(461)),
            // 全名检索失败，前 6 字命中
            searchResults = mapOf("Web前端框" to listOf(kc(21, "Web前端框架技术", "u2"))),
            syllabusByTitle = mapOf("u2" to closedHtml()),
        )
        val data = fake.collector.collectAll(461)
        assertEquals(2, fake.searchCalls.size) // 全名 + 前缀 两次
        assertTrue(fake.searchCalls.contains("Web前端框架技术"))
        assertTrue(fake.searchCalls.contains("Web前端框"))
        assertEquals(1, data.syllabi["Web前端框架技术"]!!.size)
        assertTrue(data.unmatchedBaseNames.isEmpty())
    }

    @Test
    fun `未匹配兜底 - 变体全失败记无数据`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        val page1 = XkClassPage(461, 1, 1, listOf(klass(1, baseName = "创客实验课Ⅰ")))
        val fake = FakeCollector(store, mapOf("$url461#1" to page1), listOf(round(461)))
        val data = fake.collector.collectAll(461)
        assertTrue(data.unmatchedBaseNames.contains("创客实验课Ⅰ"))
        assertTrue(data.syllabi.isEmpty())
    }

    @Test
    fun `collector 落库 - termKey 取轮次名推算`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        val page1 = XkClassPage(461, 1, 1, listOf(klass(1)))
        val fake = FakeCollector(store, mapOf("$url461#1" to page1), listOf(round(461)))
        val data = fake.collector.collectAll(461)
        assertEquals("20262", data.termKey)
        assertEquals("20262", store.load("20262")!!.termKey)
    }

    @Test
    fun `collector 刷新 - 全量重拉替换同轮次`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        val page1 = XkClassPage(461, 1, 2, listOf(klass(1), klass(2)))
        FakeCollector(store, mapOf("$url461#1" to page1), listOf(round(461))).collector.collectAll(461)
        val page1New = XkClassPage(461, 1, 1, listOf(klass(5, baseName = "重拉后唯一课")))
        FakeCollector(store, mapOf("$url461#1" to page1New), listOf(round(461))).collector.collectAll(461)
        val data = store.load("20262")!!
        assertEquals(1, data.classes.size)
        assertEquals("重拉后唯一课", data.classes.first().baseName)
    }

    @Test
    fun `loadLatest - 取最近拉取的学期`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        assertNull(store.loadLatest())
        store.save("20261", listOf(round(458, "2026—2027学年第一学期专业选修课")), 458, listOf(klass(1)), emptyMap())
        store.save("20262", listOf(round(461)), 461, listOf(klass(1, baseName = "下学期课")), emptyMap())
        assertEquals("20262", store.loadLatest()?.termKey)
    }

    @Test
    fun `collectAllRounds - 全轮次拉取合并入库`() = runBlocking {
        val store = XkLocalStore(tmpDir())
        val url1422 = "/student/index.php?c=Xk&a=Random&id=1422"
        val url1423 = "/student/index.php?c=Xk&a=Random&id=1423"
        val rounds = listOf(
            round(1423, "2026—2027学年第二学期创新创业全校平台选修课"),
            round(1422),
        )
        val fake = FakeCollector(
            store,
            mapOf(
                "$url1423#1" to XkClassPage(1423, 1, 2, listOf(
                    klass(1, roundId = 1423, baseName = "创新创业课A"),
                    klass(2, roundId = 1423, baseName = "创新创业课B"),
                )),
                "$url1422#1" to XkClassPage(1422, 1, 1, listOf(
                    klass(3, roundId = 1422, baseName = "《道德经》导读"),
                )),
            ),
            rounds,
        )
        val data = fake.collector.collectAllRounds()!!
        // 两轮次类都入库（同 tmId 键合并）
        assertEquals(3, data.classes.size)
        assertEquals(setOf(1423, 1422), data.classes.map { it.roundId }.toSet())
        assertEquals(setOf(1423, 1422), data.rounds.map { it.id }.toSet())
        // CLASSES 进度覆盖两轮次（total 逐轮次发现：拉完 1423 才知道 1422 的 total）
        val classProgress = fake.progress.filter { it.phase == XkPhase.CLASSES }
        assertEquals(XkProgress(XkPhase.CLASSES, 2, 2), classProgress.first())
        assertEquals(XkProgress(XkPhase.CLASSES, 3, 3), classProgress.last())
        // 单轮次拉取仍可用（只更新该轮次，另一轮次保留）
        val fake2 = FakeCollector(
            store,
            mapOf("$url1423#1" to XkClassPage(1423, 1, 1, listOf(
                klass(9, roundId = 1423, baseName = "创新创业课新"),
            ))),
            rounds,
        )
        val after = fake2.collector.collectAll(1423)
        assertEquals(2, after.classes.size) // 新创新创业1条 + 通识1条
        assertTrue(after.classes.none { it.id == 2 }) // 旧创新创业 B 被替换
        assertTrue(after.classes.any { it.baseName == "《道德经》导读" })
    }
}
