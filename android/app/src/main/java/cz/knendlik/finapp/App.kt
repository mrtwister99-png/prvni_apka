package cz.knendlik.finapp

import android.app.Application
import android.widget.Toast
import cz.knendlik.finapp.data.Store
import cz.knendlik.finapp.system.Backup
import uniffi.finapp_core.Finapp
import java.io.File

class App : Application() {
    lateinit var store: Store
        private set
    lateinit var backup: Backup
        private set

    override fun onCreate() {
        super.onCreate()
        // Knihovna Rustu je v jniLibs/arm64-v8a.
        System.loadLibrary("finapp_core")
        val core = Finapp.open(File(filesDir, "knendlik.db").absolutePath)
        store = Store(core)
        backup = Backup(this, store)
        store.onMessage = { text ->
            Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
        }
    }
}
