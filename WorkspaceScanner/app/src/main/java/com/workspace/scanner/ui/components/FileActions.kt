package com.workspace.scanner.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.workspace.scanner.R
import com.workspace.scanner.data.WorkspaceRepository
import java.io.File

/** Open / share through the standard Android chooser and share sheet. */
object FileActions {

    fun open(context: Context, repo: WorkspaceRepository, file: File) {
        val uri = repo.uriFor(file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, repo.mimeFor(file))
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.open_with)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_app, Toast.LENGTH_SHORT).show()
        }
    }

    fun share(context: Context, repo: WorkspaceRepository, file: File) {
        val uri = repo.uriFor(file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = repo.mimeFor(file)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_via)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_app, Toast.LENGTH_SHORT).show()
        }
    }
}
