package com.workspace.scanner.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.workspace.scanner.WorkspaceApp
import com.workspace.scanner.ui.screens.CaptureScreen
import com.workspace.scanner.ui.screens.ConvertScreen
import com.workspace.scanner.ui.screens.EditScreen
import com.workspace.scanner.ui.screens.FolderScreen
import com.workspace.scanner.ui.screens.HomeScreen
import com.workspace.scanner.ui.screens.OnboardingScreen
import com.workspace.scanner.ui.screens.SettingsScreen
import com.workspace.scanner.ui.viewmodel.LibraryViewModel
import com.workspace.scanner.ui.viewmodel.SessionMode
import com.workspace.scanner.ui.viewmodel.SessionViewModel

/**
 * Flow:  onboarding -> home -> (folder | settings)
 *        home -> capture -> edit -> [scan: PDF save dialog | convert: OCR preview -> save] -> home
 * Session and library view models are activity-scoped so they survive navigation and language changes.
 */
@Composable
fun AppNav() {
    val app = LocalContext.current.applicationContext as WorkspaceApp
    val nav = rememberNavController()
    val session: SessionViewModel = viewModel()
    val library: LibraryViewModel = viewModel()
    // Evaluated once: changing the start destination later would rebuild the graph.
    val start = remember { if (app.prefs.onboarded) "home" else "onboarding" }

    fun goHome() { nav.popBackStack("home", inclusive = false) }

    NavHost(nav, startDestination = start) {
        composable("onboarding") {
            OnboardingScreen(app.prefs) {
                app.prefs.onboarded = true
                nav.navigate("home") { popUpTo("onboarding") { inclusive = true } }
            }
        }
        composable("home") {
            HomeScreen(
                vm = library,
                onOpenFolder = { nav.navigate("folder/" + Uri.encode(it)) },
                onScan = { session.start(SessionMode.SCAN); nav.navigate("capture") },
                onConvert = { session.start(SessionMode.CONVERT); nav.navigate("capture") },
                onSettings = { nav.navigate("settings") },
            )
        }
        composable("folder/{name}", arguments = listOf(navArgument("name") { type = NavType.StringType })) { entry ->
            FolderScreen(entry.arguments?.getString("name").orEmpty(), library) { nav.popBackStack() }
        }
        composable("capture") {
            CaptureScreen(session, onBack = { nav.popBackStack() }, onDone = { nav.navigate("edit") })
        }
        composable("edit") {
            EditScreen(session, onBack = { nav.popBackStack() }, onNext = { nav.navigate("convert") }, onHome = ::goHome)
        }
        composable("convert") {
            ConvertScreen(session, onBack = { nav.popBackStack() }, onHome = ::goHome)
        }
        composable("settings") {
            SettingsScreen(app.prefs) { nav.popBackStack() }
        }
    }
}
