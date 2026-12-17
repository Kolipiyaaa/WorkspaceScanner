package com.workspace.scanner.core

/** A single recognised word with its bounding box (pixels of the OCR bitmap). */
data class OcrWord(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerY: Float get() = (top + bottom) / 2f
}

/** Structured content recovered from a scanned page. */
sealed interface Block {
    data class Paragraph(val text: String, val heading: Boolean = false) : Block
    data class Table(val rows: List<List<String>>) : Block {
        val columnCount: Int get() = rows.maxOfOrNull { it.size } ?: 0
    }
}

data class DocPage(val blocks: List<Block>)

/** [pageLabel] is the localised word for "Page" (used for sheet names and slide titles). */
data class StructuredDoc(
    val title: String,
    val pages: List<DocPage>,
    val pageLabel: String = "Page",
)

enum class ScanFilter { ORIGINAL, MAGIC, GRAYSCALE, BW }

enum class ConvertFormat(val ext: String, val mime: String, val label: String) {
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Word"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel"),
    PPTX("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "PowerPoint"),
    PDF("pdf", "application/pdf", "PDF"),
    TXT("txt", "text/plain", "TXT"),
}
