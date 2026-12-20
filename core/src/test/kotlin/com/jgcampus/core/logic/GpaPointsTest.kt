package com.jgcampus.core.logic

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 官方绩点折算（教务系统「绩点查询」页说明原文，2026-12-20 实测抓取）：
 *   课程绩点 = 4 − 3×(100−X)²/1600（60≤X≤100），100 分对应 4.0，60 分对应 1.0，60 分以下绩点 0。
 * 五级制/等级成绩（优/良/合格…）教务未给出折算 → 返回 null（不计绩点，与 GpaCalculator 合同一致）。
 * 计算保持全精度；GPA 结果四舍五入两位由展示层负责（页面说明：加权学分绩点精确到小数点后两位）。
 */
class GpaPointsTest {

    @Test
    fun `边界 - 100 分与 60 分`() {
        assertEquals(4.0, GpaPoints.fromScore("100"))
        assertEquals(1.0, GpaPoints.fromScore("60"))
    }

    @Test
    fun `中间值 - 全精度不预先取整`() {
        // 85：4 − 3×225/1600 = 4 − 0.421875 = 3.578125
        assertEquals(3.578125, GpaPoints.fromScore("85"))
        // 90：4 − 3×100/1600 = 3.8125
        assertEquals(3.8125, GpaPoints.fromScore("90"))
    }

    @Test
    fun `不及格 - 60 以下绩点 0（挂科整条由调用方排除）`() {
        assertEquals(0.0, GpaPoints.fromScore("59"))
        assertEquals(0.0, GpaPoints.fromScore("0"))
    }

    @Test
    fun `等级成绩与非数字 - 不折算返回 null`() {
        assertNull(GpaPoints.fromScore("优"))
        assertNull(GpaPoints.fromScore("合格"))
        assertNull(GpaPoints.fromScore(""))
        assertNull(GpaPoints.fromScore("免修"))
    }

    @Test
    fun `域外数值 - 不折算返回 null`() {
        assertNull(GpaPoints.fromScore("101"))
        assertNull(GpaPoints.fromScore("-5"))
    }

    @Test
    fun `带空白与小数成绩 - 正常折算`() {
        assertEquals(3.578125, GpaPoints.fromScore(" 85 "))
        assertEquals(4.0, GpaPoints.fromScore("100.0"))
    }
}
