/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.store

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.jgcampus.data.store.TodoCodec.toJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

/** 每日待办条目（PRD §2.11）：标题/备注/截止时间/关联课程（可选）/完成状态，全本地不进教务系统。 */
data class TodoItem(
    val id: Long,
    val title: String,
    val note: String = "",
    val due: LocalDateTime? = null,
    val courseName: String = "",
    val done: Boolean = false,
    val createdAt: LocalDateTime = LocalDateTime.MIN,
)

/** 待办 JSON 编解码（损坏输入一律还原成空列表）——风格同 CountdownCodec。 */
object TodoCodec {

    fun toJson(items: List<TodoItem>): String = JSONArray().apply {
        for (it in items) put(
            JSONObject()
                .put("id", it.id)
                .put("title", it.title)
                .put("note", it.note)
                .put("due", it.due?.toString() ?: "")
                .put("course", it.courseName)
                .put("done", it.done)
                .put("createdAt", it.createdAt.toString()),
        )
    }.toString()

    fun fromJson(raw: String): List<TodoItem> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            TodoItem(
                id = o.optLong("id", 0L),
                title = o.optString("title"),
                note = o.optString("note"),
                due = o.optString("due").takeIf { it.isNotBlank() }
                    ?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() },
                courseName = o.optString("course"),
                done = o.optBoolean("done", false),
                createdAt = runCatching { LocalDateTime.parse(o.optString("createdAt")) }
                    .getOrDefault(LocalDateTime.MIN),
            )
        }
    }.getOrDefault(emptyList())
}

/** 待办增删改查纯函数（不可变列表进出；UI 层组合 [TodoPrefs.save] 持久化）。 */
object TodoOps {

    /** 新 id = 现有最大 id + 1（空列表从 1 起）。 */
    fun newId(items: List<TodoItem>): Long = (items.maxOfOrNull { it.id } ?: 0L) + 1L

    fun add(
        items: List<TodoItem>,
        title: String,
        note: String = "",
        due: LocalDateTime? = null,
        courseName: String = "",
        now: LocalDateTime = LocalDateTime.now(),
    ): List<TodoItem> = items + TodoItem(
        id = newId(items),
        title = title,
        note = note,
        due = due,
        courseName = courseName,
        createdAt = now,
    )

    fun remove(items: List<TodoItem>, id: Long): List<TodoItem> =
        items.filterNot { it.id == id }

    fun update(items: List<TodoItem>, id: Long, transform: (TodoItem) -> TodoItem): List<TodoItem> =
        items.map { if (it.id == id) transform(it) else it }

    /** 打勾/取消（完成状态切换）。 */
    fun toggleDone(items: List<TodoItem>, id: Long): List<TodoItem> =
        update(items, id) { it.copy(done = !it.done) }

    /**
     * 展示排序：未完成在前 → 有截止在前按截止升序 → 无截止按创建序 → 已完成沉底。
     * compareBy 到 createdAt 为止（sortedWith 是稳定排序，同键条目保留原顺序）。
     */
    fun sortByDue(items: List<TodoItem>): List<TodoItem> = items.sortedWith(
        compareBy(
            { it.done },
            { it.due == null },
            { it.due ?: LocalDateTime.MAX },
            { it.createdAt },
        ),
    )
}

private val Context.todoDataStore by preferencesDataStore(name = "todos")

/**
 * 待办反应式存储：独立 DataStore 文件（不动 SettingsStore——并行会话正在改它），
 * 值为一整段 JSON（[TodoCodec] 编解码），课表页徽标与待办页共享同一 Flow。
 */
class TodoPrefs(private val context: Context) {

    private object K {
        val items = stringPreferencesKey("todo_items")
    }

    fun flow(): Flow<List<TodoItem>> =
        context.todoDataStore.data.map { p: Preferences -> TodoCodec.fromJson(p[K.items].orEmpty()) }

    suspend fun save(items: List<TodoItem>) {
        context.todoDataStore.edit { it[K.items] = toJson(items) }
    }
}
