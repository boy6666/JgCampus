/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.app.vm

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.io.File

/** Cookie 文件持久化（应用私有目录；教务与 /room/ 共用 PHPSESSID；xyfw 用独立文件分域）。 */
class FileCookieJar(ctx: Context, fileName: String = "jw_cookies.txt") : CookieJar {
    private val file = File(ctx.filesDir, fileName)

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val map = load().associateBy { "${it.name}|${it.domain}" }.toMutableMap()
        cookies.forEach { map["${it.name}|${it.domain}"] = it }
        file.writeText(map.values.joinToString("\n") { c ->
            listOf(c.name, c.value, c.domain, c.path, c.expiresAt.toString(), c.secure.toString()).joinToString("\t")
        })
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        load().filter { it.matches(url) }

    /** 按名读取 cookie 值（如 jgxy_jw_user=学号）；无此 cookie 返回 null。 */
    fun cookieValue(name: String): String? =
        load().firstOrNull { it.name == name }?.value

    @Synchronized
    fun clear() = file.delete()

    private fun load(): List<Cookie> = try {
        file.readLines().filter { it.isNotBlank() }.mapNotNull { line ->
            val p = line.split("\t")
            if (p.size < 6) return@mapNotNull null
            Cookie.Builder()
                .name(p[0]).value(p[1]).domain(p[2]).path(p[3])
                .expiresAt(p[4].toLongOrNull() ?: 0L)
                .apply { if (p[5] == "true") secure() }
                .build()
        }
    } catch (e: Exception) { emptyList() }
}
