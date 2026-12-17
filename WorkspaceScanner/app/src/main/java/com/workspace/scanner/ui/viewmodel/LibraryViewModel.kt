package com.workspace.scanner.ui.viewmodel

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.workspace.scanner.WorkspaceApp
import com.workspace.scanner.data.FileItem
import com.workspace.scanner.data.FolderItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Browsing, searching and managing folders/files in the workspace. */
class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    val repo = (app as WorkspaceApp).repository

    var folders by mutableStateOf<List<FolderItem>>(emptyList())
        private set
    var files by mutableStateOf<List<FileItem>>(emptyList())
        private set
    var query by mutableStateOf("")
        private set
    var foundFolders by mutableStateOf<List<FolderItem>>(emptyList())
        private set
    var foundFiles by mutableStateOf<List<FileItem>>(emptyList())
        private set

    private var openFolder: String? = null

    /** Reloads everything that is currently visible. */
    fun refresh() {
        viewModelScope.launch {
            val q = query
            val folder = openFolder
            val result = withContext(Dispatchers.IO) {
                Triple(repo.listFolders(), folder?.let { repo.listFiles(it) } ?: emptyList(), if (q.isBlank()) null else repo.search(q))
            }
            folders = result.first
            files = result.second
            foundFolders = result.third?.first ?: emptyList()
            foundFiles = result.third?.second ?: emptyList()
        }
    }

    fun showFolder(name: String?) {
        openFolder = name
        refresh()
    }

    fun setQuery(q: String) {
        query = q
        refresh()
    }

    private fun launchOp(op: () -> Boolean, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { op() }
            refresh()
            onDone(ok)
        }
    }

    fun createFolder(name: String, onDone: (Boolean) -> Unit = {}) = launchOp({ repo.createFolder(name); true }, onDone)
    fun renameFolder(old: String, new: String, onDone: (Boolean) -> Unit = {}) = launchOp({ repo.renameFolder(old, new) }, onDone)
    fun deleteFolder(name: String) = launchOp({ repo.deleteFolder(name) })
    fun renameFile(file: File, newBase: String, onDone: (Boolean) -> Unit = {}) = launchOp({ repo.renameFile(file, newBase) != null }, onDone)
    fun moveFile(file: File, folder: String, onDone: (Boolean) -> Unit = {}) = launchOp({ repo.moveFile(file, folder) != null }, onDone)
    fun deleteFile(file: File) = launchOp({ repo.deleteFile(file) })
    fun saveToDownloads(file: File, onDone: (Boolean) -> Unit) = launchOp({ repo.saveToDownloads(file) }, onDone)
}
