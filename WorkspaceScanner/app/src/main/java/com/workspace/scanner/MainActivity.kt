package com.workspace.scanner

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import com.workspace.scanner.ui.AppNav
import com.workspace.scanner.ui.theme.WorkspaceTheme

/** AppCompatActivity (not plain ComponentActivity) so AppCompatDelegate can switch the app language live. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WorkspaceTheme { AppNav() } }
    }
}
