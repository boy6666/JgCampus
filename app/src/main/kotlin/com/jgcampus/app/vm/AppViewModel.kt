/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.app.vm

import android.content.Context
import com.jgcampus.JgApplication
import com.jgcampus.app.QrCodec
import com.jgcampus.app.Screen
import com.jgcampus.core.net.JwClient
import com.jgcampus.core.parser.JwParser
import com.jgcampus.core.model.Course
import com.jgcampus.data.net.JgClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 全局 UI 状态 */
sealed class UiState {
    object Idle : UiState()
    object Loading : UiState()
    data class Error(val message: String) : UiState()
    data class Done(val info: String) : UiState()
}

/** 扫码登录状态 */
sealed class QrFlow {
    object Idle : QrFlow()
    /** @param secondsLeft 二维码剩余秒数（从拿到 ticket 链接那一刻起算 60s，与展示时机无关） */
    data class Waiting(val qrPng: android.graphics.Bitmap, val ticket: String, val secondsLeft: Int) : QrFlow()
    object Confirming : QrFlow()
    data class Failed(val msg: String) : QrFlow()
}

class AppViewModel(
    private val ctx: Context,
    /** 共享的教务客户端：由 JgApplication 提供，登录后 DailySync 等复用同一会话 */
    private val sharedJw: JwClient? = null,
) {

    companion object {
        /** 二维码有效期（秒）：实测教务 ticket 约 1 分钟失效，从获取链接起算 */
        const val QR_VALID_SECONDS = 60
    }

    private val client = sharedJw ?: JwClient(FileCookieJar(ctx))

    private val _screen = MutableStateFlow<Screen>(Screen.Login)
    val screen: StateFlow<Screen> = _screen

    private val _qr = MutableStateFlow<QrFlow>(QrFlow.Idle)
    val qr: StateFlow<QrFlow> = _qr

    private val _state = MutableStateFlow<UiState>(UiState.Idle)
    val state: StateFlow<UiState> = _state

    private val _courses = MutableStateFlow<List<Course>>(emptyList())
    val courses: StateFlow<List<Course>> = _courses

    /**
     * 登录完成信号（驻留布尔）：AppRoot 据此切主界面。
     * 不走 [state] 的字符串匹配——StateFlow 会合并快速连续赋值，
     * 「登录成功」曾在被 loadTimetable 的 Loading 覆盖后丢给收集器（2026-12-19 卡登录页根因）。
     */
    private val _loginSuccess = MutableStateFlow(false)
    val loginSuccess: StateFlow<Boolean> = _loginSuccess

    /** 账密登录控制器：与扫码共用同一会话客户端（生产用 IO 作用域） */
    val password = PasswordLoginController(client, CoroutineScope(Dispatchers.IO))

    /** 登录成功（扫码/账密共用）：翻转驻留信号 + 页面提示文案 + 触发自动完整收录 */
    fun notifyLoginSuccess() {
        _loginSuccess.value = true
        _state.value = UiState.Done("登录成功")
        // 用户拍板（2026-12-20）：重登成功后自动静默跑一次完整收录，覆盖本地已有记录。
        // 背景：备用通道只返回当前学期 + v0.4 缓存重置清空磁盘历史学期 → 学期下拉只剩一个；
        // 收录完成后磁盘学期齐全，下拉在有网（备用通道合并磁盘）/无网（磁盘回退）两种状态都恢复完整。
        // 闸门防重入（登录成功事件历史上被 StateFlow 合并重复发射过）；失败静默，不吵刚进门的用户。
        runCatching {
            val app = JgApplication.instance
            if (com.jgcampus.data.collect.FullCollector.autoGate.begin()) {
                app.syncScope.launch {
                    try {
                        runCatching { com.jgcampus.data.collect.FullCollector.collectAllData(app) { } }
                        runCatching { com.jgcampus.data.collect.FullCollector.refreshSemesterListsFromDisk(app) }
                    } finally {
                        com.jgcampus.data.collect.FullCollector.autoGate.end()
                    }
                }
            }
        }
    }

    /** 发起扫码登录：拿 ticket -> 渲染二维码 -> 倒计时+轮询 -> 确认后进课表；到期自动换新码 */
    fun startQrLogin() {
        _qr.value = QrFlow.Confirming
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val (url, ticket) = client.getQrTicket()
                // 60s 倒计时从"获取到链接"这一刻起算（getQrTicket 返回即计时），而非二维码渲染完成时
                val acquiredAt = System.currentTimeMillis()
                val bmp = QrCodec.render(url)
                _qr.value = QrFlow.Waiting(bmp, ticket, QR_VALID_SECONDS)
                while (true) {
                    kotlinx.coroutines.delay(1000)
                    val left = QR_VALID_SECONDS -
                        ((System.currentTimeMillis() - acquiredAt) / 1000L).toInt()
                    if (left <= 0) {
                        // 到期自动换新码（静默重启，不打断用户）
                        startQrLogin()
                        return@launch
                    }
                    if (left != (_qr.value as? QrFlow.Waiting)?.secondsLeft) {
                        val cur = _qr.value as? QrFlow.Waiting ?: return@launch
                        _qr.value = cur.copy(secondsLeft = left)
                    }
                    // 每 2 秒轮询一次（奇数秒跳过即可近似）
                    if (left % 2 == 0) {
                        when (client.pollQrTicket(ticket)) {
                            JwClient.QrState.CONFIRMED -> {
                                _qr.value = QrFlow.Idle
                                // 确认后的换取窗口极短，必须立即提交
                                if (client.confirmQrLogin(ticket)) {
                                    // 课表拉取交给进门后的 DailySync（这里再拉课表会覆盖
                                    // 「登录成功」状态值，收集器合并后丢信号 → 卡登录页）
                                    notifyLoginSuccess()
                                } else {
                                    _qr.value = QrFlow.Failed("换取会话失败")
                                }
                                return@launch
                            }
                            JwClient.QrState.EXPIRED -> {
                                // 服务端判定过期（如票被使用过）也自动换新码
                                startQrLogin()
                                return@launch
                            }
                            JwClient.QrState.PENDING -> {}
                        }
                    }
                }
            } catch (e: Exception) {
                _qr.value = QrFlow.Failed(e.message ?: "网络错误（需要校园网）")
            }
        }
    }

    /** 拉取并解析课表（缺省学期由日期推算，替代原硬编码 "20261"） */
    fun loadTimetable(tmId: String? = null) {
        val target = tmId ?: JgClient.guessCurrentTmId()
        _state.value = UiState.Loading
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val html = client.fetchTimetableHtml(target)
                val courses = JwParser.parseTimetable(html)
                _courses.value = courses
                _state.value = if (courses.isEmpty())
                    UiState.Error("课表为空或解析失败")
                else UiState.Done("${courses.size} 门排课")
                _screen.value = Screen.Schedule(target)
            } catch (e: Exception) {
                _state.value = UiState.Error(e.message ?: "加载失败")
            }
        }
    }

    fun logout() {
        (client.cookieJar as? FileCookieJar)?.clear()
        _screen.value = Screen.Login
        _courses.value = emptyList()
        _loginSuccess.value = false
    }
}
