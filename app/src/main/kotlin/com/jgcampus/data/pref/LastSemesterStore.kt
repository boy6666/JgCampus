/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.pref

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.lastSemesterDataStore by preferencesDataStore(name = "last_semester")

/**
 * 记住上次使用的学期（冷启动恢复，用户拍板 2026-12-20）：
 * 独立 DataStore 文件，不动 SettingsStore（并行会话正在改它）。
 * 首次使用（无记录）→ 调用方兜底在授学期；无任何缓存 → 页面空白等每日同步。
 */
class LastSemesterStore(private val context: Context) {

    private object K {
        val tmId = stringPreferencesKey("last_semester_tm_id")
    }

    fun flow(): Flow<String?> =
        context.lastSemesterDataStore.data.map { p: Preferences -> p[K.tmId] }

    suspend fun load(): String? = flow().first()

    suspend fun save(tmId: String) {
        context.lastSemesterDataStore.edit { it[K.tmId] = tmId }
    }
}
