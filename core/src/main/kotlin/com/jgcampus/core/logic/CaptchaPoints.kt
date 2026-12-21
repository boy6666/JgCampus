/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

import kotlin.math.roundToInt

/**
 * 点击式验证码坐标换算（规格 v0.1 §1b）。
 *
 * 教务 imginfo 格式："x1,y1-x2,y2|350|200"——坐标是**原始 350×200 验证码图**的整数坐标。
 * App 端显示的图会被缩放（宽度铺满表单），必须把显示坐标按比例换算回原始坐标系，
 * 否则点选位置整体偏移、永远校验失败。
 */
object CaptchaPoints {

    /** 教务验证码原始尺寸（imginfo.php 出图 350×200 JPG）。 */
    const val NATIVE_W = 350
    const val NATIVE_H = 200

    /**
     * 把显示坐标换算为教务 imginfo 提交串。
     * @param points 用户点选顺序（显示坐标系，单位 px）
     * @param displayW/displayH 显示时图的实际尺寸（px）
     * @return "x1,y1-x2,y2|350|200"；空点集返回空串（调用方不应提交）
     * @throws IllegalArgumentException 显示尺寸非法（调用方 bug）
     */
    fun buildImgInfo(
        points: List<Pair<Float, Float>>,
        displayW: Float,
        displayH: Float,
    ): String {
        if (displayW <= 0f || displayH <= 0f) {
            throw IllegalArgumentException("display size must be positive: ${displayW}x$displayH")
        }
        if (points.isEmpty()) return ""
        val scaleX = NATIVE_W / displayW
        val scaleY = NATIVE_H / displayH
        return points.joinToString("-") { (x, y) ->
            val nx = (x * scaleX).roundToInt().coerceIn(0, NATIVE_W)
            val ny = (y * scaleY).roundToInt().coerceIn(0, NATIVE_H)
            "$nx,$ny"
        } + "|$NATIVE_W|$NATIVE_H"
    }
}
