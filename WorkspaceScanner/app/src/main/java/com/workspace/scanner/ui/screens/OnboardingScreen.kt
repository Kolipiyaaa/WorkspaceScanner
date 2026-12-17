package com.workspace.scanner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.workspace.scanner.R
import com.workspace.scanner.data.LocaleManager
import com.workspace.scanner.data.Prefs

/**
 * First-run screen. Tapping a language applies it immediately (the activity is recreated by AppCompat,
 * so this very screen switches language on the spot); Continue just finishes onboarding.
 */
@Composable
fun OnboardingScreen(prefs: Prefs, onContinue: () -> Unit) {
    val selected = prefs.language ?: LocaleManager.suggested()
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.height(72.dp))
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.onboarding_subtitle), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        LanguageOption(R.string.lang_english, selected == LocaleManager.EN) { LocaleManager.apply(prefs, LocaleManager.EN) }
        Spacer(Modifier.height(12.dp))
        LanguageOption(R.string.lang_indonesian, selected == LocaleManager.ID) { LocaleManager.apply(prefs, LocaleManager.ID) }
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = {
                if (prefs.language == null) LocaleManager.apply(prefs, selected)
                onContinue()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.continue_label)) }
    }
}

@Composable
private fun LanguageOption(label: Int, selected: Boolean, onSelect: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().selectable(selected, onClick = onSelect, role = Role.RadioButton).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Text(stringResource(label), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
        }
    }
}
