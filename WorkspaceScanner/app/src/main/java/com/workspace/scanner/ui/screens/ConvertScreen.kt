package com.workspace.scanner.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.workspace.scanner.R
import com.workspace.scanner.core.Block
import com.workspace.scanner.core.ConvertFormat
import com.workspace.scanner.ui.components.SaveDialog
import com.workspace.scanner.ui.components.SavedDialog
import com.workspace.scanner.ui.viewmodel.ConvertViewModel
import com.workspace.scanner.ui.viewmodel.SessionViewModel
import kotlinx.coroutines.launch
import java.io.File

/**
 * OCR runs once on entry. The result is shown as editable paragraphs and table cells; pick Word / Excel /
 * PowerPoint / PDF / TXT, save into a folder, then share. Nothing is written until Save is tapped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConvertScreen(session: SessionViewModel, onBack: () -> Unit, onHome: () -> Unit, vm: ConvertViewModel = viewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showSave by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<File?>(null) }
    val pageLabel = stringResource(R.string.sheet_page)

    LaunchedEffect(Unit) { vm.run(session.pages.toList(), session) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.convert_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back)) }
                },
            )
        },
        bottomBar = {
            if (!vm.running && vm.error == null) {
                Button(onClick = { showSave = true }, enabled = !saving, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(if (saving) stringResource(R.string.processing) else stringResource(R.string.save))
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                vm.running -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.recognizing_page, vm.progressPage, vm.progressTotal), Modifier.padding(top = 16.dp))
                }
                vm.error != null -> CenteredText(stringResource(R.string.export_failed, vm.error.orEmpty()))
                else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Text(stringResource(R.string.format_label), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ConvertFormat.entries.forEach { f ->
                                FilterChip(selected = vm.format == f, onClick = { vm.format = f }, label = { Text("${f.label} (.${f.ext})") })
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.detect_tables))
                            Switch(checked = vm.detectTables, onCheckedChange = { vm.setDetectTables(it) })
                        }
                    }
                    itemsIndexed(vm.pages) { pi, page ->
                        Text(stringResource(R.string.page_label, pi + 1), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        if (page.blocks.isEmpty()) Text(stringResource(R.string.no_text_found), style = MaterialTheme.typography.bodySmall)
                        page.blocks.forEachIndexed { bi, block ->
                            when (block) {
                                is Block.Paragraph -> Row(verticalAlignment = Alignment.Top) {
                                    OutlinedTextField(
                                        value = block.text,
                                        onValueChange = { vm.updateParagraph(pi, bi, it) },
                                        textStyle = if (block.heading) TextStyle(fontWeight = FontWeight.Bold) else TextStyle.Default,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { vm.deleteBlock(pi, bi) }) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                                    }
                                }
                                is Block.Table -> Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(stringResource(R.string.table_label), style = MaterialTheme.typography.labelLarge)
                                        IconButton(onClick = { vm.deleteBlock(pi, bi) }) {
                                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                                        }
                                    }
                                    Column(Modifier.horizontalScroll(rememberScrollState())) {
                                        block.rows.forEachIndexed { ri, row ->
                                            Row {
                                                for (ci in 0 until block.columnCount) {
                                                    OutlinedTextField(
                                                        value = row.getOrElse(ci) { "" },
                                                        onValueChange = { vm.updateCell(pi, bi, ri, ci, it) },
                                                        textStyle = MaterialTheme.typography.bodySmall,
                                                        modifier = Modifier.width(140.dp).padding(2.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSave) {
        SaveDialog(
            existingFolders = session.repo.folderNames(),
            suggestedNewFolder = session.repo.suggestedBatchFolderName(),
            currentBatch = session.batchFolder,
            defaultFileName = session.repo.defaultBaseName(R.string.prefix_convert),
            showSearchable = false,
            onDismiss = { showSave = false },
            onConfirm = { folder, base, _ ->
                showSave = false
                saving = true
                scope.launch {
                    try {
                        saved = vm.save(vm.format, folder, base, pageLabel, session, session.pages.toList())
                    } catch (e: Exception) {
                        snackbar.showSnackbar(context.getString(R.string.export_failed, e.message ?: e.javaClass.simpleName))
                    } finally {
                        saving = false
                    }
                }
            },
        )
    }
    saved?.let { file ->
        SavedDialog(file, session.repo, onKeepWorking = { saved = null }, onDone = { saved = null; onHome() })
    }
}
