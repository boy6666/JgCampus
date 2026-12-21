/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.pref

/**
 * 应用深浅色策略（对齐 Nexio 的 ThemeMode）：
 * [SYSTEM] 跟随系统；[FOLLOW_WALLPAPER] 按壁纸平均明暗切换（无壁纸/未开启时回退系统）；
 * [LIGHT] / [DARK] 固定浅色 / 深色。
 */
enum class ThemeMode {
    SYSTEM,
    FOLLOW_WALLPAPER,
    LIGHT,
    DARK,
}