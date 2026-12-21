/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.pref

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.scheduleDisplayDataStore by preferencesDataStore(name = "schedule_display")

/** 课表页显示偏好（设置→功能页调停补课分区）：独立 DataStore，不动 SettingsStore。 */
class ScheduleDisplayPrefs(private val context: Context) {

    private object K {
        val showCancelled = booleanPreferencesKey("show_cancelled")
    }

    fun flow(): Flow<Boolean> =
        context.scheduleDisplayDataStore.data.map { p: Preferences -> p[K.showCancelled] ?: true }

    suspend fun load(): Boolean = flow().first()

    fun save(v: Boolean) {
        runBlocking { context.scheduleDisplayDataStore.edit { it[K.showCancelled] = v } }
    }
}
