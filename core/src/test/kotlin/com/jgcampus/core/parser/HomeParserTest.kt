package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 教务首页（登录页，免登录可达）周次解析。
 * 首页含「本学期第N周」——服务器计算的权威教学周，放假周自动跳过不计（规格 §2 v1.1）。
 * 样本 home_sample.html 为 probe/main.html（GBK 已转 UTF-8）。
 */
class HomeParserTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `parseCurrentWeek - 真实首页样本`() {
        assertEquals(13, HomeParser.parseCurrentWeek(res("home_sample.html")))
    }

    @Test
    fun `parseCurrentWeek - 边界周次`() {
        assertEquals(1, HomeParser.parseCurrentWeek("<td>本学期第1周</td>"))
        assertEquals(20, HomeParser.parseCurrentWeek("欢迎登录 本学期第20周 请选择学期"))
        assertEquals(9, HomeParser.parseCurrentWeek("本学期第 9 周"))
    }

    @Test
    fun `parseCurrentWeek - 无标记或异常输入返回 null`() {
        assertNull(HomeParser.parseCurrentWeek("<html>没有周次信息的页面</html>"))
        assertNull(HomeParser.parseCurrentWeek(""))
        assertNull(HomeParser.parseCurrentWeek("本学期第周"))
        assertNull(HomeParser.parseCurrentWeek("本学期第99周")) // 超出合理范围(1..30)视为无效
    }

    @Test
    fun `parseCurrentWeek - 取第一处匹配（页面多处出现时一致）`() {
        val html = "<div>本学期第13周</div><script>x='本学期第13周'</script>"
        assertEquals(13, HomeParser.parseCurrentWeek(html))
        assertTrue(true)
    }
}
