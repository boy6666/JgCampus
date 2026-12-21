/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.cache

import android.content.Context
import com.jgcampus.core.model.AdjustRecord
import com.jgcampus.data.model.AdjustBaselineCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** 调停补课缓存条目（缓存②）：diff 基线升级为正式缓存。 */
data class CachedAdjust(
    val fetchedAt: LocalDate,
    val records: List<AdjustRecord>,
)

/**
 * 调停补课记录本地缓存：单文件 JSON（ScheduleCache 风格：原子写、损坏当空、不引入 Room）。
 * 写入方：DailySync / AdjustPollWorker 每次成功抓取整体替换；
 * 读取方：AdjustDiff 基线 + 课表页补课实时渲染（AdjustedTimetableResolver）。
 */
class AdjustCache(private val context: Context) {

    private fun file(): File = File(context.filesDir, "adjust_records.json")

    /** 读取；无缓存或损坏返回 null。 */
    suspend fun load(): CachedAdjust? = withContext(Dispatchers.IO) {
        try {
            val f = file()
            if (!f.exists()) return@withContext null
            val json = JSONObject(f.readText())
            CachedAdjust(
                fetchedAt = LocalDate.parse(json.getString("fetchedAt")),
                records = AdjustBaselineCodec.fromJson(json.getJSONArray("records").toString()),
            )
        } catch (_: Exception) {
            null
        }
    }

    /** 整体替换保存（原子写：先写 .tmp 再 rename；失败保留旧文件，diff 基线不退化）。 */
    suspend fun save(records: List<AdjustRecord>) = withContext(Dispatchers.IO) {
        try {
            val f = file()
            val json = JSONObject().apply {
                put("fetchedAt", LocalDate.now().toString())
                put("records", AdjustBaselineCodec.toJson(records))
            }
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(f)) {
                tmp.delete()
                throw java.io.IOException("rename failed: ${f.name}")
            }
        } catch (_: Exception) {
            // 落盘失败静默：渲染仍可用旧文件；下次成功抓取重建
        }
    }
}
