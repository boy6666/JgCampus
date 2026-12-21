/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.parser

import com.jgcampus.core.model.PubRoom
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * 全校课表（教务 /pub/ 免登录查询）解析器（规格 v0.1 §3，Task 4.1）。
 *
 * 响应结构（2026-12-20 probe 主楼群1# 第16周周一 实测）：
 * - 数据表 = `table.data`（class "data small solid"），表头 14 列：教室 + 13 节次列
 *   （1节/2节/3节/4节/午1/午2/5节..11节），列序即 [COLUMN_SECTIONS]；
 * - 每行首格 = 教室（三行：教室号/类型/座位(N)），占用格带 colspan，空闲格 `&nbsp;`；
 * - 同教室可跨两行（教室格 rowspan=2，主课与伴奏课各一行）：续行并入同教室，占用取并集；
 * - 里间/外间（如 主1#517（里间）/（外间））按不同教室解析。
 * 查询已由服务端按 周(xq/qzz) 过滤，解析只关心格子里有没有课，不重复判周次。
 */
object PubParser {

    /** 列序 → 语义节次（与嘉庚课表一致：午1=51、午2=52）。 */
    val COLUMN_SECTIONS = listOf(1, 2, 3, 4, 51, 52, 5, 6, 7, 8, 9, 10, 11)

    private val SEATS_RE = Regex("座位\\((\\d+)\\)")

    fun parseRoomMatrix(html: String): List<PubRoom> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html)
        // 数据表 = 含「教室」表头的表（查询表单在另一张无 class 表里）
        val table = doc.select("table").firstOrNull { t ->
            t.selectFirst("th:containsOwn(教室)") != null
        } ?: return emptyList()

        val rooms = mutableListOf<PubRoom>()
        var current: RoomBuilder? = null
        for (tr in table.select("tr")) {
            if (tr.selectFirst("th") != null) continue // 表头行
            val tds = tr.select("td")
            if (tds.isEmpty()) continue
            val first = tds.first()!!
            val firstText = first.wholeText()
            if (firstText.contains("座位(")) {
                // 新教室行
                val lines = firstText.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                val name = lines.firstOrNull() ?: continue
                val seats = SEATS_RE.find(firstText)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                current = RoomBuilder(
                    room = PubRoom(
                        name = name,
                        type = lines.getOrNull(1) ?: "",
                        seats = seats,
                        busy = mutableSetOf(),
                    ),
                )
                rooms.add(current.room)
                accumulate(current, tds.drop(1))
            } else if (current != null) {
                // 续行（同教室 rowspan=2）：占用并入
                accumulate(current, tds)
            }
        }
        return rooms
    }

    private class RoomBuilder(val room: PubRoom)

    private fun accumulate(builder: RoomBuilder, cells: List<Element>) {
        val busy = builder.room.busy as MutableSet<Int>
        var col = 0
        for (cell in cells) {
            val span = cell.attr("colspan").toIntOrNull() ?: 1
            val text = cell.wholeText().replace("\u00a0", "").trim()
            if (text.isNotEmpty()) {
                for (k in col until minOf(col + span, COLUMN_SECTIONS.size)) {
                    busy.add(COLUMN_SECTIONS[k])
                }
            }
            col += span
        }
    }

    /** 空教室推导：对 [sections] 整段空闲的教室（保持原顺序）。 */
    fun freeRooms(rooms: List<PubRoom>, sections: Set<Int>): List<PubRoom> =
        rooms.filter { it.isFreeAt(sections) }
}
