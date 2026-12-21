/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.store

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jgcampus.ui.xk.XkSelectionCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.xkSelectionDataStore by preferencesDataStore(name = "xk_selection")

/**
 * 选课候选已选清单存储（Task 15A.6）：独立 DataStore 文件，值为 JSON 数组
 * （课程班 id，跨轮次共用 id 唯一）。换学期重新拉取后 id 语义由整份重拉覆盖，
 * 残留 id 不在库里时 UI 自动忽略。
 */
class XkSelectionPrefs(private val context: Context) {

    private object K {
        val ids = stringPreferencesKey("xk_selection_ids")
    }

    fun flow(): Flow<List<Int>> =
        context.xkSelectionDataStore.data.map { p -> XkSelectionCodec.fromJson(p[K.ids].orEmpty()) }

    suspend fun save(ids: List<Int>) {
        context.xkSelectionDataStore.edit { it[K.ids] = XkSelectionCodec.toJson(ids) }
    }
}
