package com.workspace.scanner.core

import java.io.Closeable
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/*
 * Dependency-free writers for the Office Open XML formats. An .docx/.xlsx/.pptx file is just a ZIP of
 * XML parts, so no Apache POI (which is heavy and not Android friendly) is needed.
 */

internal const val XML_DECL = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + "\n"
private const val REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
private const val DOC_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

internal class Zip(out: OutputStream) : Closeable {
    private val z = ZipOutputStream(out)
    fun put(name: String, content: String) = put(name, content.toByteArray(Charsets.UTF_8))
    fun put(name: String, bytes: ByteArray) {
        z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry()
    }
    override fun close() = z.close()
}

/** Escapes text for XML and drops characters XML 1.0 cannot represent (OCR output can contain them). */
internal fun xmlEsc(s: String): String {
    val sb = StringBuilder(s.length + 8)
    var i = 0
    while (i < s.length) {
        val cp = s.codePointAt(i)
        i += Character.charCount(cp)
        val valid = cp == 9 || cp == 10 || cp == 13 || cp in 0x20..0xD7FF || cp in 0xE000..0xFFFD || cp in 0x10000..0x10FFFF
        if (!valid) continue
        when (cp) {
            '&'.code -> sb.append("&amp;")
            '<'.code -> sb.append("&lt;")
            '>'.code -> sb.append("&gt;")
            '"'.code -> sb.append("&quot;")
            else -> sb.appendCodePoint(cp)
        }
    }
    return sb.toString()
}

/** Plain-text rendering used by the TXT export. */
fun StructuredDoc.toPlainText(): String = pages.joinToString("\n\n") { page ->
    page.blocks.joinToString("\n\n") { b ->
        when (b) {
            is Block.Paragraph -> b.text
            is Block.Table -> b.rows.joinToString("\n") { it.joinToString("\t") }
        }
    }
}.trim() + "\n"

// ───────────────────────────── DOCX ─────────────────────────────

object DocxWriter {
    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val TEXT_WIDTH = 9638 // A4 minus 2 cm margins, in twips

    fun write(out: OutputStream, doc: StructuredDoc) {
        Zip(out).use { z ->
            z.put(
                "[Content_Types].xml",
                XML_DECL + """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                    """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                    """<Default Extension="xml" ContentType="application/xml"/>""" +
                    """<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""" +
                    """<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""" +
                    "</Types>",
            )
            z.put(
                "_rels/.rels",
                XML_DECL + """<Relationships xmlns="$REL_NS"><Relationship Id="rId1" Type="$DOC_REL/officeDocument" Target="word/document.xml"/></Relationships>""",
            )
            z.put(
                "word/_rels/document.xml.rels",
                XML_DECL + """<Relationships xmlns="$REL_NS"><Relationship Id="rId1" Type="$DOC_REL/styles" Target="styles.xml"/></Relationships>""",
            )
            z.put("word/styles.xml", STYLES)
            z.put("word/document.xml", documentXml(doc))
        }
    }

    private fun runs(text: String): String =
        text.split('\n').joinToString("<w:br/>") { """<w:r><w:t xml:space="preserve">${xmlEsc(it.trimEnd('\r'))}</w:t></w:r>""" }

    private fun documentXml(doc: StructuredDoc): String {
        val sb = StringBuilder(XML_DECL)
        sb.append("""<w:document xmlns:w="$W"><w:body>""")
        var wrote = false
        doc.pages.forEachIndexed { idx, page ->
            if (idx > 0) sb.append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
            for (b in page.blocks) {
                wrote = true
                when (b) {
                    is Block.Paragraph -> {
                        sb.append("<w:p>")
                        if (b.heading) sb.append("""<w:pPr><w:pStyle w:val="Heading1"/></w:pPr>""")
                        sb.append(runs(b.text)).append("</w:p>")
                    }
                    is Block.Table -> table(sb, b)
                }
            }
        }
        if (!wrote) sb.append("<w:p/>")
        sb.append("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr>""")
        sb.append("</w:body></w:document>")
        return sb.toString()
    }

    private fun table(sb: StringBuilder, t: Block.Table) {
        val cols = t.columnCount.coerceAtLeast(1)
        val colW = TEXT_WIDTH / cols
        sb.append("""<w:tbl><w:tblPr><w:tblStyle w:val="TableGrid"/><w:tblW w:w="$TEXT_WIDTH" w:type="dxa"/><w:tblLayout w:type="fixed"/></w:tblPr><w:tblGrid>""")
        repeat(cols) { sb.append("""<w:gridCol w:w="$colW"/>""") }
        sb.append("</w:tblGrid>")
        for (row in t.rows) {
            sb.append("<w:tr>")
            for (c in 0 until cols) {
                val text = row.getOrElse(c) { "" }
                sb.append("""<w:tc><w:tcPr><w:tcW w:w="$colW" w:type="dxa"/></w:tcPr><w:p><w:pPr><w:spacing w:after="0"/></w:pPr>${runs(text)}</w:p></w:tc>""")
            }
            sb.append("</w:tr>")
        }
        sb.append("</w:tbl><w:p/>") // Word requires a paragraph after a table
    }

    private val STYLES = XML_DECL + """<w:styles xmlns:w="$W">""" +
        """<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:eastAsia="Calibri" w:cs="Calibri"/><w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr></w:rPrDefault>""" +
        """<w:pPrDefault><w:pPr><w:spacing w:after="120" w:line="276" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>""" +
        """<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>""" +
        """<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/>""" +
        """<w:pPr><w:keepNext/><w:spacing w:before="240" w:after="120"/><w:outlineLvl w:val="0"/></w:pPr><w:rPr><w:b/><w:sz w:val="32"/><w:szCs w:val="32"/></w:rPr></w:style>""" +
        """<w:style w:type="table" w:default="1" w:styleId="TableNormal"><w:name w:val="Normal Table"/><w:uiPriority w:val="99"/><w:semiHidden/>""" +
        """<w:tblPr><w:tblInd w:w="0" w:type="dxa"/><w:tblCellMar><w:top w:w="0" w:type="dxa"/><w:left w:w="108" w:type="dxa"/><w:bottom w:w="0" w:type="dxa"/><w:right w:w="108" w:type="dxa"/></w:tblCellMar></w:tblPr></w:style>""" +
        """<w:style w:type="table" w:styleId="TableGrid"><w:name w:val="Table Grid"/><w:basedOn w:val="TableNormal"/><w:tblPr><w:tblBorders>""" +
        """<w:top w:val="single" w:sz="4" w:space="0" w:color="auto"/><w:left w:val="single" w:sz="4" w:space="0" w:color="auto"/>""" +
        """<w:bottom w:val="single" w:sz="4" w:space="0" w:color="auto"/><w:right w:val="single" w:sz="4" w:space="0" w:color="auto"/>""" +
        """<w:insideH w:val="single" w:sz="4" w:space="0" w:color="auto"/><w:insideV w:val="single" w:sz="4" w:space="0" w:color="auto"/>""" +
        """</w:tblBorders></w:tblPr></w:style></w:styles>"""
}

// ───────────────────────────── XLSX ─────────────────────────────

object XlsxWriter {
    private const val NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private val NUMBER = Regex("""-?(0|[1-9]\d{0,14})(\.\d+)?""")
    private val BAD_SHEET_CHARS = Regex("""[\[\]:*?/\\]""")

    /** One worksheet per page. Tables fill real cells; other text goes one paragraph per row in column A. */
    fun write(out: OutputStream, doc: StructuredDoc) {
        val pages = doc.pages.ifEmpty { listOf(DocPage(emptyList())) }
        val names = pages.indices.map { sheetName(doc.pageLabel, it + 1) }
        Zip(out).use { z ->
            z.put(
                "[Content_Types].xml",
                XML_DECL + """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                    """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                    """<Default Extension="xml" ContentType="application/xml"/>""" +
                    """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                    """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                    pages.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" } +
                    "</Types>",
            )
            z.put("_rels/.rels", XML_DECL + """<Relationships xmlns="$REL_NS"><Relationship Id="rId1" Type="$DOC_REL/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            z.put(
                "xl/workbook.xml",
                XML_DECL + """<workbook xmlns="$NS" xmlns:r="$DOC_REL"><sheets>""" +
                    names.mapIndexed { i, n -> """<sheet name="${xmlEsc(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") +
                    "</sheets></workbook>",
            )
            z.put(
                "xl/_rels/workbook.xml.rels",
                XML_DECL + """<Relationships xmlns="$REL_NS">""" +
                    pages.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="$DOC_REL/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
                    """<Relationship Id="rId${pages.size + 1}" Type="$DOC_REL/styles" Target="styles.xml"/></Relationships>""",
            )
            z.put("xl/styles.xml", STYLES)
            pages.forEachIndexed { i, p -> z.put("xl/worksheets/sheet${i + 1}.xml", sheetXml(p)) }
        }
    }

    private fun sheetName(label: String, n: Int): String =
        "${label.replace(BAD_SHEET_CHARS, " ").trim().ifEmpty { "Page" }} $n".take(31)

    internal fun colName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) { val r = (n - 1) % 26; sb.append('A' + r); n = (n - 1) / 26 }
        return sb.reverse().toString()
    }

    private class Row(val cells: List<String>, val bold: Boolean)

    private fun sheetXml(page: DocPage): String {
        val rows = ArrayList<Row?>() // null = blank spacer row
        for (b in page.blocks) {
            if (rows.isNotEmpty()) rows.add(null)
            when (b) {
                is Block.Paragraph -> rows.add(Row(listOf(b.text), b.heading))
                is Block.Table -> b.rows.forEach { rows.add(Row(it, false)) }
            }
        }
        val widths = IntArray(rows.maxOfOrNull { it?.cells?.size ?: 0 }?.coerceAtLeast(1) ?: 1)
        for (r in rows) r?.cells?.forEachIndexed { c, t ->
            // Long single-cell paragraphs must not stretch column A.
            val len = if (r.cells.size == 1) minOf(t.length, 60) else t.length
            widths[c] = maxOf(widths[c], len)
        }
        val sb = StringBuilder(XML_DECL)
        sb.append("""<worksheet xmlns="$NS">""")
        sb.append("<cols>")
        widths.forEachIndexed { i, w -> sb.append("""<col min="${i + 1}" max="${i + 1}" width="${(w + 2).coerceIn(8, 60)}" customWidth="1"/>""") }
        sb.append("</cols><sheetData>")
        rows.forEachIndexed { ri, row ->
            if (row == null) return@forEachIndexed
            sb.append("""<row r="${ri + 1}">""")
            row.cells.forEachIndexed { ci, raw ->
                val text = raw.trim().take(32000)
                if (text.isEmpty()) return@forEachIndexed
                val ref = colName(ci) + (ri + 1)
                val style = if (row.bold) """ s="1"""" else ""
                if (NUMBER.matches(text)) sb.append("""<c r="$ref"$style><v>$text</v></c>""")
                else sb.append("""<c r="$ref"$style t="inlineStr"><is><t xml:space="preserve">${xmlEsc(text)}</t></is></c>""")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private val STYLES = XML_DECL + """<styleSheet xmlns="$NS">""" +
        """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
        """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
        """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
        """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
        """<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/></cellXfs>""" +
        """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}

// ───────────────────────────── PPTX ─────────────────────────────

object PptxWriter {
    private const val A = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private const val P = "http://schemas.openxmlformats.org/presentationml/2006/main"
    private const val R = DOC_REL
    private const val MAX_ITEMS = 7
    private const val MAX_CHARS = 900

    private class Slide(val title: String, val body: List<String>)

    /** One slide per page (long pages continue on extra slides). A leading heading becomes the slide title. */
    fun write(out: OutputStream, doc: StructuredDoc) {
        val slides = buildSlides(doc)
        Zip(out).use { z ->
            z.put(
                "[Content_Types].xml",
                XML_DECL + """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                    """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                    """<Default Extension="xml" ContentType="application/xml"/>""" +
                    """<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""" +
                    """<Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>""" +
                    """<Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""" +
                    """<Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>""" +
                    slides.indices.joinToString("") { """<Override PartName="/ppt/slides/slide${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""" } +
                    "</Types>",
            )
            z.put("_rels/.rels", XML_DECL + """<Relationships xmlns="$REL_NS"><Relationship Id="rId1" Type="$R/officeDocument" Target="ppt/presentation.xml"/></Relationships>""")
            z.put(
                "ppt/presentation.xml",
                XML_DECL + """<p:presentation xmlns:a="$A" xmlns:r="$R" xmlns:p="$P">""" +
                    """<p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst><p:sldIdLst>""" +
                    slides.indices.joinToString("") { """<p:sldId id="${256 + it}" r:id="rId${it + 2}"/>""" } +
                    """</p:sldIdLst><p:sldSz cx="12192000" cy="6858000"/><p:notesSz cx="6858000" cy="9144000"/></p:presentation>""",
            )
            z.put(
                "ppt/_rels/presentation.xml.rels",
                XML_DECL + """<Relationships xmlns="$REL_NS"><Relationship Id="rId1" Type="$R/slideMaster" Target="slideMasters/slideMaster1.xml"/>""" +
                    slides.indices.joinToString("") { """<Relationship Id="rId${it + 2}" Type="$R/slide" Target="slides/slide${it + 1}.xml"/>""" } +
                    "</Relationships>",
            )
            z.put("ppt/slideMasters/slideMaster1.xml", MASTER)
            z.put(
                "ppt/slideMasters/_rels/slideMaster1.xml.rels",
                XML_DECL + """<Relationships xmlns="$REL_NS"><Relationship Id="rId1" Type="$R/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>""" +
                    """<Relationship Id="rId2" Type="$R/theme" Target="../theme/theme1.xml"/></Relationships>""",
            )
            z.put("ppt/slideLayouts/slideLayout1.xml", LAYOUT)
            z.put(
                "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
                XML_DECL + """<Relationships xmlns="$REL_NS"><Relationship Id="rId1" Type="$R/slideMaster" Target="../slideMasters/slideMaster1.xml"/></Relationships>""",
            )
            z.put("ppt/theme/theme1.xml", THEME)
            slides.forEachIndexed { i, s ->
                z.put("ppt/slides/slide${i + 1}.xml", slideXml(s))
                z.put(
                    "ppt/slides/_rels/slide${i + 1}.xml.rels",
                    XML_DECL + """<Relationships xmlns="$REL_NS"><Relationship Id="rId1" Type="$R/slideLayout" Target="../slideLayouts/slideLayout1.xml"/></Relationships>""",
                )
            }
        }
    }

    private fun buildSlides(doc: StructuredDoc): List<Slide> {
        val out = ArrayList<Slide>()
        for ((idx, page) in doc.pages.withIndex()) {
            var title = "${doc.pageLabel} ${idx + 1}"
            var blocks = page.blocks
            val first = blocks.firstOrNull()
            if (first is Block.Paragraph && first.heading && first.text.isNotBlank()) {
                title = first.text.lineSequence().first().take(120)
                blocks = blocks.drop(1)
            }
            val items = blocks.flatMap { b ->
                when (b) {
                    is Block.Paragraph -> listOf(b.text)
                    is Block.Table -> b.rows.map { r -> r.joinToString(" | ") }
                }
            }.map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }

            if (items.isEmpty()) { out.add(Slide(title, emptyList())); continue }
            var chunk = ArrayList<String>()
            var chars = 0
            var part = 1
            for (item in items) {
                if (chunk.isNotEmpty() && (chunk.size >= MAX_ITEMS || chars + item.length > MAX_CHARS)) {
                    out.add(Slide(if (part == 1) title else "$title ($part)", chunk)); part++
                    chunk = ArrayList(); chars = 0
                }
                chunk.add(item); chars += item.length
            }
            if (chunk.isNotEmpty()) out.add(Slide(if (part == 1) title else "$title ($part)", chunk))
        }
        if (out.isEmpty()) out.add(Slide(doc.title, emptyList()))
        return out
    }

    private const val GROUP_PROPS = """<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>"""

    private fun slideXml(s: Slide): String {
        val total = s.body.sumOf { it.length }
        val size = when { total <= 350 -> 2400; total <= 600 -> 2000; else -> 1600 }
        val sb = StringBuilder(XML_DECL)
        sb.append("""<p:sld xmlns:a="$A" xmlns:r="$R" xmlns:p="$P"><p:cSld><p:spTree>$GROUP_PROPS""")
        sb.append("""<p:sp><p:nvSpPr><p:cNvPr id="2" name="Title 1"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr><p:spPr/>""")
        sb.append("""<p:txBody><a:bodyPr><a:normAutofit/></a:bodyPr><a:lstStyle/><a:p><a:r><a:rPr lang="en-US" sz="3200" dirty="0"/><a:t>${xmlEsc(s.title)}</a:t></a:r></a:p></p:txBody></p:sp>""")
        if (s.body.isNotEmpty()) {
            sb.append("""<p:sp><p:nvSpPr><p:cNvPr id="3" name="Content 2"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr><p:ph idx="1"/></p:nvPr></p:nvSpPr><p:spPr/>""")
            sb.append("""<p:txBody><a:bodyPr><a:normAutofit/></a:bodyPr><a:lstStyle/>""")
            for (line in s.body) sb.append("""<a:p><a:r><a:rPr lang="en-US" sz="$size" dirty="0"/><a:t>${xmlEsc(line)}</a:t></a:r></a:p>""")
            sb.append("</p:txBody></p:sp>")
        }
        sb.append("""</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>""")
        return sb.toString()
    }

    private fun placeholder(id: Int, name: String, ph: String, x: Int, y: Int, cx: Int, cy: Int, sample: String): String =
        """<p:sp><p:nvSpPr><p:cNvPr id="$id" name="$name"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr>$ph</p:nvPr></p:nvSpPr>""" +
            """<p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>""" +
            """<p:txBody><a:bodyPr vert="horz" lIns="91440" tIns="45720" rIns="91440" bIns="45720" rtlCol="0" anchor="${if (ph.contains("title")) "ctr" else "t"}"><a:normAutofit/></a:bodyPr><a:lstStyle/>""" +
            """<a:p><a:r><a:rPr lang="en-US"/><a:t>$sample</a:t></a:r></a:p></p:txBody></p:sp>"""

    private val MASTER = XML_DECL + """<p:sldMaster xmlns:a="$A" xmlns:r="$R" xmlns:p="$P"><p:cSld>""" +
        """<p:bg><p:bgRef idx="1001"><a:schemeClr val="bg1"/></p:bgRef></p:bg><p:spTree>$GROUP_PROPS""" +
        placeholder(2, "Title Placeholder 1", """<p:ph type="title"/>""", 838200, 365125, 10515600, 1325563, "Click to edit Master title style") +
        placeholder(3, "Text Placeholder 2", """<p:ph type="body" idx="1"/>""", 838200, 1825625, 10515600, 4351338, "Click to edit Master text styles") +
        """</p:spTree></p:cSld>""" +
        """<p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>""" +
        """<p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>""" +
        """<p:txStyles><p:titleStyle><a:lvl1pPr algn="l" defTabSz="914400" rtl="0" eaLnBrk="1" latinLnBrk="0" hangingPunct="1"><a:lnSpc><a:spcPct val="90000"/></a:lnSpc><a:spcBef><a:spcPct val="0"/></a:spcBef><a:buNone/>""" +
        """<a:defRPr sz="4000" kern="1200"><a:solidFill><a:schemeClr val="tx1"/></a:solidFill><a:latin typeface="+mj-lt"/><a:ea typeface="+mj-ea"/><a:cs typeface="+mj-cs"/></a:defRPr></a:lvl1pPr></p:titleStyle>""" +
        """<p:bodyStyle><a:lvl1pPr marL="228600" indent="-228600" algn="l" defTabSz="914400" rtl="0" eaLnBrk="1" latinLnBrk="0" hangingPunct="1"><a:lnSpc><a:spcPct val="90000"/></a:lnSpc><a:spcBef><a:spcPts val="1000"/></a:spcBef>""" +
        """<a:buFont typeface="Arial" panose="020B0604020202020204" pitchFamily="34" charset="0"/><a:buChar char="&#8226;"/>""" +
        """<a:defRPr sz="2800" kern="1200"><a:solidFill><a:schemeClr val="tx1"/></a:solidFill><a:latin typeface="+mn-lt"/><a:ea typeface="+mn-ea"/><a:cs typeface="+mn-cs"/></a:defRPr></a:lvl1pPr></p:bodyStyle>""" +
        """<p:otherStyle><a:defPPr><a:defRPr lang="en-US"/></a:defPPr></p:otherStyle></p:txStyles></p:sldMaster>"""

    private val LAYOUT = XML_DECL + """<p:sldLayout xmlns:a="$A" xmlns:r="$R" xmlns:p="$P" type="obj" preserve="1"><p:cSld name="Title and Content"><p:spTree>$GROUP_PROPS""" +
        """<p:sp><p:nvSpPr><p:cNvPr id="2" name="Title 1"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr><p:spPr/>""" +
        """<p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US"/><a:t>Click to edit Master title style</a:t></a:r></a:p></p:txBody></p:sp>""" +
        """<p:sp><p:nvSpPr><p:cNvPr id="3" name="Content Placeholder 2"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr><p:ph idx="1"/></p:nvPr></p:nvSpPr><p:spPr/>""" +
        """<p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:pPr lvl="0"/><a:r><a:rPr lang="en-US"/><a:t>Click to edit Master text styles</a:t></a:r></a:p></p:txBody></p:sp>""" +
        """</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>"""

    private fun fills() = """<a:solidFill><a:schemeClr val="phClr"/></a:solidFill>""".repeat(3)
    private fun lines() = listOf(6350, 12700, 19050).joinToString("") {
        """<a:ln w="$it" cap="flat" cmpd="sng" algn="ctr"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/><a:miter lim="800000"/></a:ln>"""
    }

    private val THEME = XML_DECL + """<a:theme xmlns:a="$A" name="Office Theme"><a:themeElements>""" +
        """<a:clrScheme name="Office"><a:dk1><a:sysClr val="windowText" lastClr="000000"/></a:dk1><a:lt1><a:sysClr val="window" lastClr="FFFFFF"/></a:lt1>""" +
        """<a:dk2><a:srgbClr val="44546A"/></a:dk2><a:lt2><a:srgbClr val="E7E6E6"/></a:lt2><a:accent1><a:srgbClr val="4472C4"/></a:accent1><a:accent2><a:srgbClr val="ED7D31"/></a:accent2>""" +
        """<a:accent3><a:srgbClr val="A5A5A5"/></a:accent3><a:accent4><a:srgbClr val="FFC000"/></a:accent4><a:accent5><a:srgbClr val="5B9BD5"/></a:accent5><a:accent6><a:srgbClr val="70AD47"/></a:accent6>""" +
        """<a:hlink><a:srgbClr val="0563C1"/></a:hlink><a:folHlink><a:srgbClr val="954F72"/></a:folHlink></a:clrScheme>""" +
        """<a:fontScheme name="Office"><a:majorFont><a:latin typeface="Calibri Light"/><a:ea typeface=""/><a:cs typeface=""/></a:majorFont><a:minorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface=""/></a:minorFont></a:fontScheme>""" +
        """<a:fmtScheme name="Office"><a:fillStyleLst>${fills()}</a:fillStyleLst><a:lnStyleLst>${lines()}</a:lnStyleLst>""" +
        """<a:effectStyleLst>${"<a:effectStyle><a:effectLst/></a:effectStyle>".repeat(3)}</a:effectStyleLst><a:bgFillStyleLst>${fills()}</a:bgFillStyleLst></a:fmtScheme>""" +
        """</a:themeElements></a:theme>"""
}
