package com.workspace.scanner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream

class CoreTest {
    private val day = LocalDate.of(2026, 12, 16)

    @Test fun firstFolderIsPlainDate() = assertEquals("2026-12-16", FolderNamer.nextFolderName(day, emptyList()))

    @Test fun suffixesIncrementOnSameDate() {
        assertEquals("2026-12-16_01", FolderNamer.nextFolderName(day, listOf("2026-12-16")))
        assertEquals("2026-12-16_02", FolderNamer.nextFolderName(day, listOf("2026-12-16", "2026-12-16_01")))
    }

    @Test fun fileNamesAreUniqueAndSanitised() {
        assertEquals("Scan_1_01.pdf", FolderNamer.uniqueFileName("Scan_1", "pdf", listOf("scan_1.PDF")))
        assertEquals("a_b_c_", FolderNamer.sanitize("a/b:c*"))
        assertEquals("untitled", FolderNamer.sanitize(".."))
    }

    @Test fun structurerFindsHeadingAndTable() {
        fun w(t: String, x: Int, y: Int, h: Int = 20) = OcrWord(t, x, y, x + t.length * (h / 2), y + h)
        val words = listOf(w("Title", 100, 40, 44)) +
            listOf("Item", "Qty").mapIndexed { i, t -> w(t, 100 + i * 220, 300) } +
            listOf("Pen", "3").mapIndexed { i, t -> w(t, 100 + i * 220, 340) }
        val blocks = Structurer.analyze(words)
        assertTrue((blocks[0] as Block.Paragraph).heading)
        assertEquals(listOf(listOf("Item", "Qty"), listOf("Pen", "3")), (blocks[1] as Block.Table).rows)
    }

    @Test fun officeFilesAreZipsWithExpectedParts() {
        val doc = StructuredDoc("t", listOf(DocPage(listOf(Block.Paragraph("Hi & <bye>")))))
        fun names(write: (ByteArrayOutputStream) -> Unit): Set<String> {
            val out = ByteArrayOutputStream().also(write)
            val z = ZipInputStream(out.toByteArray().inputStream())
            return generateSequence { z.nextEntry }.map { it.name }.toSet()
        }
        assertTrue("word/document.xml" in names { DocxWriter.write(it, doc) })
        assertTrue("xl/worksheets/sheet1.xml" in names { XlsxWriter.write(it, doc) })
        assertTrue("ppt/slides/slide1.xml" in names { PptxWriter.write(it, doc) })
    }

    @Test fun pdfStartsAndEndsCorrectly() {
        val out = ByteArrayOutputStream()
        PdfWriter.write(out, listOf(PdfPageImage(byteArrayOf(1, 2, 3), 10, 20)))
        val text = out.toString(Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-1.4"))
        assertTrue(text.trimEnd().endsWith("%%EOF"))
    }
}
