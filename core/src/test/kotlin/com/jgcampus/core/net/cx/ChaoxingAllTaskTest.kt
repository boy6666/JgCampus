package com.jgcampus.core.net.cx

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * 「我的作业」聚合页解析（协议参考 Sage-Bound-Xplore-Yonder-Yield 实证实现，2026-12-20）：
 * GET mooc1-api/mooc-ans/mooc2/work/all-task（Cookie 会话）→
 * 每个 li[data*=work/task] 一条作业（data URL 含 workId/courseId/classId/enc），
 * 标题 = p.overHidden2，状态 = span.stuStatus，课程名 = 正文《X》。
 * 会话失效 = 重定向到 passport2；页面缺「我的作业」= 结构改版。
 * 截止时间不在该页上（参考实现同样留空），UI 不造假数据。
 */
class ChaoxingAllTaskTest {

    private lateinit var server: MockWebServer

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    private fun client() = ChaoxingClient(
        passportBase = server.url("/").toString().trimEnd('/'),
        mooc2Base = server.url("/").toString().trimEnd('/'),
        allTaskBase = server.url("/").toString().trimEnd('/'),
    )

    private val allTaskHtml = """
        <!DOCTYPE html>
        <html><head><title>作业列表</title></head><body>
        <div class="has-content"><h2>我的作业</h2><div class="bottomList"><ul>
          <li data="https://x/mooc2/work/task?courseId=1001&classId=2001&cpi=3001&workId=50001&enc=ta">
            <div class="right-content">
              <p class="overHidden2 fl">示例作业一：面向对象练习</p>
              <span class="stuStatus ">未提交</span>
              <p class="color-shallow">《示例课程A》</p>
            </div>
          </li>
          <li data="https://x/mooc2/work/task?courseId=1001&classId=2001&cpi=3001&workId=50002&enc=tb">
            <div class="right-content">
              <p class="overHidden2 fl">示例作业二：列表与字典</p>
              <span class="stuStatus ">待批阅</span>
              <p class="color-shallow">《示例课程A》</p>
            </div>
          </li>
          <li data="https://x/mooc2/work/task?courseId=1003&classId=2003&cpi=3001&workId=50003&enc=tc">
            <div class="right-content">
              <p class="overHidden2 fl">示例作业三：视听语言分析</p>
              <span class="stuStatus ">已完成</span>
              <p class="color-shallow">《示例课程B》</p>
            </div>
          </li>
          <li><div class="right-content"><p class="overHidden2 fl">没有链接的条目</p></div></li>
        </ul></div></div></body></html>
    """.trimIndent()

    private fun session() = ChaoxingSession(uid = "1", cookieHeader = "_uid=1; _d=d; vc3=v")

    @Test
    fun `解析作业条目 - 三条有效一条无链接过滤`() {
        server.enqueue(MockResponse.Builder().body(allTaskHtml).build())
        val works = client().getAllTask(session())
        assertEquals(3, works.size)
        val first = works[0]
        assertEquals("50001", first.workId)
        assertEquals("示例作业一：面向对象练习", first.title)
        assertEquals("未提交", first.status)
        assertEquals("1001", first.courseId)
        assertEquals("2001", first.classId)
        assertEquals("示例课程A", first.courseName)
        assertEquals(false, first.done)
        assertTrue(works[1].done, "待批阅算已完成态")
        assertTrue(works[2].done)
    }

    @Test
    fun `会话失效 - 重定向到登录域`() {
        server.enqueue(
            MockResponse.Builder().code(302)
                .addHeader("Location", "https://passport2.chaoxing.com/login")
                .body("").build(),
        )
        try {
            client().getAllTask(session())
            fail("应抛出会话过期")
        } catch (e: ChaoxingException) {
            assertTrue(e.authFailed)
        }
    }

    @Test
    fun `页面改版 - 缺「我的作业」标记报结构错误`() {
        server.enqueue(MockResponse.Builder().body("<html><body>别的页面</body></html>").build())
        try {
            client().getAllTask(session())
            fail("应抛出结构改版")
        } catch (e: ChaoxingException) {
            assertTrue(!e.authFailed, "结构问题不是认证问题")
            assertTrue(e.message!!.contains("结构"))
        }
    }
}
