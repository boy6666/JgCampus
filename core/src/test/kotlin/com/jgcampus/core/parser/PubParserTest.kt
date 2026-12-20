package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 全校课表（/pub/ lb=cr）解析（规格 v1.1 Task 4.1，PRD 空教室）：
 * 教室 × 13 列节次矩阵（1,2,3,4,午1,午2,5..11），占用格 colspan 消耗、&nbsp;= 空闲；
 * 同教室可跨两行（主课/伴奏课各一行，占用取并集）；里间/外间是不同教室。
 */
class PubParserTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    private fun rooms() = PubParser.parseRoomMatrix(res("pub_cr_sample.html"))

    @Test
    fun `解析教室数 - 含里外间与实验室共19间`() {
        assertEquals(19, rooms().size)
    }

    @Test
    fun `单行教室 - 类型座位与占用列`() {
        val r = rooms().first { it.name == "主1#106" }
        assertEquals("多媒体教室", r.type)
        assertEquals(120, r.seats)
        assertEquals(setOf(3, 4, 9, 10, 51, 52), r.busy)
    }

    @Test
    fun `跨两行教室 - 主课与伴奏课占用取并集`() {
        val r = rooms().first { it.name == "主1#109" }
        assertEquals(setOf(3, 4, 7, 8, 9, 10), r.busy)
    }

    @Test
    fun `里间外间 - 各自独立解析`() {
        val names = rooms().map { it.name }
        assertTrue("主1#517（里间）" in names && "主1#517（外间）" in names)
        assertEquals(setOf(3, 4, 9, 10, 51, 52), rooms().first { it.name == "主1#517（里间）" }.busy)
        assertEquals(setOf(3, 4), rooms().first { it.name == "主1#517（外间）" }.busy)
    }

    @Test
    fun `机房类型与座位 - 正确提取`() {
        val r = rooms().first { it.name == "主1#402" }
        assertEquals("专业机房", r.type)
        assertEquals(36, r.seats)
    }

    @Test
    fun `空教室推导 - 3-4节与1-2节空闲清单`() {
        val free34 = PubParser.freeRooms(rooms(), setOf(3, 4))
        assertEquals(listOf("主1#103", "主1#107", "主1#509", "主1#601"), free34.map { it.name })
        assertEquals(15, PubParser.freeRooms(rooms(), setOf(1, 2)).size)
    }

    @Test
    fun `损坏输入 - 安全返回空表`() {
        assertTrue(PubParser.parseRoomMatrix("not html").isEmpty())
        assertTrue(PubParser.parseRoomMatrix("").isEmpty())
    }
}
