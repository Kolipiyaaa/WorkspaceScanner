package com.workspace.scanner

import android.app.Application
import com.workspace.scanner.data.LocaleManager
import com.workspace.scanner.data.Prefs
import com.workspace.scanner.data.WorkspaceRepository

class WorkspaceApp : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var repository: WorkspaceRepository
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        LocaleManager.restore(prefs)
        repository = WorkspaceRepository(this, prefs)
    }
}
