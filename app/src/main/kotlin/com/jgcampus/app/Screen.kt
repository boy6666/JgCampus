package com.jgcampus.app

/** 导航页签 */
sealed class Screen {
    object Login : Screen()
    data class Schedule(val semesterId: String = "") : Screen()
}
