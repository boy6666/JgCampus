/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.store

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** 自定义倒数日条目（四六级/放假/报名截止等，PRD §2.14）。 */
data class CustomCountdown(
    val id: Long,
    val name: String,
    val date: LocalDate,
    val yearly: Boolean = false,
)

/** 自定义倒数日 JSON 编解码（损坏输入一律还原成空列表）。 */
object CountdownCodec {

    fun toJson(items: List<CustomCountdown>): String = JSONArray().apply {
        for (it in items) put(
            JSONObject()
                .put("id", it.id)
                .put("name", it.name)
                .put("date", it.date.toString())
                .put("yearly", it.yearly),
        )
    }.toString()

    fun fromJson(raw: String): List<CustomCountdown> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val date = runCatching { LocalDate.parse(o.optString("date")) }.getOrNull()
                ?: return@mapNotNull null
            CustomCountdown(
                id = o.optLong("id", 0L),
                name = o.optString("name"),
                date = date,
                yearly = o.optBoolean("yearly", false),
            )
        }
    }.getOrDefault(emptyList())
}
