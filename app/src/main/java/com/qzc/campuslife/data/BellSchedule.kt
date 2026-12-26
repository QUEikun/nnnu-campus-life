package com.qzc.campuslife.data

import java.time.LocalTime

/**
 * 学校作息时间（2026-12 用户提供的本校作息表）。
 *
 * 这是所有时间显示的唯一来源：课表左侧的节次时间、点格子的详情、桌面小部件
 * 「今天几节课」都从这里取，不再按「8:00 起每节 45 分钟」瞎算。
 *
 * 大节划分（教务课表行首就是按大节排的）：
 *   第一大节 = 1,2 小节    第二大节 = 3,4 小节    第三大节 = 5 小节
 *   第四大节 = 6,7 小节    第五大节 = 8,9 小节    第六大节 = 10,11,12 小节
 */
object Bell {

    data class Section(
        val no: Int,
        val startHour: Int, val startMin: Int,
        val endHour: Int, val endMin: Int
    ) {
        val start: LocalTime get() = LocalTime.of(startHour, startMin)
        val end: LocalTime get() = LocalTime.of(endHour, endMin)
        fun startText() = "%02d:%02d".format(startHour, startMin)
        fun endText() = "%02d:%02d".format(endHour, endMin)
    }

    /** 1~13 小节，index = no - 1；13 节按 12 节后顺延排（教务课表里确有「第7大节 (13小节)」） */
    val sections: List<Section> = listOf(
        Section(1, 8, 30, 9, 10),
        Section(2, 9, 15, 9, 55),
        Section(3, 10, 10, 10, 50),
        Section(4, 10, 55, 11, 35),
        Section(5, 11, 40, 12, 20),
        Section(6, 14, 20, 15, 0),
        Section(7, 15, 5, 15, 45),
        Section(8, 16, 0, 16, 40),
        Section(9, 16, 45, 17, 25),
        Section(10, 19, 10, 19, 50),
        Section(11, 20, 0, 20, 40),
        Section(12, 20, 50, 21, 30),
        Section(13, 21, 40, 22, 20)
    )

    data class Block(val no: Int, val sections: List<Int>, val name: String) {
        val first: Int get() = sections.first()
        val last: Int get() = sections.last()
        /** 左侧列的小标签：1-2 / 5 / 6-7 / 10-12 */
        val span: String get() = if (sections.size == 1) "$first" else "$first-${last}"
        val startText: String get() = sections.firstOrNull()?.let { sectionAt(it)?.startText() } ?: ""
        val endText: String get() = sections.lastOrNull()?.let { sectionAt(it)?.endText() } ?: ""
    }

    private val blocksList: List<Block> = listOf(
        Block(1, listOf(1, 2), "第一大节"),
        Block(2, listOf(3, 4), "第二大节"),
        Block(3, listOf(5), "第三大节"),
        Block(4, listOf(6, 7), "第四大节"),
        Block(5, listOf(8, 9), "第五大节"),
        Block(6, listOf(10, 11, 12), "第六大节"),
        Block(7, listOf(13), "第七大节")
    )

    fun blocks(): List<Block> = blocksList

    fun sectionAt(no: Int): Section? = sections.getOrNull(no - 1)

    fun blockOfSection(no: Int): Block? = blocksList.firstOrNull { no in it.sections }

    /** 「第1-2节」「第10-12节」「第5节」→ [1,2] / [10,11,12] / [5]（区间要展开，不能只取端点） */
    fun sectionNumbers(label: String): List<Int> {
        val out = mutableListOf<Int>()
        val range = Regex("(\\d+)\\s*[-~至]\\s*(\\d+)")
        var rest = label
        range.findAll(label).forEach { m ->
            val a = m.groupValues[1].toIntOrNull() ?: return@forEach
            val b = m.groupValues[2].toIntOrNull() ?: return@forEach
            if (a in 1..20 && b in a..20) out += a..b
            rest = rest.replace(m.value, " ")
        }
        Regex("\\d+").findAll(rest).forEach { m ->
            val n = m.value.toIntOrNull() ?: return@forEach
            if (n in 1..20) out += n
        }
        return out.distinct().sorted()
    }

    /** 节次标签 → 大节；认不出返回 null */
    fun blockOfLabel(label: String): Block? {
        val nums = sectionNumbers(label)
        if (nums.isEmpty()) return null
        return blockOfSection(nums.first())
    }

    /** 一节课的起止时间：取第一个小节开始 ~ 最后一个小节结束 */
    fun spanOfLabel(label: String): Pair<LocalTime, LocalTime>? {
        val nums = sectionNumbers(label)
        if (nums.isEmpty()) return null
        val s = sectionAt(nums.first()) ?: return null
        val e = sectionAt(nums.last()) ?: s
        return s.start to e.end
    }

    /**
     * 「第3-8节」这种跨大节的节次 → 拆成学校真实的大节标签：
     * ["第3-4节", "第5节", "第6-7节"]。旧版按奇数节两两成对存的「第5-6节」「第7-8节」
     * 也能靠这个函数正确落回 5 节 / 6-7 节，不用重新抓课表。
     */
    fun blockLabelsForSpan(label: String): List<String> {
        val nums = sectionNumbers(label)
        if (nums.isEmpty()) return listOf(label)
        val hit = blocksList.filter { b -> b.sections.any { it in nums } }
        if (hit.isEmpty()) return listOf(label)
        return hit.map { b ->
            if (b.sections.size == 1) "第${b.first}节" else "第${b.first}-${b.last}节"
        }
    }

}
