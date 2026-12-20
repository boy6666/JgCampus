package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * xyfw 电费表解析（Phase 9 Task 9.2）。
 * /home/electric.html 为服务端直渲染 layui 表格（规格 §7 待探#1 结论：无 XHR），
 * 表头 = 房间/日期/用量（度/吨）/用量（元）/缴费余额（元）/总用量/总购量/单价，
 * 解析按表头名映射列位（列序变化不敏感），非数据行跳过。
 * 样本已去隐私化（房间 DEMO-0101、数值整体缩放），生成脚本 tmp/synthesize_electric.py。
 */
class XyfwParserTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `解析合成样本 - 7 行记录字段完整`() {
        val records = XyfwParser.parseElectric(res("xyfw_electric_sample.html"))
        assertEquals(7, records.size, "实际 ${records.size}")
        val first = records.first()
        assertEquals("DEMO-0101", first.room)
        assertEquals("2026-12-19", first.date)
        assertEquals(3.87, first.usageKwh, 0.001)
        assertEquals(2.30, first.usageFee, 0.001)
        assertEquals(28.88, first.balance, 0.001)
        assertEquals(6458.11, first.totalUsage, 0.001)
        assertEquals(6511.09, first.totalPurchase, 0.001)
        assertEquals(0.70, first.unitPrice, 0.001)
        // 第二行日期递减（数据按日期倒序，最新在前）
        assertEquals("2026-12-18", records[1].date)
        assertEquals(30.68, records[1].balance, 0.001)
    }

    @Test
    fun `列序打乱 - 仍按表头名正确映射`() {
        val html = """
            <table class="layui-table">
              <tr><th>单价（元/度）</th><th>日期</th><th>缴费余额（元）</th><th>房间</th><th>用量（度/吨）</th></tr>
              <tr><td>0.70</td><td>2026-12-19</td><td>28.88</td><td>DEMO-0101</td><td>3.87</td></tr>
            </table>
        """.trimIndent()
        val records = XyfwParser.parseElectric(html)
        assertEquals(1, records.size)
        with(records[0]) {
            assertEquals("DEMO-0101", room)
            assertEquals("2026-12-19", date)
            assertEquals(3.87, usageKwh, 0.001)
            assertEquals(28.88, balance, 0.001)
            assertEquals(0.70, unitPrice, 0.001)
        }
    }

    @Test
    fun `缺列容错 - 少一列其余照常解析（缺失字段为 0）`() {
        val html = """
            <table class="layui-table">
              <tr><th>房间</th><th>日期</th><th>缴费余额（元）</th></tr>
              <tr><td>DEMO-0101</td><td>2026-12-19</td><td>28.88</td></tr>
            </table>
        """.trimIndent()
        val records = XyfwParser.parseElectric(html)
        assertEquals(1, records.size)
        assertEquals(28.88, records[0].balance, 0.001)
        assertEquals(0.0, records[0].usageKwh, 0.001)
    }

    @Test
    fun `无电费表或非数据行 - 返回空列表`() {
        assertTrue(XyfwParser.parseElectric("<html><body><p>没有记录</p></body></html>").isEmpty())
        assertTrue(XyfwParser.parseElectric("").isEmpty())
    }
}
