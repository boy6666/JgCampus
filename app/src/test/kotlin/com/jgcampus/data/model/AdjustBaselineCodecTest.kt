package com.jgcampus.data.model

import com.jgcampus.core.model.AdjustRecord
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 调课基线 JSON 序列化往返（SettingsStore 存取用）。 */
class AdjustBaselineCodecTest {

    private val records = listOf(
        AdjustRecord("调/停课", "示例课程甲(24软件)(1班)", "甲老师", "第5周", "周三", "1-2节", "2026-10-14", "主楼#101"),
        AdjustRecord("补课", "示例课程戊(24软件)(1班)", "戊老师", "第8周", "周一", "3-4节", "2026-11-02", "理工#203"),
    )

    @Test
    fun `往返无损`() {
        val json = AdjustBaselineCodec.toJson(records)
        assertEquals(records, AdjustBaselineCodec.fromJson(json))
    }

    @Test
    fun `空列表与损坏输入安全`() {
        assertEquals(0, AdjustBaselineCodec.fromJson(AdjustBaselineCodec.toJson(emptyList<AdjustRecord>())).size)
        assertEquals(0, AdjustBaselineCodec.fromJson("not json").size)
        assertEquals(0, AdjustBaselineCodec.fromJson("{\"items\":").size)
    }

    @Test
    fun `json 含全部字段名`() {
        val json = AdjustBaselineCodec.toJson(records)
        assertTrue(json.contains("courseName") && json.contains("weekDesc") && json.contains("room"))
    }
}
