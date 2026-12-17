package com.workspace.scanner.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.workspace.scanner.R
import com.workspace.scanner.ui.components.FileRow
import com.workspace.scanner.ui.components.NameDialog
import com.workspace.scanner.ui.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(name: String, vm: LibraryViewModel, onBack: () -> Unit) {
    LaunchedEffect(name) { vm.showFolder(name) }
    var rename by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(name, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back)) }
                },
                actions = {
                    IconButton(onClick = { rename = true }) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.rename_folder))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (vm.files.isEmpty()) {
                CenteredText(stringResource(R.string.empty_workspace))
            } else {
                LazyColumn {
                    items(vm.files, key = { it.file.path }) { FileRow(it, vm) }
                }
            }
        }
    }

    if (rename) {
        NameDialog(
            title = stringResource(R.string.rename_folder),
            label = stringResource(R.string.folder_name_label),
            initial = name,
            confirmLabel = stringResource(R.string.ok),
            onConfirm = { newName ->
                rename = false
                vm.renameFolder(name, newName) { ok ->
                    if (ok) onBack() else Toast.makeText(context, R.string.folder_exists, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { rename = false },
        )
    }
}
