/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.widget

import android.content.Context
import com.jgcampus.data.model.Course
import com.jgcampus.data.model.WeekDates

/**
 * 桌面小部件推送桩：嘉庚版小部件尚未实现（排期 M4）。
 * 保持既定调用形状（非挂起、Context 首参），push 永远 no-op，
 * 同步流程不因此报错。小部件实现后替换本文件即可。
 */
object WidgetPusher {
    fun push(
        context: Context,
        courses: List<Course>,
        weekDates: WeekDates?,
        courseColorIndex: Map<String, Int>?,
        skippedKeys: Set<String> = emptySet(),
        holidayAdjust: Boolean = false,
    ) {
        // no-op：小部件排期实现后替换
    }
}
