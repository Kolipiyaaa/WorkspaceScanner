package com.workspace.scanner.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.workspace.scanner.R
import com.workspace.scanner.core.PdfPageSize
import com.workspace.scanner.data.LocaleManager
import com.workspace.scanner.data.Prefs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(prefs: Prefs, onBack: () -> Unit) {
    var pageSize by remember { mutableStateOf(prefs.pdfPageSize) }
    var quality by remember { mutableStateOf(prefs.jpegQuality) }
    val language = LocaleManager.current(prefs)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionTitle(stringResource(R.string.settings_language))
            Text(stringResource(R.string.settings_language_desc), style = MaterialTheme.typography.bodySmall)
            // Applying a language recreates the activity: every screen re-reads its strings at once.
            Option(stringResource(R.string.lang_english), language == LocaleManager.EN) { LocaleManager.apply(prefs, LocaleManager.EN) }
            Option(stringResource(R.string.lang_indonesian), language == LocaleManager.ID) { LocaleManager.apply(prefs, LocaleManager.ID) }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            SectionTitle(stringResource(R.string.settings_pdf))
            Option(stringResource(R.string.pdf_a4), pageSize == PdfPageSize.A4) { pageSize = PdfPageSize.A4; prefs.pdfPageSize = pageSize }
            Option(stringResource(R.string.pdf_fit), pageSize == PdfPageSize.FIT) { pageSize = PdfPageSize.FIT; prefs.pdfPageSize = pageSize }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            SectionTitle(stringResource(R.string.settings_quality))
            Option(stringResource(R.string.quality_low), quality == 60) { quality = 60; prefs.jpegQuality = 60 }
            Option(stringResource(R.string.quality_med), quality == 80) { quality = 80; prefs.jpegQuality = 80 }
            Option(stringResource(R.string.quality_high), quality == 92) { quality = 92; prefs.jpegQuality = 92 }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            SectionTitle(stringResource(R.string.settings_about))
            Text(stringResource(R.string.about_text), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
private fun Option(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, onClick = onSelect, role = Role.RadioButton).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 12.dp))
    }
}
