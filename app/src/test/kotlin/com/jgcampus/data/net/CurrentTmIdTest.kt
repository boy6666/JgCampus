package com.jgcampus.data.net

import org.junit.Test
import kotlin.test.assertEquals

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
}
