package com.workspace.scanner.core

import java.io.OutputStream
import java.nio.charset.Charset
import java.util.Locale

/** One PDF page: a JPEG image plus (optionally) OCR words for an invisible, searchable text layer. */
class PdfPageImage(
    val jpeg: ByteArray,
    val widthPx: Int,
    val heightPx: Int,
    /** Word boxes in the pixel space of this image. */
    val words: List<OcrWord> = emptyList(),
)

enum class PdfPageSize { A4, FIT }

/**
 * Minimal, dependency-free PDF 1.4 writer. JPEGs are embedded as-is (DCTDecode), so files stay
 * small, and nothing is ever stamped on the page: no watermark, no footer, no metadata beyond the title.
 */
object PdfWriter {
    private const val A4_W = 595.28
    private const val A4_H = 841.89
    private val WIN_ANSI: Charset = Charset.forName("windows-1252")

    private class Counting(private val o: OutputStream) : OutputStream() {
        var count = 0L
        override fun write(b: Int) { o.write(b); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { o.write(b, off, len); count += len }
        fun ascii(s: String) = write(s.toByteArray(Charsets.ISO_8859_1))
    }

    fun write(out: OutputStream, pages: List<PdfPageImage>, pageSize: PdfPageSize = PdfPageSize.A4, title: String? = null) {
        require(pages.isNotEmpty()) { "A PDF needs at least one page" }
        val c = Counting(out)
        val offsets = ArrayList<Long>()
        fun begin(num: Int) {
            check(offsets.size == num - 1) { "objects must be written in order" }
            offsets.add(c.count)
            c.ascii("$num 0 obj\n")
        }

        c.ascii("%PDF-1.4\n")
        c.write(byteArrayOf(0x25, 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), 0x0A))

        val n = pages.size
        // 1 Catalog, 2 Pages, 3 Font, 4 Info, then (page, contents, image) triples from 5.
        begin(1); c.ascii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        begin(2)
        c.ascii("<< /Type /Pages /Count $n /Kids [" + (0 until n).joinToString(" ") { "${5 + 3 * it} 0 R" } + "] >>\nendobj\n")
        begin(3); c.ascii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n")
        begin(4)
        c.ascii("<< /Producer " + pdfText("Workspace Scanner") + (if (title.isNullOrBlank()) "" else " /Title " + pdfText(title)) + " >>\nendobj\n")

        pages.forEachIndexed { i, p ->
            val pageObj = 5 + 3 * i
            val w = p.widthPx.toDouble()
            val h = p.heightPx.toDouble()
            val pageW: Double; val pageH: Double
            if (pageSize == PdfPageSize.A4) {
                val landscape = w > h
                pageW = if (landscape) A4_H else A4_W
                pageH = if (landscape) A4_W else A4_H
            } else {
                pageW = A4_W
                pageH = A4_W * h / w
            }
            val s = minOf(pageW / w, pageH / h)
            val dw = w * s
            val dh = h * s
            val ox = (pageW - dw) / 2
            val oy = (pageH - dh) / 2

            val content = StringBuilder()
            content.append("q\n${f(dw)} 0 0 ${f(dh)} ${f(ox)} ${f(oy)} cm\n/Im0 Do\nQ\n")
            if (p.words.isNotEmpty()) {
                content.append("BT\n3 Tr\n") // render mode 3 = invisible
                for (word in p.words) {
                    val text = word.text.trim()
                    if (text.isEmpty() || word.height <= 0 || word.width <= 0) continue
                    val fs = (word.height * s * 0.8).coerceAtLeast(1.0)
                    val estWidth = text.length * 0.5 * fs
                    val tz = (word.width * s / estWidth * 100).coerceIn(10.0, 400.0)
                    val x = ox + word.left * s
                    val y = oy + (p.heightPx - word.bottom) * s + word.height * s * 0.2
                    content.append("/F1 ${f(fs)} Tf ${f(tz)} Tz 1 0 0 1 ${f(x)} ${f(y)} Tm ${pdfWinAnsi(text)} Tj\n")
                }
                content.append("ET\n")
            }
            val contentBytes = content.toString().toByteArray(Charsets.ISO_8859_1)

            begin(pageObj)
            c.ascii(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${f(pageW)} ${f(pageH)}] " +
                    "/Resources << /XObject << /Im0 ${pageObj + 2} 0 R >> /Font << /F1 3 0 R >> >> " +
                    "/Contents ${pageObj + 1} 0 R >>\nendobj\n",
            )
            begin(pageObj + 1)
            c.ascii("<< /Length ${contentBytes.size} >>\nstream\n")
            c.write(contentBytes)
            c.ascii("\nendstream\nendobj\n")
            begin(pageObj + 2)
            c.ascii(
                "<< /Type /XObject /Subtype /Image /Width ${p.widthPx} /Height ${p.heightPx} " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${p.jpeg.size} >>\nstream\n",
            )
            c.write(p.jpeg)
            c.ascii("\nendstream\nendobj\n")
        }

        val xrefPos = c.count
        val total = offsets.size + 1
        val xref = StringBuilder("xref\n0 $total\n0000000000 65535 f \n")
        for (off in offsets) xref.append(String.format(Locale.ROOT, "%010d 00000 n \n", off))
        c.ascii(xref.toString())
        c.ascii("trailer\n<< /Size $total /Root 1 0 R /Info 4 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        c.flush()
    }

    private fun f(d: Double): String = String.format(Locale.ROOT, "%.3f", d)

    /** Latin text in a WinAnsi literal string with octal escapes (unmappable characters become '?'). */
    private fun pdfWinAnsi(s: String): String {
        val sb = StringBuilder("(")
        for (b in s.toByteArray(WIN_ANSI)) {
            val v = b.toInt() and 0xFF
            when {
                v == '('.code || v == ')'.code || v == '\\'.code -> sb.append('\\').append(v.toChar())
                v < 0x20 || v > 0x7E -> sb.append('\\').append(String.format(Locale.ROOT, "%03o", v))
                else -> sb.append(v.toChar())
            }
        }
        return sb.append(')').toString()
    }

    /** Unicode text string as UTF-16BE hex (for Info dictionary values). */
    private fun pdfText(s: String): String {
        val sb = StringBuilder("<FEFF")
        for (ch in s) sb.append(String.format(Locale.ROOT, "%04X", ch.code))
        return sb.append('>').toString()
    }
}
