package com.workspace.scanner.ui.components

import android.os.Build
import android.text.format.DateFormat
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.workspace.scanner.R
import com.workspace.scanner.data.FileItem
import com.workspace.scanner.ui.viewmodel.LibraryViewModel
import java.util.Date

private fun iconFor(ext: String): ImageVector = when (ext) {
    "pdf" -> Icons.Default.PictureAsPdf
    "docx" -> Icons.Default.Description
    "xlsx" -> Icons.Default.TableChart
    "pptx" -> Icons.Default.Slideshow
    "txt" -> Icons.Default.Article
    else -> Icons.Default.InsertDriveFile
}

/** One file with its action menu: open, share, rename, move, save to Downloads, delete. */
@Composable
fun FileRow(item: FileItem, vm: LibraryViewModel, showFolder: Boolean = false) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }

    val date = DateFormat.getMediumDateFormat(context).format(Date(item.modified))
    val details = (if (showFolder) item.folder + " · " else "") +
        Formatter.formatShortFileSize(context, item.size) + " · " + date

    ListItem(
        modifier = Modifier.clickable { FileActions.open(context, vm.repo, item.file) },
        leadingContent = { Icon(iconFor(item.ext), contentDescription = null) },
        headlineContent = { Text(item.name, maxLines = 1) },
        supportingContent = { Text(details, maxLines = 1) },
        trailingContent = {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.open)) }, onClick = { menu = false; FileActions.open(context, vm.repo, item.file) })
                DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, onClick = { menu = false; FileActions.share(context, vm.repo, item.file) })
                DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { menu = false; rename = true })
                DropdownMenuItem(text = { Text(stringResource(R.string.move)) }, onClick = { menu = false; move = true })
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.save_downloads)) }, onClick = {
                        menu = false
                        vm.saveToDownloads(item.file) { ok ->
                            if (ok) Toast.makeText(context, R.string.saved_downloads_done, Toast.LENGTH_SHORT).show()
                        }
                    })
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menu = false; delete = true })
            }
        },
    )

    if (rename) {
        NameDialog(
            title = stringResource(R.string.rename),
            label = stringResource(R.string.name_label),
            initial = item.file.nameWithoutExtension,
            confirmLabel = stringResource(R.string.ok),
            onConfirm = { vm.renameFile(item.file, it); rename = false },
            onDismiss = { rename = false },
        )
    }
    if (move) {
        FolderPickerDialog(
            folders = vm.repo.folderNames().filter { it != item.folder },
            onPick = { vm.moveFile(item.file, it); move = false },
            onDismiss = { move = false },
        )
    }
    if (delete) {
        ConfirmDialog(
            message = stringResource(R.string.delete_file_confirm, item.name),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { vm.deleteFile(item.file); delete = false },
            onDismiss = { delete = false },
        )
    }
}
