package com.workspace.scanner.core

import java.time.LocalDate
import java.util.Locale

/** Pure naming rules for folders and files (unit-tested, no Android dependencies). */
object FolderNamer {

    /**
     * Default batch folder name: `YYYY-MM-DD`; if that exists (case-insensitive) the
     * next free `YYYY-MM-DD_01`, `_02`, ... is returned.
     */
    fun nextFolderName(date: LocalDate, existing: Collection<String>): String {
        val base = date.toString() // ISO-8601: yyyy-MM-dd
        val taken = existing.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
        if (base.lowercase(Locale.ROOT) !in taken) return base
        var i = 1
        while (true) {
            val candidate = String.format(Locale.ROOT, "%s_%02d", base, i)
            if (candidate !in taken) return candidate
            i++
        }
    }

    /** `Scan_143012.pdf`, then `Scan_143012_01.pdf` if that name is already used. */
    fun uniqueFileName(base: String, ext: String, existing: Collection<String>): String {
        val taken = existing.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
        var name = "$base.$ext"
        var i = 1
        while (name.lowercase(Locale.ROOT) in taken) {
            name = String.format(Locale.ROOT, "%s_%02d.%s", base, i, ext)
            i++
        }
        return name
    }

    private val ILLEGAL = Regex("""[\\/:*?"<>|\u0000-\u001F]""")

    /** Makes a user-entered name safe to use as a single path segment. */
    fun sanitize(raw: String, fallback: String = "untitled"): String {
        val cleaned = raw.replace(ILLEGAL, "_").trim().trimStart('.').trim().take(100)
        return cleaned.ifEmpty { fallback }
    }
}
