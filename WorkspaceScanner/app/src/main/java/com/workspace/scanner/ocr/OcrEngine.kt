package com.workspace.scanner.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.workspace.scanner.core.OcrWord
import kotlinx.coroutines.tasks.await

/**
 * On-device OCR with ML Kit's bundled Latin model (works offline, covers English and Indonesian).
 * Returns word-level boxes; [com.workspace.scanner.core.Structurer] turns them into paragraphs/tables.
 */
object OcrEngine {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun recognize(bitmap: Bitmap): List<OcrWord> {
        val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        val words = ArrayList<OcrWord>()
        for (block in result.textBlocks) for (line in block.lines) for (el in line.elements) {
            val r = el.boundingBox ?: continue
            words.add(OcrWord(el.text, r.left, r.top, r.right, r.bottom))
        }
        return words
    }
}
