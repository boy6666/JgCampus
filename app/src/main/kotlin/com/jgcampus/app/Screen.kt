/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.app

/** 导航页签 */
sealed class Screen {
    object Login : Screen()
    data class Schedule(val semesterId: String = "") : Screen()
}
