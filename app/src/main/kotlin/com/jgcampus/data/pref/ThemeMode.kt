/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（包名替换、嘉庚教务
 * 数据源适配、文案与交互调整等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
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