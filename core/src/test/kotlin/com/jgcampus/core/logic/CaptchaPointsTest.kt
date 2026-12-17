package com.jgcampus.core.logic

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * 点击式验证码坐标换算（规格 v0.1 §1b / v1.1 Task 3.5A）。
 * 教务 imginfo 格式："x1,y1-x2,y2|350|200"（原始 350×200 坐标系，整数）。
 * App 显示的验证码图会被缩放，必须把显示坐标换算回原始坐标系。
 */
class CaptchaPointsTest {

    @Test
    fun `原生坐标系直传`() {
        assertEquals(
            "100,50-200,150|350|200",
            CaptchaPoints.buildImgInfo(listOf(100f to 50f, 200f to 150f), 350f, 200f),
        )
    }

    @Test
    fun `缩放显示坐标映射回原始坐标系`() {
        // 显示 700×400（放大 2 倍）：显示 (300,200) → 原始 (150,100)
        assertEquals(
            "150,100|350|200",
            CaptchaPoints.buildImgInfo(listOf(300f to 200f), 700f, 400f),
        )
        // 显示 175×100（缩小一半）：显示 (87,26) → 原始 (174,52)
        assertEquals(
            "174,52|350|200",
            CaptchaPoints.buildImgInfo(listOf(87f to 26f), 175f, 100f),
        )
    }

    @Test
    fun `四舍五入取整且顺序保留`() {
        val out = CaptchaPoints.buildImgInfo(
            listOf(10.4f to 20.6f, 30.5f to 40.5f, 50.0f to 60.0f),
            350f, 200f,
        )
        assertEquals("10,21-31,41-50,60|350|200", out)
    }

    @Test
    fun `越界坐标钳制到图内`() {
        val out = CaptchaPoints.buildImgInfo(listOf(-5f to -5f, 400f to 250f), 350f, 200f)
        assertEquals("0,0-350,200|350|200", out)
    }

    @Test
    fun `空点集返回空串（不应提交）`() {
        assertEquals("", CaptchaPoints.buildImgInfo(emptyList(), 350f, 200f))
    }

    @Test
    fun `非法显示尺寸抛异常（调用方 bug）`() {
        val e = assertFailsWith<IllegalArgumentException> {
            CaptchaPoints.buildImgInfo(listOf(10f to 10f), 0f, 200f)
        }
        assertTrue(e.message!!.contains("display"))
    }
}
