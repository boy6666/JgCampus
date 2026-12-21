/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.model

/** 全校课表查询（/pub/ lb=cr）返回的一间教室：占用矩阵行。 */
data class PubRoom(
    val name: String,      // 教室号，如 主1#106、主1#517（里间）
    val type: String,      // 教室类型：专业教室/多媒体教室/专业机房…
    val seats: Int,        // 座位数；页面未标注为 0
    val busy: Set<Int>,    // 占用的语义节次（1,2,3,4,51,52,5..11）
) {
    /** 指定节次集合整体空闲（与占用无交集）才可约。 */
    fun isFreeAt(sections: Set<Int>): Boolean = busy.intersect(sections).isEmpty()
}
