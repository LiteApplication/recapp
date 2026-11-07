package cz.recapp

import android.app.Application
import cz.recapp.data.ModelDownloader
import cz.recapp.data.RecordingController
import cz.recapp.data.RecordingStore

class RecappApp : Application() {
    val store by lazy { RecordingStore(this) }
    val downloader by lazy { ModelDownloader(this) }
    val recorder by lazy { RecordingController(this, store) }

    override fun onCreate() {
        super.onCreate()
        // magic recovery after the crash, hopefully we can save the survivors
        store.recoverOrphans()
    }
}