package com.workspace.scanner.ui.viewmodel

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.workspace.scanner.WorkspaceApp
import com.workspace.scanner.core.Block
import com.workspace.scanner.core.ConvertFormat
import com.workspace.scanner.core.DocPage
import com.workspace.scanner.core.DocxWriter
import com.workspace.scanner.core.OcrWord
import com.workspace.scanner.core.PdfPageImage
import com.workspace.scanner.core.PdfWriter
import com.workspace.scanner.core.PptxWriter
import com.workspace.scanner.core.StructuredDoc
import com.workspace.scanner.core.Structurer
import com.workspace.scanner.core.XlsxWriter
import com.workspace.scanner.core.toPlainText
import com.workspace.scanner.imaging.ImageUtil
import com.workspace.scanner.ocr.OcrEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val OCR_SIDE = 2200

/** OCR + structuring + editing + saving for the "Image to Office" flow. Scoped to the convert screen. */
class ConvertViewModel(app: Application) : AndroidViewModel(app) {
    private val workspace = app as WorkspaceApp

    var running by mutableStateOf(false)
        private set
    var progressPage by mutableIntStateOf(0)
        private set
    var progressTotal by mutableIntStateOf(0)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var detectTables by mutableStateOf(true)
        private set
    var format by mutableStateOf(ConvertFormat.DOCX)

    /** Editable result, one entry per page. */
    var pages by mutableStateOf<List<DocPage>>(emptyList())
        private set

    private var words: List<List<OcrWord>> = emptyList()
    private var started = false

    fun run(items: List<PageItem>, session: SessionViewModel) {
        if (started) return
        started = true
        running = true
        progressTotal = items.size
        viewModelScope.launch {
            try {
                val collected = ArrayList<List<OcrWord>>()
                for ((i, page) in items.withIndex()) {
                    progressPage = i + 1
                    val bmp = session.renderForExport(page, OCR_SIDE)
                    collected.add(if (bmp == null) emptyList() else OcrEngine.recognize(bmp).also { bmp.recycle() })
                }
                words = collected
                pages = collected.map { DocPage(Structurer.analyze(it, detectTables)) }
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                running = false
            }
        }
    }

    /** Re-runs table detection from the cached OCR words (discards manual edits). */
    fun setDetectTables(value: Boolean) {
        detectTables = value
        pages = words.map { DocPage(Structurer.analyze(it, value)) }
    }

    private fun mutateBlocks(page: Int, change: (MutableList<Block>) -> Unit) {
        pages = pages.mapIndexed { i, p ->
            if (i != page) p else DocPage(p.blocks.toMutableList().also(change))
        }
    }

    fun updateParagraph(page: Int, block: Int, text: String) = mutateBlocks(page) {
        val b = it[block]
        if (b is Block.Paragraph) it[block] = b.copy(text = text)
    }

    fun updateCell(page: Int, block: Int, row: Int, col: Int, text: String) = mutateBlocks(page) {
        val b = it[block]
        if (b is Block.Table) {
            val rows = b.rows.map { r -> r.toMutableList() }
            while (rows[row].size <= col) rows[row].add("")
            rows[row][col] = text
            it[block] = Block.Table(rows)
        }
    }

    fun deleteBlock(page: Int, block: Int) = mutateBlocks(page) { it.removeAt(block) }

    /** Writes the current (edited) result in the chosen [format] into [folder]. */
    suspend fun save(
        format: ConvertFormat,
        folder: String,
        base: String,
        pageLabel: String,
        session: SessionViewModel,
        sourcePages: List<PageItem>,
    ): File = withContext(Dispatchers.Default) {
        val repo = workspace.repository
        val dir = repo.createFolder(folder)
        val file = repo.newFile(dir, base, format.ext)
        val doc = StructuredDoc(base, pages, pageLabel)
        try {
            when (format) {
                ConvertFormat.DOCX -> file.outputStream().buffered().use { DocxWriter.write(it, doc) }
                ConvertFormat.XLSX -> file.outputStream().buffered().use { XlsxWriter.write(it, doc) }
                ConvertFormat.PPTX -> file.outputStream().buffered().use { PptxWriter.write(it, doc) }
                ConvertFormat.TXT -> file.writeText(doc.toPlainText())
                ConvertFormat.PDF -> {
                    // Scanned page image + the OCR words as an invisible text layer (searchable PDF).
                    val images = ArrayList<PdfPageImage>()
                    for ((i, page) in sourcePages.withIndex()) {
                        val bmp = session.renderForExport(page, OCR_SIDE) ?: continue
                        images.add(PdfPageImage(ImageUtil.jpegBytes(bmp, workspace.prefs.jpegQuality), bmp.width, bmp.height, words.getOrElse(i) { emptyList() }))
                        bmp.recycle()
                    }
                    file.outputStream().buffered().use { PdfWriter.write(it, images, workspace.prefs.pdfPageSize, base) }
                }
            }
        } catch (e: Exception) {
            file.delete(); throw e
        }
        session.batchFolder = dir
        file
    }
}
