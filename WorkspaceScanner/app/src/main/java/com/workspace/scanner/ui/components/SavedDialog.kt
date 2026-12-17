package com.workspace.scanner.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.workspace.scanner.R
import com.workspace.scanner.data.WorkspaceRepository
import java.io.File

/** Shown after a successful save: share sheet, open in another app, or go back to the workspace. */
@Composable
fun SavedDialog(file: File, repo: WorkspaceRepository, onKeepWorking: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onKeepWorking,
        title = { Text(stringResource(R.string.saved_to, file.parentFile?.name.orEmpty() + "/" + file.name)) },
        confirmButton = { TextButton(onClick = { FileActions.share(context, repo, file) }) { Text(stringResource(R.string.share)) } },
        dismissButton = {
            Row {
                TextButton(onClick = { FileActions.open(context, repo, file) }) { Text(stringResource(R.string.open)) }
                TextButton(onClick = onDone) { Text(stringResource(R.string.done)) }
            }
        },
    )
}
