/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.electric

import com.jgcampus.core.model.ElectricRecord
import org.json.JSONArray
import org.json.JSONObject

/** 电费缓存（Phase 9.2：6h 低频——xyfw「频繁绑定会限登录」，不能每次开页都打教务）。 */
data class ElectricCache(
    val type: String,                       // 查询区间：""=全部，"1"=7天，"2"=30天，"3"=90天，"4"=120天
    val records: List<ElectricRecord>,      // 日期倒序，首行余额即当前余额
    val fetchedAtEpochMs: Long,
) {
    val room: String get() = records.firstOrNull()?.room.orEmpty()

    companion object {
        const val TTL_MS = 6L * 60 * 60 * 1000

        fun isFresh(fetchedAtEpochMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
            nowMs - fetchedAtEpochMs < TTL_MS

        fun toJson(c: ElectricCache): String = JSONObject().apply {
            put("type", c.type)
            put("fetchedAt", c.fetchedAtEpochMs)
            put("records", JSONArray().apply {
                for (r in c.records) put(JSONObject().apply {
                    put("room", r.room)
                    put("date", r.date)
                    put("usageKwh", r.usageKwh)
                    put("usageFee", r.usageFee)
                    put("balance", r.balance)
                    put("totalUsage", r.totalUsage)
                    put("totalPurchase", r.totalPurchase)
                    put("unitPrice", r.unitPrice)
                })
            })
        }.toString()

        fun fromJson(raw: String?): ElectricCache? = runCatching {
            if (raw.isNullOrBlank()) return null
            val o = JSONObject(raw)
            val arr = o.getJSONArray("records")
            val records = (0 until arr.length()).map { i ->
                val m = arr.getJSONObject(i)
                ElectricRecord(
                    room = m.optString("room"),
                    date = m.optString("date"),
                    usageKwh = m.optDouble("usageKwh", 0.0),
                    usageFee = m.optDouble("usageFee", 0.0),
                    balance = m.optDouble("balance", 0.0),
                    totalUsage = m.optDouble("totalUsage", 0.0),
                    totalPurchase = m.optDouble("totalPurchase", 0.0),
                    unitPrice = m.optDouble("unitPrice", 0.0),
                )
            }
            ElectricCache(
                type = o.optString("type"),
                records = records,
                fetchedAtEpochMs = o.optLong("fetchedAt", 0L),
            )
        }.getOrNull()
    }
}
