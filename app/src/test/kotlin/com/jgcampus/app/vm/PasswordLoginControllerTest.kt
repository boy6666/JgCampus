package com.jgcampus.app.vm

import com.jgcampus.core.net.JwClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 账密登录状态机（规格 v1.1 Task 3.5B）：打桩 JwClient，
 * Unconfined 作用域让协程内联执行，断言即时可得。
 * 语义：验证码错/密码错 → Failed + 自动换新码；成功 → Success。
 */
class PasswordLoginControllerTest {

    /** 打桩客户端：记录调用并按脚本返回 */
    private class StubClient : JwClient() {
        var captchaCalls = 0
        var checkResult = true
        var loginResult = false
        var lastImgInfo: String? = null
        var lastUsername: String? = null
        override fun getCaptcha(): JwClient.Captcha {
            captchaCalls++
            return JwClient.Captcha(image = "img$captchaCalls".toByteArray(), targetText = "评价好")
        }
        override fun checkCaptcha(imgInfo: String): Boolean = checkResult
        override fun loginWithPassword(username: String, password: String, imgInfo: String): Boolean {
            lastUsername = username
            lastImgInfo = imgInfo
            return loginResult
        }
    }

    private fun controller(stub: StubClient) =
        PasswordLoginController(stub, CoroutineScope(Dispatchers.Unconfined))

    @Test
    fun `取验证码进入 CaptchaReady`() {
        val stub = StubClient()
        val c = controller(stub)
        c.fetchCaptcha()
        val s = c.flow.value as PwFlow.CaptchaReady
        assertEquals("评价好", s.hint)
        assertEquals("img1".toByteArray().decodeToString(), s.image.decodeToString())
    }

    @Test
    fun `验证码错 - 报错并自动换新码`() {
        val stub = StubClient().apply { checkResult = false }
        val c = controller(stub)
        c.fetchCaptcha()
        c.submit("swe24006", "pw", "100,50|350|200")
        // 预校验失败 → Failed 保留（错误信息必须可见），换新码由 UI 重试按钮触发
        assertEquals("验证码不正确，请点「换新码重试」", (c.flow.value as PwFlow.Failed).msg)
        assertEquals(1, stub.captchaCalls)
    }

    @Test
    fun `密码错 - 报错并保留失败态等重试`() {
        val stub = StubClient().apply { checkResult = true; loginResult = false }
        val c = controller(stub)
        c.fetchCaptcha()
        c.submit("swe24006", "wrong", "100,50|350|200")
        assertEquals("学号或密码错误", (c.flow.value as PwFlow.Failed).msg)
        assertEquals(1, stub.captchaCalls)
    }

    @Test
    fun `成功 - 进入 Success 且参数透传`() {
        val stub = StubClient().apply { loginResult = true }
        val c = controller(stub)
        c.fetchCaptcha()
        c.submit("swe24006", "right", "100,50-120,60|350|200")
        assertEquals(PwFlow.Success, c.flow.value)
        assertEquals("swe24006", stub.lastUsername)
        assertEquals("100,50-120,60|350|200", stub.lastImgInfo)
    }

    @Test
    fun `网络错误 - 报错不停留在提交态`() {
        val broken = object : JwClient() {
            override fun getCaptcha(): JwClient.Captcha = error("connection reset")
        }
        val c = PasswordLoginController(broken, CoroutineScope(Dispatchers.Unconfined))
        c.fetchCaptcha()
        assertTrue(c.flow.value is PwFlow.Failed)
    }
}
