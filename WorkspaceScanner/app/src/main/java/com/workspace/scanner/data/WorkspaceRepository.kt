package com.workspace.scanner.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.workspace.scanner.core.FolderNamer
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class FolderItem(val name: String, val fileCount: Int, val modified: Long)

data class FileItem(val file: File, val folder: String) {
    val name: String get() = file.name
    val ext: String get() = file.extension.lowercase()
    val size: Long get() = file.length()
    val modified: Long get() = file.lastModified()
}

/**
 * The workspace is a real directory tree under the app's private storage:
 * `files/Workspace/<folder>/<file>`. Folders and files are therefore renamed/moved with plain
 * file operations and there is no database to keep in sync.
 */
class WorkspaceRepository(private val context: Context, private val prefs: Prefs) {

    val root: File = File(context.filesDir, "Workspace").apply { mkdirs() }

    private fun folderDir(name: String) = File(root, FolderNamer.sanitize(name))

    fun folderNames(): List<String> =
        root.listFiles { f -> f.isDirectory }.orEmpty().map { it.name }.sortedDescending()

    fun listFolders(): List<FolderItem> =
        root.listFiles { f -> f.isDirectory }.orEmpty()
            .map { d -> FolderItem(d.name, d.listFiles { f -> f.isFile }?.size ?: 0, d.lastModified()) }
            .sortedByDescending { it.name }

    fun listFiles(folder: String): List<FileItem> =
        folderDir(folder).listFiles { f -> f.isFile }.orEmpty()
            .map { FileItem(it, folder) }.sortedByDescending { it.modified }

    /** Creates (or reuses) a folder; returns the sanitised name actually used. */
    fun createFolder(name: String): String {
        val dir = folderDir(name)
        dir.mkdirs()
        return dir.name
    }

    /** Creates today's batch folder: `YYYY-MM-DD`, or `YYYY-MM-DD_01`, `_02`... if that exists. */
    fun suggestedBatchFolderName(): String = FolderNamer.nextFolderName(LocalDate.now(), folderNames())

    fun createDefaultFolder(): String = createFolder(suggestedBatchFolderName())

    /** @return false if the target name already exists or the rename failed. */
    fun renameFolder(old: String, newName: String): Boolean {
        val target = folderDir(newName)
        val source = folderDir(old)
        if (!source.isDirectory || target.exists()) return false
        return source.renameTo(target)
    }

    fun deleteFolder(name: String): Boolean = folderDir(name).deleteRecursively()

    /** A new, not-yet-existing file in [folder] named `<base>.<ext>` (suffix `_01`, `_02`... on clashes). */
    fun newFile(folder: String, base: String, ext: String): File {
        val dir = folderDir(folder).apply { mkdirs() }
        val name = FolderNamer.uniqueFileName(FolderNamer.sanitize(base, "file"), ext, dir.list().orEmpty().toList())
        return File(dir, name)
    }

    /** Localised default file base name, e.g. `Scan_143012` / `Pindai_143012`. */
    fun defaultBaseName(prefixRes: Int): String {
        val prefix = LocaleManager.localizedContext(context, prefs).getString(prefixRes)
        return prefix + "_" + LocalTime.now().format(DateTimeFormatter.ofPattern("HHmmss"))
    }

    /** Renames a file's base name; the extension is kept. */
    fun renameFile(file: File, newBase: String): File? {
        val target = File(file.parentFile, FolderNamer.sanitize(newBase, "file") + "." + file.extension)
        if (target.exists() && target != file) return null
        return if (file.renameTo(target)) target else null
    }

    fun moveFile(file: File, targetFolder: String): File? {
        val dir = folderDir(targetFolder).apply { mkdirs() }
        if (file.parentFile == dir) return file
        val name = FolderNamer.uniqueFileName(file.nameWithoutExtension, file.extension, dir.list().orEmpty().toList())
        val target = File(dir, name)
        if (file.renameTo(target)) return target
        return try { file.copyTo(target); file.delete(); target } catch (e: Exception) { null }
    }

    fun deleteFile(file: File): Boolean = file.delete()

    /** Case-insensitive name search over all folders and files. */
    fun search(query: String): Pair<List<FolderItem>, List<FileItem>> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList<FolderItem>() to emptyList()
        val folders = listFolders().filter { it.name.lowercase().contains(q) }
        val files = folderNames().flatMap { listFiles(it) }.filter { it.name.lowercase().contains(q) }
        return folders to files
    }

    fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun mimeFor(file: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"

    /** Copies a file to the public Downloads/WorkspaceScanner folder (Android 10+, no permission needed). */
    fun saveToDownloads(file: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, mimeFor(file))
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/WorkspaceScanner")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        val out = resolver.openOutputStream(uri) ?: return false
        out.use { o -> file.inputStream().use { it.copyTo(o) } }
        return true
    }

    /** Scratch directory for captured/imported page images of the current session. */
    fun sessionDir(): File = File(context.cacheDir, "session").apply { mkdirs() }
}
