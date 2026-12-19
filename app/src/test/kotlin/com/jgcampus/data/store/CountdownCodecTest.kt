package com.jgcampus.data.store

import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 自定义倒数日 JSON 序列化往返（SettingsStore 持久化用）。 */
class CountdownCodecTest {

    private val items = listOf(
        CustomCountdown(1, "四六级", LocalDate.parse("2026-12-20")),
        CustomCountdown(2, "校庆", LocalDate.parse("2026-10-01"), yearly = true),
        CustomCountdown(3, "报名截止", LocalDate.parse("2027-01-05")),
    )

    @Test
    fun `往返无损`() {
        assertEquals(items, CountdownCodec.fromJson(CountdownCodec.toJson(items)))
    }

    @Test
    fun `空列表与损坏输入安全`() {
        assertEquals(0, CountdownCodec.fromJson(CountdownCodec.toJson(emptyList())).size)
        assertEquals(0, CountdownCodec.fromJson("not json").size)
        assertEquals(0, CountdownCodec.fromJson("[{\"id\":\"x\"}]").size)
    }

    @Test
    fun `yearly 缺省为 false`() {
        val restored = CountdownCodec.fromJson("""[{"id":7,"name":"四六级","date":"2026-12-20"}]""")
        assertEquals(1, restored.size)
        assertTrue(!restored[0].yearly)
    }
}
