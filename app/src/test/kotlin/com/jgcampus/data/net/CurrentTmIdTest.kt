package com.jgcampus.data.net

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 当前学期日期推算（Phase 3.6B）：
 * 9-12 月 → 今年+「1」；1 月 → 去年+「1」（跨公历年学年未跨）；2-8 月 → 去年+「2」（含暑假）。
 * 仅作敲门砖/兜底/开学日查表 key；同步目标仍以教务下拉最大学期为准。
 */
class CurrentTmIdTest {

    @Test
    fun `12月 - 第一学期进行中`() {
        assertEquals("20261", JgClient.guessCurrentTmId(java.time.LocalDate.parse("2026-12-19")))
    }

    @Test
    fun `9月 - 新学年第一学期开始`() {
        assertEquals("20271", JgClient.guessCurrentTmId(java.time.LocalDate.parse("2027-09-01")))
    }

    @Test
    fun `1月 - 跨公历年但学年未跨`() {
        assertEquals("20261", JgClient.guessCurrentTmId(java.time.LocalDate.parse("2027-01-15")))
    }

    @Test
    fun `3月 - 第二学期进行中`() {
        assertEquals("20262", JgClient.guessCurrentTmId(java.time.LocalDate.parse("2027-03-02")))
    }

    @Test
    fun `8月 - 暑假仍指向刚结束的第二学期`() {
        assertEquals("20262", JgClient.guessCurrentTmId(java.time.LocalDate.parse("2027-08-20")))
    }

    @Test
    fun `2月 - 寒假末按第二学期引导`() {
        assertEquals("20262", JgClient.guessCurrentTmId(java.time.LocalDate.parse("2027-02-25")))
    }

    @Test
    fun `权威周次缓存 - 学期匹配才可用`() {
        assertEquals(13, JgClient.usableAuthWeek(13, "20261", "20261"))
        assertNull(JgClient.usableAuthWeek(13, "20252", "20261"), "别的学期的周次定位过来会错周")
        assertNull(JgClient.usableAuthWeek(13, null, "20261"), "旧版缓存无学期标记，宁可不用（同步会补新值）")
        assertNull(JgClient.usableAuthWeek(null, "20261", "20261"))
    }
}
