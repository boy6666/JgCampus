/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.store

import com.jgcampus.core.parser.KcParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/**
 * 课程库索引加载器（Phase 15A.0 ①③ 接线）：夹具 kc_index.html（2026-12-21 实测），
 * 测试里做分页标记手术合成第 2 页；主干归一/去重/缓存 TTL/分页自校验全覆盖。
 * 注：elvis 里用 throw AssertionError 而非 Assert.fail——JUnit 4.13 的 fail(Object)
 * 重载会让 elvis 分支推断成 Any（461 与 String 版本打平）。
 */
class KcCourseLibLoaderTest {

    private val tmp: File = Files.createTempDirectory("kc-lib-test").toFile()
    private var calls = 0
    private val pages = mutableMapOf<Int, String>()

    private fun pageHtml(pageNo: Int, total: Int = 40): String {
        val raw = javaClass.classLoader.getResourceAsStream("kc_index.html")!!
            .readBytes().toString(Charsets.UTF_8)
        return raw
            .replace("""<a class="p_total">4798</a>""", """<a class="p_total">$total</a>""")
            .replace("""<a class="p_curpage">1</a>""", """<a class="p_curpage">$pageNo</a>""")
    }

    private fun loader(ttlDays: Long = 7): KcCourseLibLoader =
        KcCourseLibLoader(
            cacheFile = File(tmp, "kc_lib_index.json"),
            fetchPage = { page ->
                calls++
                KcParser.parseCourseLib(
                    pages[page] ?: throw AssertionError("测试未准备第 $page 页"),
                )
            },
            ttlDays = ttlDays,
        )

    @Test
    fun `全量抓取 - 主干归一合并去重与标题推导`() = runBlocking {
        pages[1] = pageHtml(1)
        pages[2] = pageHtml(2) // 与第 1 页同内容：验证跨页去重
        val map = loader().load()
        // 课程库名「货币银行学(A)」→ 主干「货币银行学」（剥括号尾巴归一）
        val versions = map["货币银行学"]
            ?: throw AssertionError("主干归一后应能命中：${map.keys.take(5)}")
        // 两页重复行 → 链接去重后仍是单页的量：指导版 2.0+3.0 多版本全关联（2 份）
        // 若跨页去重失败，这里会翻倍成 4
        assertEquals(2, versions.size)
        assertTrue(versions.any { it.url.contains("a=dgv2") && it.url.contains("kc_id=3557") })
        assertTrue(versions.any { it.url.contains("a=dgv3") })
        assertTrue(versions.all { it.title.startsWith("指导版") })
        assertEquals(versions.size, versions.distinctBy { it.url }.size)
        assertEquals(2, calls) // total=40 → 恰好 2 页
    }

    @Test
    fun `分页自校验 - 页号错位即抛错不入库`() = runBlocking {
        pages[1] = pageHtml(1)
        pages[2] = pageHtml(1) // 服务器无视页号原样返回第 1 页（分页结构异常）
        try {
            loader().load()
            throw AssertionError("页号错位必须抛错")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("课程库翻页异常"))
        }
    }

    @Test
    fun `缓存复用 - 命中后零请求`() = runBlocking {
        pages[1] = pageHtml(1)
        pages[2] = pageHtml(2)
        val file = File(tmp, "kc_lib_index.json")
        val l1 = KcCourseLibLoader(file, { page ->
            calls++
            KcParser.parseCourseLib(
                pages[page] ?: throw AssertionError("no page $page"),
            )
        })
        l1.load()
        assertEquals(2, calls)
        val l2 = KcCourseLibLoader(file, { page ->
            calls++
            KcParser.parseCourseLib(
                pages[page] ?: throw AssertionError("no page $page"),
            )
        })
        val map = l2.load()
        assertEquals(2, calls) // 缓存命中，零请求
        assertTrue(map.containsKey("货币银行学"))
    }

    @Test
    fun `force 刷新 - 跳缓存重新抓取`() = runBlocking {
        pages[1] = pageHtml(1)
        pages[2] = pageHtml(2)
        val l = loader()
        l.load()
        assertEquals(2, calls)
        l.load(force = true)
        assertEquals(4, calls)
    }

    @Test
    fun `TTL 过期 - 超期缓存触发重抓`() = runBlocking {
        pages[1] = pageHtml(1)
        pages[2] = pageHtml(2)
        val file = File(tmp, "kc_lib_index.json")
        // 手工写入 8 天前的过期缓存
        file.writeText(
            org.json.JSONObject()
                .put("fetchedAt", LocalDate.now().minusDays(8).toString())
                .put("entries", org.json.JSONObject())
                .toString(),
        )
        loader(ttlDays = 7).load()
        assertTrue("过期缓存应触发重抓", calls >= 2)
    }
}
