package com.jgcampus.core.net.cx

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 超星 fanyalogin 密码加密（参考 FxxkStar 实证实现）：
 * DES/ECB/PKCS5Padding，key=u2oh6Vu^（8 字节），输出 hex。
 * 已知向量由 python cryptography 独立生成（2026-12-19）。
 */
class ChaoxingCryptoTest {

    @Test
    fun `已知向量 - test123456`() {
        assertEquals("0a1a3bdbe71ac838cc24e9cb48641779", ChaoxingCrypto.desEncryptHex("test123456"))
    }

    @Test
    fun `已知向量 - 手机号格式`() {
        assertEquals("0da1ed93dd5a3b280213e54eefc52771", ChaoxingCrypto.desEncryptHex("13800001234"))
    }

    @Test
    fun `确定性 - 同输入同输出`() {
        assertEquals(ChaoxingCrypto.desEncryptHex("abc123"), ChaoxingCrypto.desEncryptHex("abc123"))
    }

    @Test
    fun `输出为 hex 且长度为 8 字节倍数`() {
        val out = ChaoxingCrypto.desEncryptHex("x")
        assertEquals(16, out.length) // 单块 8 字节 = 16 hex 字符
        assertTrue(out.all { it in "0123456789abcdef" })
    }
}
