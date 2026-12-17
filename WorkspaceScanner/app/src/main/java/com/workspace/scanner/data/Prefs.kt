package com.workspace.scanner.data

import android.content.Context
import com.workspace.scanner.core.PdfPageSize

/** Small SharedPreferences wrapper: language, onboarding flag and export options. */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("workspace_prefs", Context.MODE_PRIVATE)

    /** "en" or "id"; null until the user picks one during onboarding. */
    var language: String?
        get() = sp.getString(KEY_LANG, null)
        set(v) = sp.edit().putString(KEY_LANG, v).apply()

    var onboarded: Boolean
        get() = sp.getBoolean(KEY_ONBOARDED, false)
        set(v) = sp.edit().putBoolean(KEY_ONBOARDED, v).apply()

    var pdfPageSize: PdfPageSize
        get() = runCatching { PdfPageSize.valueOf(sp.getString(KEY_PAGE, PdfPageSize.A4.name)!!) }.getOrDefault(PdfPageSize.A4)
        set(v) = sp.edit().putString(KEY_PAGE, v.name).apply()

    /** JPEG quality used for exported pages (60 / 80 / 92). */
    var jpegQuality: Int
        get() = sp.getInt(KEY_QUALITY, 80)
        set(v) = sp.edit().putInt(KEY_QUALITY, v).apply()

    private companion object {
        const val KEY_LANG = "lang"
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_PAGE = "pdf_page_size"
        const val KEY_QUALITY = "jpeg_quality"
    }
}
