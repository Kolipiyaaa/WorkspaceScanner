package com.workspace.scanner.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.workspace.scanner.R
import com.workspace.scanner.data.FolderItem
import com.workspace.scanner.ui.components.ConfirmDialog
import com.workspace.scanner.ui.components.FileRow
import com.workspace.scanner.ui.components.NameDialog
import com.workspace.scanner.ui.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: LibraryViewModel,
    onOpenFolder: (String) -> Unit,
    onScan: () -> Unit,
    onConvert: () -> Unit,
    onSettings: () -> Unit,
) {
    LaunchedEffect(Unit) { vm.showFolder(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searching) {
                        TextField(
                            value = vm.query,
                            onValueChange = vm::setQuery,
                            placeholder = { Text(stringResource(R.string.search_hint)) },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(stringResource(R.string.app_name))
                    }
                },
                actions = {
                    IconButton(onClick = { if (searching) vm.setQuery(""); searching = !searching }) {
                        Icon(
                            if (searching) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = stringResource(if (searching) R.string.close else R.string.search_hint),
                        )
                    }
                    if (!searching) {
                        IconButton(onClick = { newFolder = true }) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = stringResource(R.string.action_new_folder))
                        }
                        IconButton(onClick = onSettings) {
                            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.action_settings))
                        }
                    }
                },
            )
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                Button(onClick = onScan, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Text(stringResource(R.string.action_scan), Modifier.padding(start = 8.dp), maxLines = 1)
                }
                FilledTonalButton(onClick = onConvert, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Description, contentDescription = null)
                    Text(stringResource(R.string.action_convert), Modifier.padding(start = 8.dp), maxLines = 1)
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val searchingNow = vm.query.isNotBlank()
            when {
                searchingNow && vm.foundFolders.isEmpty() && vm.foundFiles.isEmpty() ->
                    CenteredText(stringResource(R.string.no_results))
                searchingNow -> LazyColumn {
                    items(vm.foundFolders, key = { "d:" + it.name }) { FolderRow(it, vm, onOpenFolder) }
                    items(vm.foundFiles, key = { "f:" + it.file.path }) { FileRow(it, vm, showFolder = true) }
                }
                vm.folders.isEmpty() -> CenteredText(stringResource(R.string.empty_workspace))
                else -> LazyColumn {
                    items(vm.folders, key = { it.name }) { FolderRow(it, vm, onOpenFolder) }
                }
            }
        }
    }

    if (newFolder) {
        NameDialog(
            title = stringResource(R.string.action_new_folder),
            label = stringResource(R.string.folder_name_label),
            initial = vm.repo.suggestedBatchFolderName(),
            confirmLabel = stringResource(R.string.create),
            onConfirm = { vm.createFolder(it); newFolder = false },
            onDismiss = { newFolder = false },
        )
    }
}

@Composable
internal fun CenteredText(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center)
    }
}

@Composable
private fun FolderRow(folder: FolderItem, vm: LibraryViewModel, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }

    ListItem(
        modifier = Modifier.clickable { onOpen(folder.name) },
        leadingContent = { Icon(Icons.Default.Folder, contentDescription = null) },
        headlineContent = { Text(folder.name, maxLines = 1) },
        supportingContent = { Text(pluralStringResource(R.plurals.files_count, folder.fileCount, folder.fileCount)) },
        trailingContent = {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { menu = false; rename = true })
                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menu = false; delete = true })
            }
        },
    )
    if (rename) {
        NameDialog(
            title = stringResource(R.string.rename_folder),
            label = stringResource(R.string.folder_name_label),
            initial = folder.name,
            confirmLabel = stringResource(R.string.ok),
            onConfirm = { name ->
                rename = false
                vm.renameFolder(folder.name, name) { ok -> if (!ok) Toast.makeText(context, R.string.folder_exists, Toast.LENGTH_SHORT).show() }
            },
            onDismiss = { rename = false },
        )
    }
    if (delete) {
        ConfirmDialog(
            message = stringResource(R.string.delete_folder_confirm, folder.name),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { vm.deleteFolder(folder.name); delete = false },
            onDismiss = { delete = false },
        )
    }
}
