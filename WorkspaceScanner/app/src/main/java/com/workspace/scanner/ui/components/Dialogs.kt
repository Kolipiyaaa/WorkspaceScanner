package com.workspace.scanner.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.workspace.scanner.R

@Composable
fun NameDialog(
    title: String,
    label: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(label) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun ConfirmDialog(
    title: String? = null,
    message: String,
    confirmLabel: String,
    dismissLabel: String = stringResource(R.string.cancel),
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = if (title != null) ({ Text(title) }) else null,
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
    )
}

@Composable
fun FolderPickerDialog(folders: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move_title)) },
        text = {
            LazyColumn {
                items(folders) { name ->
                    Text(
                        name,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(name) }.padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * "Save document" dialog shared by PDF export and Office conversion.
 * Default target is a NEW batch folder named by date (`2026-12-16`, `2026-12-16_01`, ...), editable; once a
 * batch has been saved, further saves in the same session default to that same folder.
 */
@Composable
fun SaveDialog(
    existingFolders: List<String>,
    suggestedNewFolder: String,
    currentBatch: String?,
    defaultFileName: String,
    showSearchable: Boolean,
    onConfirm: (folder: String, fileBase: String, searchable: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val reuse = currentBatch != null && currentBatch in existingFolders
    var useNew by rememberSaveable { mutableStateOf(!reuse) }
    var newName by rememberSaveable { mutableStateOf(suggestedNewFolder) }
    var picked by rememberSaveable { mutableStateOf(if (reuse) currentBatch!! else existingFolders.firstOrNull().orEmpty()) }
    var fileName by rememberSaveable { mutableStateOf(defaultFileName) }
    var searchable by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val canPickExisting = existingFolders.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth().selectable(useNew, onClick = { useNew = true }, role = Role.RadioButton),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = useNew, onClick = null)
                    Text(stringResource(R.string.new_folder_option), Modifier.padding(start = 8.dp))
                }
                if (useNew) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.folder_name_label)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (canPickExisting) {
                    Row(
                        Modifier.fillMaxWidth().selectable(!useNew, onClick = { useNew = false }, role = Role.RadioButton),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = !useNew, onClick = null)
                        Text(stringResource(R.string.folder_label), Modifier.padding(start = 8.dp))
                    }
                    if (!useNew) {
                        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(picked) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            existingFolders.forEach { f ->
                                DropdownMenuItem(text = { Text(f) }, onClick = { picked = f; menu = false })
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = fileName, onValueChange = { fileName = it },
                    label = { Text(stringResource(R.string.file_name_label)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (showSearchable) {
                    Row(
                        Modifier.fillMaxWidth().clickable { searchable = !searchable },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = searchable, onCheckedChange = null)
                        Text(stringResource(R.string.searchable_pdf), Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val folder = if (useNew || !canPickExisting) newName.ifBlank { suggestedNewFolder } else picked
                onConfirm(folder, fileName.ifBlank { defaultFileName }, searchable)
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
