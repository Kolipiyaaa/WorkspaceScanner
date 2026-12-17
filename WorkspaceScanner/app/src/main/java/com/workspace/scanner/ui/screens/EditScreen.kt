package com.workspace.scanner.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.workspace.scanner.R
import com.workspace.scanner.core.ScanFilter
import com.workspace.scanner.imaging.DocumentProcessor
import com.workspace.scanner.imaging.ImageUtil
import com.workspace.scanner.ui.components.CropOverlay
import com.workspace.scanner.ui.components.SaveDialog
import com.workspace.scanner.ui.components.SavedDialog
import com.workspace.scanner.ui.viewmodel.SessionMode
import com.workspace.scanner.ui.viewmodel.SessionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Per-page editor: auto-detected crop with draggable corners (perspective-corrected on apply), rotate,
 * and the four scan filters. In SCAN mode the toolbar action exports the PDF; in CONVERT mode it continues to OCR.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(session: SessionViewModel, onBack: () -> Unit, onNext: () -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val index = session.selected.coerceIn(0, (session.pages.size - 1).coerceAtLeast(0))
    val page = session.pages.getOrNull(index)
    if (page == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    var crop by remember(page.id) { mutableStateOf(false) }
    var pending by remember(page.id, crop) { mutableStateOf(page.corners) }
    var showSave by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<File?>(null) }

    val preview by produceState<Bitmap?>(null, page) { value = session.preview(page) }
    val original by produceState<Bitmap?>(null, page.id) { value = session.original(page) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.edit_title, index + 1, session.pages.size), maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back)) }
                },
                actions = {
                    if (session.mode == SessionMode.SCAN) {
                        TextButton(onClick = { showSave = true }, enabled = !working) { Text(stringResource(R.string.export_pdf)) }
                    } else {
                        TextButton(onClick = onNext) { Text(stringResource(R.string.next_ocr)) }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                val src = original
                val shown = preview
                when {
                    crop && src != null -> CropOverlay(src, page.corners, onChange = { pending = it }, modifier = Modifier.fillMaxSize().padding(12.dp))
                    shown != null -> Image(shown.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(12.dp))
                    else -> CircularProgressIndicator()
                }
                if (working) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Text(stringResource(R.string.processing), color = Color.White, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (crop) {
                    TextButton(onClick = {
                        scope.launch {
                            val src = original ?: return@launch
                            pending = withContext(Dispatchers.Default) { DocumentProcessor.detectCorners(src) }
                            session.update(index) { it.copy(corners = pending) }
                        }
                    }) { Icon(Icons.Default.AutoFixHigh, null); Text(stringResource(R.string.auto_detect), Modifier.padding(start = 4.dp)) }
                    TextButton(onClick = { session.update(index) { it.copy(corners = pending) }; crop = false }) {
                        Icon(Icons.Default.Check, null); Text(stringResource(R.string.apply), Modifier.padding(start = 4.dp))
                    }
                } else {
                    TextButton(onClick = { crop = true }) { Icon(Icons.Default.Crop, null); Text(stringResource(R.string.crop), Modifier.padding(start = 4.dp)) }
                    IconButton(onClick = { session.update(index) { it.copy(rotation = (it.rotation + 270) % 360) } }) {
                        Icon(Icons.Default.RotateLeft, contentDescription = stringResource(R.string.rotate_left))
                    }
                    IconButton(onClick = { session.update(index) { it.copy(rotation = (it.rotation + 90) % 360) } }) {
                        Icon(Icons.Default.RotateRight, contentDescription = stringResource(R.string.rotate_right))
                    }
                    IconButton(onClick = { session.deletePage(index) }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete_page))
                    }
                }
            }

            if (!crop) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterOption(R.string.filter_original, page.filter == ScanFilter.ORIGINAL) { session.update(index) { it.copy(filter = ScanFilter.ORIGINAL) } }
                    FilterOption(R.string.filter_magic, page.filter == ScanFilter.MAGIC) { session.update(index) { it.copy(filter = ScanFilter.MAGIC) } }
                    FilterOption(R.string.filter_gray, page.filter == ScanFilter.GRAYSCALE) { session.update(index) { it.copy(filter = ScanFilter.GRAYSCALE) } }
                    FilterOption(R.string.filter_bw, page.filter == ScanFilter.BW) { session.update(index) { it.copy(filter = ScanFilter.BW) } }
                }
            }

            LazyRow(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                itemsIndexed(session.pages, key = { _, p -> p.id }) { i, p ->
                    val thumb by produceState<Bitmap?>(null, p.file) { value = withContext(Dispatchers.IO) { ImageUtil.decode(p.file, 200) } }
                    Box(
                        Modifier.size(width = 56.dp, height = 74.dp).clip(MaterialTheme.shapes.small)
                            .border(if (i == index) 3.dp else 1.dp, if (i == index) MaterialTheme.colorScheme.primary else Color.Gray, MaterialTheme.shapes.small)
                            .clickable { session.selected = i },
                    ) {
                        thumb?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                }
                item {
                    IconButton(onClick = onBack) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_page)) }
                }
            }
        }
    }

    if (showSave) {
        SaveDialog(
            existingFolders = session.repo.folderNames(),
            suggestedNewFolder = session.repo.suggestedBatchFolderName(),
            currentBatch = session.batchFolder,
            defaultFileName = session.repo.defaultBaseName(R.string.prefix_scan),
            showSearchable = true,
            onDismiss = { showSave = false },
            onConfirm = { folder, base, searchable ->
                showSave = false
                working = true
                scope.launch {
                    try {
                        saved = session.exportPdf(folder, base, searchable)
                    } catch (e: Exception) {
                        snackbar.showSnackbar(context.getString(R.string.export_failed, e.message ?: e.javaClass.simpleName))
                    } finally {
                        working = false
                    }
                }
            },
        )
    }
    saved?.let { file ->
        SavedDialog(file, session.repo, onKeepWorking = { saved = null }, onDone = { saved = null; onHome() })
    }
}

@Composable
private fun FilterOption(label: Int, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(stringResource(label)) })
}
