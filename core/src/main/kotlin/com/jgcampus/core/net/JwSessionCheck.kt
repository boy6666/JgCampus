/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.net

/**
 * 教务会话判定（对 HTML 响应的反向检查）。
 *
 * 为什么是反向检查：各数据页结构差异大——课表页有 tm_id/daycss，
 * 考试安排页（ksap，搜索页）两者皆无，考勤页同样没有。正向找标记会误伤
 * （2026-12-19：考试页被误判「会话已失效」）。登录首页唯一独有特征是
 * 表单 action「c=Login」——普通词「登录」不行，因为已登录页面有「退出登录」链接。
 */
object JwSessionCheck {

    /** 登录页独有标记（表单 action）。 */
    const val LOGIN_MARKER = "c=Login"

    /** true = 会话已失效/未登录（含空响应——保守处理，触发上层重试或重新登录）。 */
    fun isLoggedOut(html: String): Boolean =
        html.isBlank() || html.contains(LOGIN_MARKER)
}
