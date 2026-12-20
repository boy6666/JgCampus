package com.jgcampus.core.net

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/**
 * 点击验证码提示字解码（2026-12-20 乱码修复）：
 * clicaptcha_text 实测为 **UTF-8** 的 URL 编码（规格文档误标 GBK——其自举例
 * %E8%AF%84 按 UTF-8 解得「评」，按 GBK 解得乱码「璇?」）。
 * 解码策略：UTF-8 优先，失败回退 GBK（防服务端真返回 GBK 的场景）。
 */
class CaptchaTextDecodeTest {

    @Test
    fun `UTF-8 编码 - 正确解码出汉字`() {
        assertEquals("评", urlDecodeCaptchaTextImpl("%E8%AF%84"))
        // 逗号（%2C）是数据分隔符，解码器忠实保留；UI 显示层再去掉
        assertEquals("评,价,好", urlDecodeCaptchaTextImpl("%E8%AF%84%2C%E4%BB%B7%2C%E5%A5%BD"))
    }

    @Test
    fun `GBK 编码 - 回退路径也能解出汉字`() {
        assertEquals("评", urlDecodeCaptchaTextImpl("%C6%C0"))
    }

    @Test
    fun `无编码内容原样返回`() {
        assertEquals("abc123", urlDecodeCaptchaTextImpl("abc123"))
    }

    @Test
    fun `加号转空格`() {
        assertEquals("评 价", urlDecodeCaptchaTextImpl("%E8%AF%84+%E4%BB%B7"))
    }
}
