package com.workspace.scanner.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.PointF
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.workspace.scanner.WorkspaceApp
import com.workspace.scanner.core.PdfPageImage
import com.workspace.scanner.core.PdfWriter
import com.workspace.scanner.core.ScanFilter
import com.workspace.scanner.imaging.DocumentProcessor
import com.workspace.scanner.imaging.ImageUtil
import com.workspace.scanner.ocr.OcrEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class SessionMode { SCAN, CONVERT }

/** One captured/imported page and the (non-destructive) edits applied to it. */
data class PageItem(
    val id: String,
    val file: File,
    /** Normalised crop corners: TL, TR, BR, BL. */
    val corners: List<PointF>,
    val rotation: Int = 0,
    val filter: ScanFilter = ScanFilter.MAGIC,
)

/**
 * Activity-scoped state of the current scan/convert batch: the pages being edited and the folder the
 * batch has been saved to (so a second export in the same session lands in the same date folder).
 */
class SessionViewModel(app: Application) : AndroidViewModel(app) {
    private val workspace = app as WorkspaceApp
    val repo get() = workspace.repository
    val prefs get() = workspace.prefs

    var mode by mutableStateOf(SessionMode.SCAN)
        private set
    val pages = mutableStateListOf<PageItem>()
    var selected by mutableIntStateOf(0)
    var batchFolder: String? = null

    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun start(newMode: SessionMode) {
        pages.clear()
        cache.evictAll()
        repo.sessionDir().listFiles()?.forEach { it.delete() }
        selected = 0
        batchFolder = null
        mode = newMode
    }

    fun newCaptureFile(): File = File(repo.sessionDir(), UUID.randomUUID().toString() + ".jpg")

    /** Detects the page edges and appends the page. Safe to call from the main thread. */
    fun addPage(file: File) {
        viewModelScope.launch { appendPage(file) }
    }

    private suspend fun appendPage(file: File) {
        val corners = withContext(Dispatchers.Default) {
            val small = ImageUtil.decode(file, 1000)
            if (small == null) null else DocumentProcessor.detectCorners(small).also { small.recycle() }
        } ?: return
        pages.add(PageItem(UUID.randomUUID().toString(), file, corners))
        selected = pages.lastIndex
    }

    fun importUris(uris: List<Uri>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            for (uri in uris) {
                val dest = newCaptureFile()
                val ok = withContext(Dispatchers.IO) { ImageUtil.copyUri(getApplication(), uri, dest) }
                if (ok) appendPage(dest)
            }
            onDone()
        }
    }

    fun update(index: Int, change: (PageItem) -> PageItem) {
        if (index in pages.indices) pages[index] = change(pages[index])
    }

    fun deletePage(index: Int) {
        if (index !in pages.indices) return
        pages.removeAt(index)
        selected = selected.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    }

    /** The page's source image at screen resolution (cached); used by the crop editor and previews. */
    suspend fun original(page: PageItem): Bitmap? = withContext(Dispatchers.Default) {
        val key = "o:" + page.id
        cache.get(key) ?: ImageUtil.decode(page.file, 1800)?.also { cache.put(key, it) }
    }

    suspend fun preview(page: PageItem): Bitmap? = withContext(Dispatchers.Default) {
        val src = original(page) ?: return@withContext null
        DocumentProcessor.render(src, page.corners, page.rotation, page.filter, 1400)
    }

    /** Renders [page] at export resolution. Caller owns (and should recycle) the result. */
    suspend fun renderForExport(page: PageItem, maxSide: Int): Bitmap? = withContext(Dispatchers.Default) {
        val src = ImageUtil.decode(page.file, 3000) ?: return@withContext null
        val out = DocumentProcessor.render(src, page.corners, page.rotation, page.filter, maxSide)
        if (out !== src) src.recycle()
        out
    }

    /** Writes all pages to one watermark-free PDF in [folder]; returns the file. */
    suspend fun exportPdf(folder: String, base: String, searchable: Boolean): File = withContext(Dispatchers.Default) {
        val dir = repo.createFolder(folder)
        val images = ArrayList<PdfPageImage>()
        for (page in pages.toList()) {
            val bmp = renderForExport(page, 2400) ?: continue
            val words = if (searchable) OcrEngine.recognize(bmp) else emptyList()
            images.add(PdfPageImage(ImageUtil.jpegBytes(bmp, prefs.jpegQuality), bmp.width, bmp.height, words))
            bmp.recycle()
        }
        require(images.isNotEmpty()) { "No pages" }
        val file = repo.newFile(dir, base, "pdf")
        try {
            file.outputStream().buffered().use { PdfWriter.write(it, images, prefs.pdfPageSize, base) }
        } catch (e: Exception) {
            file.delete(); throw e
        }
        batchFolder = dir
        file
    }
}
