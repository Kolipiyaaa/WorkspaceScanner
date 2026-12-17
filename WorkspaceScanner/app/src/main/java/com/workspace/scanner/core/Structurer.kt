package com.workspace.scanner.core

import kotlin.math.abs

/**
 * Turns raw OCR words into document structure: headings, paragraphs and tables.
 *
 * Heuristics (all geometric, language independent):
 *  1. Words are grouped into visual rows by vertical position.
 *  2. A row is split into cells wherever the horizontal gap exceeds ~1.2 line heights.
 *  3. Consecutive rows with 2+ cells form a table; columns are the merged x-ranges of their cells.
 *  4. Other rows become paragraphs (wrapped lines are re-joined); unusually tall rows become headings.
 */
object Structurer {

    private class Cell(val text: String, val left: Int, val right: Int) {
        val center: Int get() = (left + right) / 2
    }

    private class Row(val cells: List<Cell>, val top: Int, val bottom: Int) {
        val height: Int get() = bottom - top
        val left: Int get() = cells.first().left
        val right: Int get() = cells.last().right
        val text: String get() = cells.joinToString(" ") { it.text }
    }

    private val LIST_ITEM = Regex("""^([•\-\*–·▪●■]|\d{1,3}[.)]|[a-zA-Z][.)])\s+""")

    fun analyze(words: List<OcrWord>, detectTables: Boolean = true): List<Block> {
        val clean = words.filter { it.text.isNotBlank() && it.height > 0 && it.width > 0 }
        if (clean.isEmpty()) return emptyList()
        val medianH = median(clean.map { it.height })
        val rows = buildRows(clean, medianH)
        // Reference text width comes from single-cell rows only, so wide tables don't distort it.
        val textRows = rows.filter { it.cells.size == 1 }.ifEmpty { rows }
        val pageLeft = textRows.minOf { it.left }
        val pageRight = textRows.maxOf { it.right }

        val blocks = ArrayList<Block>()
        var para: StringBuilder? = null
        var prev: Row? = null
        fun flush() {
            para?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { blocks.add(Block.Paragraph(it)) }
            para = null
        }

        var i = 0
        while (i < rows.size) {
            // Try a table starting here.
            if (detectTables && rows[i].cells.size >= 2) {
                var j = i
                while (j < rows.size && rows[j].cells.size >= 2) j++
                if (j - i >= 2) {
                    val table = buildTable(rows.subList(i, j))
                    if (table != null) {
                        flush(); prev = null
                        blocks.add(table)
                        i = j
                        continue
                    }
                }
            }
            val row = rows[i]
            val text = row.text
            val heading = row.cells.size == 1 && row.height > 1.5 * medianH && text.length <= 120
            if (heading) {
                flush(); blocks.add(Block.Paragraph(text, heading = true)); prev = row
            } else {
                val p = prev
                val startsNew = para == null || p == null ||
                    LIST_ITEM.containsMatchIn(text) ||
                    (row.top - p.bottom) > 0.8 * medianH ||
                    (p.right - pageLeft) < 0.7 * (pageRight - pageLeft) // previous line was short → paragraph ended
                if (startsNew) {
                    flush(); para = StringBuilder(text)
                } else {
                    val sb = para!!
                    if (sb.endsWith("-") && text.firstOrNull()?.isLetter() == true) sb.setLength(sb.length - 1) // de-hyphenate
                    else sb.append(' ')
                    sb.append(text)
                }
                prev = row
            }
            i++
        }
        flush()
        return blocks
    }

    private fun buildRows(words: List<OcrWord>, medianH: Int): List<Row> {
        val sorted = words.sortedBy { it.centerY }
        val groups = ArrayList<MutableList<OcrWord>>()
        var sum = 0f
        for (w in sorted) {
            val g = groups.lastOrNull()
            if (g != null && abs(w.centerY - sum / g.size) <= 0.6f * medianH) {
                g.add(w); sum += w.centerY
            } else {
                groups.add(mutableListOf(w)); sum = w.centerY
            }
        }
        val gap = 1.2 * medianH
        return groups.map { g ->
            val ws = g.sortedBy { it.left }
            val cells = ArrayList<Cell>()
            var cur = ArrayList<OcrWord>()
            fun close() {
                if (cur.isNotEmpty()) cells.add(Cell(cur.joinToString(" ") { it.text }, cur.first().left, cur.maxOf { it.right }))
                cur = ArrayList()
            }
            for (w in ws) {
                if (cur.isNotEmpty() && w.left - cur.maxOf { it.right } > gap) close()
                cur.add(w)
            }
            close()
            Row(cells, g.minOf { it.top }, g.maxOf { it.bottom })
        }.sortedBy { it.top }
    }

    private fun buildTable(rows: List<Row>): Block.Table? {
        // Columns = union of the x-ranges of every cell in the run.
        val spans = rows.flatMap { r -> r.cells.map { it.left to it.right } }.sortedBy { it.first }
        val cols = ArrayList<IntArray>()
        for ((l, r) in spans) {
            val last = cols.lastOrNull()
            if (last != null && l < last[1]) last[1] = maxOf(last[1], r) else cols.add(intArrayOf(l, r))
        }
        if (cols.size < 2) return null
        val table = rows.map { row ->
            val out = Array(cols.size) { StringBuilder() }
            for (c in row.cells) {
                val idx = cols.indexOfFirst { c.center >= it[0] && c.center <= it[1] }.let { if (it < 0) cols.size - 1 else it }
                if (out[idx].isNotEmpty()) out[idx].append(' ')
                out[idx].append(c.text)
            }
            out.map { it.toString() }
        }
        return Block.Table(table)
    }

    private fun median(values: List<Int>): Int {
        val s = values.sorted()
        return s[s.size / 2].coerceAtLeast(1)
    }
}
