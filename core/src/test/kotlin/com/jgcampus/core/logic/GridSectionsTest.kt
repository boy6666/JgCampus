package com.jgcampus.core.logic

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** 语义节次号 → 网格行号（行序：1-4、午1→5、午2→6、5-8→7-10、9-11→11-13）+ 文本入口。 */
class GridSectionsTest {

    @Test
    fun `上午四节不变`() {
        assertEquals(1, sectionToGridRow(1))
        assertEquals(4, sectionToGridRow(4))
    }

    @Test
    fun `午1午2占第5第6行`() {
        assertEquals(5, sectionToGridRow(51))
        assertEquals(6, sectionToGridRow(52))
    }

    @Test
    fun `下午晚间节次整体后移两行`() {
        assertEquals(7, sectionToGridRow(5))
        assertEquals(10, sectionToGridRow(8))
        assertEquals(11, sectionToGridRow(9))
        assertEquals(13, sectionToGridRow(11))
    }

    @Test
    fun `映射保持连续区间连续（9-10节 → 11-12行）`() {
        val s = sectionToGridRow(9)
        val e = sectionToGridRow(10)
        assertEquals(11, s)
        assertEquals(12, e)
        assertEquals(e - s, 10 - 9, "映射必须单调，区间跨度不变")
    }

    @Test
    fun `语义节次文本转行号 - 下午带节字`() {
        assertEquals(listOf(7, 8), semanticTextToRows("5-6节"))
    }

    @Test
    fun `语义节次文本转行号 - 午间文字码`() {
        assertEquals(listOf(5, 6), semanticTextToRows("午1-午2节"))
    }

    @Test
    fun `语义节次文本转行号 - 内部数字码与晚间`() {
        assertEquals(listOf(5, 6), semanticTextToRows("51-52节"))
        assertEquals(listOf(11, 12), semanticTextToRows("9-10节"))
        assertEquals(listOf(1, 2), semanticTextToRows("1-2节"))
    }
}
