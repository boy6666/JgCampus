/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.net

import com.jgcampus.data.model.Semester

/**
 * 正方遗留常量桩：AccountScreen（服务器设置页）的 UI 常量，
 * 嘉庚教务是固定地址（jw.xujc.com），baseUrl 编辑功能后续评估是否隐藏。
 */
object ZFClient {
    const val DEFAULT_BASE_URL = "http://jw.xujc.com"
}

/** 凭据读取接口（会话过期自动重登用），实现见 [com.jgcampus.data.pref.SettingsStore]。 */
interface CredentialStore {
    suspend fun loadCredentials(): Credentials?
}

data class Credentials(val username: String, val password: String?)

/** 有效学期缓存接口，实现见 [com.jgcampus.data.pref.SettingsStore]。 */
interface SemesterCache {
    /** 读取有效学期缓存；无缓存或已过期返回 null。 */
    suspend fun loadValidSemesters(): List<Semester>?

    /** 保存有效学期缓存。 */
    suspend fun saveValidSemesters(semesters: List<Semester>)
}
