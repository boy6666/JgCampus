/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.model

import com.jgcampus.core.model.AdjustRecord
import org.json.JSONArray
import org.json.JSONObject

/** 调课基线 JSON 编解码（SettingsStore 持久化用；损坏输入一律还原成空列表）。 */
object AdjustBaselineCodec {

    fun toJson(records: List<AdjustRecord>): String = JSONArray().apply {
        for (r in records) put(
            JSONObject()
                .put("type", r.type)
                .put("courseName", r.courseName)
                .put("teacher", r.teacher)
                .put("weekDesc", r.weekDesc)
                .put("day", r.day)
                .put("section", r.section)
                .put("date", r.date)
                .put("room", r.room),
        )
    }.toString()

    fun fromJson(raw: String): List<AdjustRecord> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            AdjustRecord(
                type = o.optString("type"),
                courseName = o.optString("courseName"),
                teacher = o.optString("teacher"),
                weekDesc = o.optString("weekDesc"),
                day = o.optString("day"),
                section = o.optString("section"),
                date = o.optString("date"),
                room = o.optString("room"),
            )
        }
    }.getOrDefault(emptyList())
}
