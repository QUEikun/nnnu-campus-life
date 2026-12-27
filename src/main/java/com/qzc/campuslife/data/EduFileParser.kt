package com.qzc.campuslife.data

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * 解析「教务系统自己导出的课表文件」：网页(.html/.htm)、Excel(.xlsx，以及伪装成 .xls 的网页表格)、CSV/TSV、
 * 以及老的二进制 .xls（不支持，会提示另存）。
 *
 * 统一做法：先把文件还原成「带合并信息的二维网格」，再套同一套网格 → 课程算法
 * （列头找「星期X」，行首找「第N-M节」，单元格里按行拆 课名 / 周次 / 地点）。
 */
object EduFileParser {

    class ParseException(message: String) : Exception(message)

    data class GridCell(val text: String, val first: Boolean)

    fun parse(fileName: String?, bytes: ByteArray): List<EduCourse> {
        if (bytes.isEmpty()) throw ParseException("文件是空的")
        val grid: List<List<GridCell?>> = when {
            isZip(bytes) -> parseXlsx(bytes)
            isLegacyXls(bytes) -> throw ParseException("这是老的 .xls 二进制格式，请用 Excel 另存为 .xlsx 或 CSV 再导入")
            looksLikeHtml(bytes) -> parseHtml(decode(bytes))
            else -> parseDelimited(decode(bytes))
        }
        val courses = coursesFromGrid(grid)
        if (courses.isEmpty()) throw ParseException("没在这个文件里认出课表，换个导出方式试试")
        return courses
    }

    /* ---------------- 文件类型判断 ---------------- */

    private fun isZip(b: ByteArray) = b.size > 4 && b[0] == 'P'.code.toByte() &&
            b[1] == 'K'.code.toByte() && b[2] == 3.toByte() && b[3] == 4.toByte()

    private fun isLegacyXls(b: ByteArray) = b.size > 8 &&
            b[0] == 0xD0.toByte() && b[1] == 0xCF.toByte() && b[2] == 0x11.toByte() && b[3] == 0xE0.toByte()

    private fun looksLikeHtml(b: ByteArray): Boolean {
        val head = String(b, 0, minOf(b.size, 4096), Charsets.ISO_8859_1).lowercase()
        return head.contains("<table") || head.contains("<html") || head.contains("<td") || head.contains("<tr")
    }

    /** 教务导出的网页常是 GBK/GB2312，UTF-8 解出来满屏乱码时退回 GBK */
    private fun decode(b: ByteArray): String {
        val utf8 = String(b, Charsets.UTF_8)
        val bad = utf8.count { it == '\uFFFD' }
        return if (bad > 0 && bad * 200 > utf8.length) {
            runCatching { String(b, charset("GBK")) }.getOrDefault(utf8)
        } else utf8
    }

    /* ---------------- 网页表格 ---------------- */

    private fun parseHtml(html: String): List<List<GridCell?>> {
        var s = html
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?</style>"), " ")
            .replace(Regex("(?is)<!--.*?-->"), " ")
        val tables = Regex("(?is)<table[^>]*>(.*?)</table>").findAll(s).map { it.groupValues[1] }.toList()
        if (tables.isEmpty()) throw ParseException("网页里没有表格，请确认保存的是课表页面")
        var best: List<List<GridCell?>>? = null
        var bestScore = -1
        tables.forEach { t ->
            val grid = gridFromHtmlTable(t)
            val flat = grid.flatten()
            val score = flat.count { it != null } + (if (flat.any { it?.text?.contains("星期") == true }) 500 else 0)
            if (score > bestScore) {
                bestScore = score
                best = grid
            }
        }
        return best ?: throw ParseException("表格解析失败")
    }

    private fun gridFromHtmlTable(tableHtml: String): List<List<GridCell?>> {
        val grid = mutableListOf<MutableList<GridCell?>>()
        fun ensure(r: Int, c: Int) {
            while (grid.size <= r) grid.add(mutableListOf())
            val row = grid[r]
            while (row.size <= c) row.add(null)
        }

        Regex("(?is)<tr[^>]*>(.*?)</tr>").findAll(tableHtml).forEachIndexed { r, tr ->
            var c = 0
            Regex("(?is)<t[dh]([^>]*)>(.*?)</t[dh]>").findAll(tr.groupValues[1]).forEach { m ->
                val attrs = m.groupValues[1]
                val text = cellText(m.groupValues[2])
                val rs = attr(attrs, "rowspan")
                val cs = attr(attrs, "colspan")
                ensure(r, c)
                while (grid[r].getOrNull(c) != null) c++
                for (rr in 0 until rs) {
                    for (cc in 0 until cs) {
                        ensure(r + rr, c + cc)
                        grid[r + rr][c + cc] = GridCell(text, rr == 0 && cc == 0)
                    }
                }
                c += cs
            }
        }
        return grid
    }

    private fun attr(attrs: String, name: String): Int =
        Regex("(?i)$name\\s*=\\s*[\"']?(\\d+)").find(attrs)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 60) ?: 1

    private fun cellText(raw: String): String {
        var t = raw.replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>"), "\n")
            .replace(Regex("(?is)<[^>]+>"), "")
        t = unescape(t)
        return t.split('\n').map { it.replace('\u00A0', ' ').trim() }
            .filter { it.isNotEmpty() }.joinToString("\n")
    }

    /* ---------------- xlsx ---------------- */

    private fun parseXlsx(bytes: ByteArray): List<List<GridCell?>> {
        var shared = emptyList<String>()
        var sheetXml = ""
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                val name = e.name ?: ""
                if (name == "xl/sharedStrings.xml") {
                    shared = parseSharedStrings(zip.readBytes().toString(Charsets.UTF_8))
                } else if (sheetXml.isEmpty() && name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                    sheetXml = zip.readBytes().toString(Charsets.UTF_8)
                }
                e = zip.nextEntry
            }
        }
        if (sheetXml.isEmpty()) throw ParseException("这个 Excel 里没找到工作表")

        val grid = mutableListOf<MutableList<GridCell?>>()
        fun put(r: Int, c: Int, text: String) {
            if (r < 0 || c < 0) return
            while (grid.size <= r) grid.add(mutableListOf())
            val row = grid[r]
            while (row.size <= c) row.add(null)
            row[c] = GridCell(text, true)
        }

        Regex("(?is)<row[^>]*>(.*?)</row>").findAll(sheetXml).forEach { rowMatch ->
            val rowHtml = rowMatch.groupValues[1]
            val rowNum = Regex("(?i)\\br\\s*=\\s*\"(\\d+)\"").find(rowMatch.value)?.groupValues?.get(1)?.toIntOrNull()
            Regex("(?is)<c\\b([^>]*)>(.*?)</c>").findAll(rowHtml).forEach { cm ->
                val attrs = cm.groupValues[1]
                val inner = cm.groupValues[2]
                val ref = Regex("(?i)\\br\\s*=\\s*\"([A-Z]+\\d+)\"").find(attrs)?.groupValues?.get(1).orEmpty()
                val col = colIndex(ref)
                val r = rowNum?.minus(1) ?: 0
                val type = Regex("(?i)\\bt\\s*=\\s*\"([a-zA-Z]+)\"").find(attrs)?.groupValues?.get(1) ?: ""
                val raw = when {
                    type == "inlineStr" -> Regex("(?is)<t[^>]*>(.*?)</t>").find(inner)?.groupValues?.get(1).orEmpty()
                    type == "s" -> {
                        val idx = Regex("(?is)<v>(.*?)</v>").find(inner)?.groupValues?.get(1)?.toIntOrNull()
                        if (idx != null && idx in shared.indices) shared[idx] else ""
                    }
                    else -> Regex("(?is)<v>(.*?)</v>").find(inner)?.groupValues?.get(1).orEmpty()
                }
                put(r, col, unescape(raw).trim())
            }
        }
        return grid
    }

    private fun parseSharedStrings(xml: String): List<String> =
        Regex("(?is)<si>(.*?)</si>").findAll(xml).map { m ->
            Regex("(?is)<t[^>]*>(.*?)</t>").findAll(m.groupValues[1])
                .map { unescape(it.groupValues[1]) }.joinToString("")
        }.toList()

    private fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch.isLetter()) n = n * 26 + (ch.uppercaseChar() - 'A' + 1) else break
        }
        return n - 1
    }

    /* ---------------- csv / tsv ---------------- */

    private fun parseDelimited(text: String): List<List<GridCell?>> {
        val lines = text.split('\n').map { it.trimEnd('\r') }.filter { it.isNotBlank() }
        if (lines.isEmpty()) throw ParseException("文件里没有内容")
        val delim = if (lines.first().count { it == '\t' } > lines.first().count { it == ',' }) '\t' else ','
        return lines.map { line ->
            splitLine(line, delim).map { GridCell(it.trim(), true) }
        }
    }

    private fun splitLine(line: String, delim: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && quoted && i + 1 < line.length && line[i + 1] == '"' -> {
                    sb.append('"'); i++
                }
                ch == '"' -> quoted = !quoted
                ch == delim && !quoted -> {
                    out.add(sb.toString()); sb.clear()
                }
                else -> sb.append(ch)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    /* ---------------- 网格 → 课程 ---------------- */

    private val dayMap = mapOf(
        '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 7, '天' to 7
    )
    private val sectionRegex = Regex("(第?\\d+\\s*[-~—至]\\s*\\d+\\s*节?)|(第?\\d+\\s*节)")

    private fun coursesFromGrid(grid: List<List<GridCell?>>): List<EduCourse> {
        if (grid.isEmpty()) return emptyList()

        val dayCol = mutableMapOf<Int, Int>()
        for (r in 0 until minOf(4, grid.size)) {
            grid[r].forEachIndexed { c, cell ->
                if (cell?.first == true) {
                    val t = cell.text.replace(Regex("\\s"), "")
                    val m = Regex("星期([一二三四五六日天])").find(t)
                    if (m != null) {
                        val key = m.groupValues[1].firstOrNull()
                        val day = if (key != null) dayMap[key] else null
                        if (day != null) dayCol[c] = day
                    }
                }
            }
        }
        if (dayCol.isEmpty()) return emptyList()

        data class Raw(val title: String, val place: String, val day: Int, val section: String, val weeks: String)

        val raws = mutableListOf<Raw>()
        var lastSection = ""
        for (line in grid) {
            var section = ""
            for (c in line.indices) {
                val cell = line[c]
                if (cell?.first == true && !dayCol.containsKey(c) && section.isEmpty()) {
                    val m = sectionRegex.find(cell.text.replace(Regex("\\s"), ""))
                    if (m != null) section = normalizeSection(m.value)
                }
            }
            if (section.isEmpty()) section = lastSection else lastSection = section
            if (section.isEmpty()) continue

            for ((c, day) in dayCol) {
                val cell = line.getOrNull(c)
                if (cell?.first != true) continue
                val body = cell.text.trim()
                if (body.length < 2) continue
                val (title0, weeks, place) = splitCell(body)
                val title = title0.trim()
                if (title.isEmpty()) continue
                if (title.contains("星期") || title.contains("节次")) continue
                raws += Raw(title, place, day, section, weeks)
            }
        }
        if (raws.isEmpty()) return emptyList()

        val anyWeeks = raws.any { it.weeks.isNotBlank() }
        val defaultWeeks = (1..20).toList()
        return raws.mapNotNull { raw ->
            val weeks = if (raw.weeks.isBlank()) defaultWeeks else EduStore.parseWeeks(raw.weeks)
            if (weeks.isEmpty() && anyWeeks) null
            else EduCourse(
                title = raw.title,
                place = raw.place,
                day = raw.day,
                section = raw.section,
                weeks = (if (weeks.isEmpty()) defaultWeeks else weeks).distinct().sorted()
            )
        }.distinctBy { "${it.title}|${it.day}|${it.section}" }
    }

    /** 单元格 → (课名, 周次原文, 地点)。多行按「课名 / 周次行 / 地点行」拆；单行则按「第N-M周」切 */
    private fun splitCell(body: String): Triple<String, String, String> {
        val lines = body.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size >= 2) {
            var title = ""
            var weeks = ""
            var place = ""
            for (l in lines) {
                when {
                    weeks.isEmpty() && l.contains("周") -> weeks = l
                    title.isEmpty() -> title = l
                    place.isEmpty() -> place = l
                }
            }
            return Triple(title, weeks, place)
        }
        val one = lines.firstOrNull() ?: return Triple("", "", "")
        val m = weeksRegex.find(one) ?: return Triple(one, "", "")
        val before = one.substring(0, m.range.first).trim().trim('，', ',', '、', '：', ':')
        val after = one.substring(m.range.last + 1).trim().trim('，', ',', '、', '：', ':')
        return Triple(before.trimEnd('第', ' ', '\u00A0').ifEmpty { one }, m.value.trim(), after)
    }

    private val weeksRegex = Regex("第?\\s*\\d+(?:\\s*[-~—至,，、]\\s*\\d+)*\\s*周\\s*[（(]?\\s*[单双]?\\s*[)）]?")

    private fun normalizeSection(v: String): String {        val nums = Regex("\\d+").findAll(v).map { it.value }.toList()
        return when {
            nums.size >= 2 -> "第${nums[0]}-${nums[1]}节"
            nums.size == 1 -> "第${nums[0]}节"
            else -> v
        }
    }

    private fun unescape(s: String): String = s
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
        .replace(Regex("&#x([0-9a-fA-F]+);")) { m ->
            m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: ""
        }
        .replace(Regex("&#(\\d+);")) { m ->
            m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: ""
        }
}
