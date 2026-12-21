/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.net

/**
 * 选课 Random 页（进行中）翻页表单（Task 15A.0 ③，2026-12-21 实测）。
 *
 * ⚠️ 红线（PRD §2.20）：App 无任何选课提交入口。本表单只用于翻页——
 * __EVENTTARGET 恒为 "Page"，绝不构造 "Add"（教务的选课提交动作是
 * __doPostBack('Add','<id>')，见 xk_random_sample.html 选择按钮）。
 * 黄金值由 JwClientXkTest 锁定。
 */
object XkPaging {

    /** Random 页翻页表单（__VIEWSTATE 从上一页 HTML 提取后原样回传）。 */
    fun pageForm(viewState: String, page: Int): Map<String, String> = mapOf(
        "__EVENTTARGET" to "Page",
        "__EVENTARGUMENT" to page.toString(),
        "__VIEWSTATE" to viewState,
    )
}
