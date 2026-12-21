/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.app.vm

import com.jgcampus.core.net.JwClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 账密登录状态（规格 v1.1 Task 3.5B）。image 为原始 350×200 JPG 字节。 */
sealed class PwFlow {
    object Idle : PwFlow()
    object LoadingCaptcha : PwFlow()
    /** @param hint 要依次点击的字（如「评价好」，来自 Set-Cookie clicaptcha_text） */
    data class CaptchaReady(val image: ByteArray, val hint: String) : PwFlow()
    object Submitting : PwFlow()
    data class Failed(val msg: String) : PwFlow()
    object Success : PwFlow()
}

/**
 * 账密登录状态机：取验证码 → 用户点选 → 预校验（区分验证码错/密码错）→ 登录。
 *
 * 语义（与测试对齐）：
 * - checkCaptcha 预校验失败 → Failed「验证码不正确」+ 自动换新码；
 * - 登录失败 → Failed「学号或密码错误」+ 自动换新码（验证码已消费）；
 * - 成功 → Success（凭据记忆由 UI 层处理，本类不碰存储）。
 *
 * 不依赖 Android 类型（图以 ByteArray 传递），可在 JVM 打桩测试。
 */
class PasswordLoginController(
    private val jw: JwClient,
    private val scope: CoroutineScope,
) {

    private val _flow = MutableStateFlow<PwFlow>(PwFlow.Idle)
    val flow: StateFlow<PwFlow> = _flow

    /** 获取新验证码。调度器由 [scope] 决定（生产注入 IO 作用域，测试注入 Unconfined）。 */
    fun fetchCaptcha() {
        _flow.value = PwFlow.LoadingCaptcha
        scope.launch {
            try {
                val c = jw.getCaptcha()
                _flow.value = PwFlow.CaptchaReady(image = c.image, hint = c.targetText)
            } catch (e: Exception) {
                _flow.value = PwFlow.Failed(e.message ?: "网络错误（需要校园网）")
            }
        }
    }

    /** 提交账密登录。imgInfo 由 UI 层用 CaptchaPoints 换算（原始坐标系）。
     *  失败后保留 Failed 态（错误信息必须可见），换新码由 UI 的重试按钮触发。 */
    fun submit(username: String, password: String, imgInfo: String) {
        if (imgInfo.isBlank()) return
        _flow.value = PwFlow.Submitting
        scope.launch {
            try {
                if (!jw.checkCaptcha(imgInfo)) {
                    _flow.value = PwFlow.Failed("验证码不正确，请点「换新码重试」")
                    return@launch
                }
                if (jw.loginWithPassword(username, password, imgInfo)) {
                    _flow.value = PwFlow.Success
                } else {
                    _flow.value = PwFlow.Failed("学号或密码错误")
                }
            } catch (e: Exception) {
                _flow.value = PwFlow.Failed(e.message ?: "网络错误（需要校园网）")
            }
        }
    }

    /** 回到初始态（切换登录方式/登出时）。 */
    fun reset() {
        _flow.value = PwFlow.Idle
    }
}
