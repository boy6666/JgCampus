/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus

import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * 全局崩溃捕获：堆栈写入 files/crash_last.txt，下次启动由 AppRoot 弹窗展示，
 * 便于远程（无 adb）定位闪退。
 */
object CrashGuard : Thread.UncaughtExceptionHandler {
    private const val FILE_NAME = "crash_last.txt"
    private var defaultHandler: Thread.UncaughtExceptionHandler? = null

    fun install(app: JgApplication) {
        defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(this)
    }

    fun lastCrashFile(app: JgApplication): File = File(app.filesDir, FILE_NAME)

    fun clear(app: JgApplication) {
        runCatching { lastCrashFile(app).delete() }
    }

    override fun uncaughtException(t: Thread, e: Throwable) {
        runCatching {
            val sw = StringWriter()
            e.printStackTrace(PrintWriter(sw))
            val app = JgApplication.instance
            lastCrashFile(app).writeText(
                buildString {
                    appendLine("time=${System.currentTimeMillis()}")
                    appendLine("thread=${t.name}")
                    appendLine(sw.toString())
                },
            )
        }
        defaultHandler?.uncaughtException(t, e)
    }
}
