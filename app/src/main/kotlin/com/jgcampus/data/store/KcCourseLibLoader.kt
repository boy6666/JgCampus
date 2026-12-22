/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.store

import com.jgcampus.core.model.SyllabusVersion
import com.jgcampus.core.parser.KcParser
import com.jgcampus.core.parser.XkParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * 课程库索引加载器（Phase 15A.0 ①→③ 接线，2026-12-22）：
 * 把「课程库约 4798 门/240 页索引」变成 XkCollector.courseLib 需要的
 * `Map<主干名, 多版本大纲链接>`。
 *
 * 策略（spec「按需搜索/增量抓取待拍板」的落地，2026-12-22 按现状定案）：
 * - 课程库索引页的「过滤」是前端 JS（filter_btn），服务端无按名搜索 →
 *   按需搜索不可行，采用**全量抓索引一次 + 落盘缓存 24h 复用**；
 * - 索引只存大纲链接（轻，无正文），dgv2 正文按需由收集器逐门抓取，
 *   量级 = 选课轮次里出现的课程数（几十～几百），不在本加载器范围。
 *
 * 匹配归一：课程库名与课程班名都过 [XkParser.extractBaseName] 剥括号尾巴
 * （KcCourse.name 注释「匹配层归一」）；同主干 dgv2/dgv3 多版本全关联、链接去重。
 *
 * 分页自校验：p_curpage 与请求页号不一致即抛错——分页参数（`&page=`）沿同源
 * 惯例推测、未实测校准（lessons「别只信探针」），错了宁可报错也不静默错页入库。
 */
class KcCourseLibLoader(
    private val cacheFile: File,
    private val fetchPage: suspend (page: Int) -> KcParser.CourseLibPage,
    private val ttlDays: Long = DEFAULT_TTL_DAYS,
    /** 请求节拍（页间最小间隔）；由调用方注入共享节拍器，测试用空实现。 */
    private val pace: suspend () -> Unit = {},
) {

    /** 索引缓存条目：抓取日 + 主干名 → 多版本大纲。 */
    data class LibIndex(
        val fetchedAt: LocalDate,
        val entries: Map<String, List<SyllabusVersion>>,
    )

    /**
     * 取主干名 → 大纲链接映射（force=true 跳缓存重抓）。
     * 抓取失败抛原异常（选课页据此提示）；缓存命中时零请求。
     */
    suspend fun load(force: Boolean = false): Map<String, List<SyllabusVersion>> =
        withContext(Dispatchers.IO) {
            if (!force) {
                loadCache()?.let { cache ->
                    if (cache.fetchedAt >= LocalDate.now().minusDays(ttlDays)) {
                        return@withContext cache.entries
                    }
                }
            }
            val entries = crawl()
            val fresh = LibIndex(LocalDate.now(), entries)
            saveCache(fresh)
            fresh.entries
        }

    /** 共享节拍器入口：收集器逐门抓 dgv2 正文前调用，与索引抓取统一限速。 */
    suspend fun awaitTurn() = pace()

    /** 逐页抓取课程库索引，归一合并为 Map（LinkedHashMap 保序）。 */
    private suspend fun crawl(): Map<String, List<SyllabusVersion>> {
        val acc = LinkedHashMap<String, MutableSet<SyllabusVersion>>()
        var page = 1
        var totalPages = Int.MAX_VALUE
        var emptyStreak = 0
        while (page <= totalPages && page <= HARD_PAGE_CAP) {
            pace()
            val p = fetchPage(page)
            if (p.total > 0) totalPages = (p.total + PAGE_SIZE - 1) / PAGE_SIZE
            if (p.page != page) {
                throw IllegalStateException(
                    "课程库翻页异常：请求第 $page 页，服务器返回第 ${p.page} 页（分页结构待实测校准）",
                )
            }
            if (p.courses.isEmpty()) {
                // 连续两页空视为到尾（防御 total 异常标大）；单页空继续翻
                if (++emptyStreak >= 2) break
                page++
                continue
            }
            emptyStreak = 0
            for (c in p.courses) {
                val key = XkParser.extractBaseName(c.name)
                if (key.isBlank()) continue
                val set = acc.getOrPut(key) { LinkedHashSet() }
                for (url in c.syllabusUrls) {
                    set += SyllabusVersion(title = versionTitle(url), url = url)
                }
            }
            page++
        }
        return acc.mapValues { (_, v) -> v.toList() }
    }

    /** dgvN 链接 → 展示标题（指导版 N.0）；无版本号兜底原文标题「执行大纲」。 */
    private fun versionTitle(url: String): String {
        val n = Regex("""a=dgv(\d)""").find(url)?.groupValues?.get(1) ?: return "执行大纲"
        return "指导版$n.0"
    }

    // ---------- 缓存（kc_lib_index.json，原子写，损坏按无缓存处理） ----------

    private fun loadCache(): LibIndex? = try {
        if (!cacheFile.exists()) return null
        val json = JSONObject(cacheFile.readText())
        val entries = mutableMapOf<String, List<SyllabusVersion>>()
        val obj = json.getJSONObject("entries")
        for (key in obj.keys()) {
            val arr = obj.getJSONArray(key)
            val versions = (0 until arr.length()).map { i ->
                val v = arr.getJSONObject(i)
                SyllabusVersion(title = v.getString("title"), url = v.getString("url"))
            }
            entries[key] = versions
        }
        LibIndex(LocalDate.parse(json.getString("fetchedAt")), entries)
    } catch (_: Exception) {
        null
    }

    private fun saveCache(index: LibIndex) {
        try {
            val json = JSONObject().apply {
                put("fetchedAt", index.fetchedAt.toString())
                put("entries", JSONObject().apply {
                    for ((key, versions) in index.entries) {
                        put(key, JSONArray().apply {
                            for (v in versions) put(JSONObject().put("title", v.title).put("url", v.url))
                        })
                    }
                })
            }
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(cacheFile)) {
                tmp.delete()
                throw java.io.IOException("rename failed: ${cacheFile.name}")
            }
        } catch (_: Exception) {
            // 缓存写失败不影响本次返回（内存里已有结果），下次重抓
        }
    }

    companion object {
        /** 课程库 20 条/页（KcParserTest 实测，≠选课课程班的 30）。 */
        const val PAGE_SIZE = 20

        /** 索引缓存有效期（天）：课程库指导版变更低频，7 天重抓一次足够。 */
        const val DEFAULT_TTL_DAYS = 7L

        /** 硬上限（页）：防御 total 异常标大导致死循环；实际约 240 页。 */
        const val HARD_PAGE_CAP = 300
    }
}
