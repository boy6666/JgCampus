package com.jgcampus.data.collect

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 自动完整收录的并发闸门（用户拍板 2026-12-20：重登成功后自动静默完整收录，覆盖本地已有记录）。
 *
 * 登录成功事件历史上出现过被 StateFlow 合并吞掉/重复发射两种坑（cfa8560），
 * 闸门保证：一轮收录进行中时再次触发直接跳过；一轮结束后允许下一次登录再触发。
 */
class AutoCollectGateTest {

    @Test
    fun `begin - 未运行时放行 运行中拒绝`() {
        val gate = AutoCollectGate()
        assertTrue(gate.begin(), "首轮应放行")
        assertFalse(gate.begin(), "进行中重复触发必须跳过")
    }

    @Test
    fun `end - 结束后允许下一次登录再触发`() {
        val gate = AutoCollectGate()
        assertTrue(gate.begin())
        gate.end()
        assertTrue(gate.begin(), "上一轮结束后的新登录应放行")
    }

    @Test
    fun `异常路径 - finally 里 end 后闸门复位`() {
        val gate = AutoCollectGate()
        assertTrue(gate.begin())
        try {
            throw IllegalStateException("收录失败")
        } catch (_: IllegalStateException) {
            // 模拟收录失败
        } finally {
            gate.end()
        }
        assertTrue(gate.begin(), "失败不吞闸门")
    }
}
