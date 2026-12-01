package cz.recapp

import android.app.Application
import cz.recapp.data.ModelDownloader
import cz.recapp.data.ModelEngine
import cz.recapp.data.TranscriptionManager
import cz.recapp.data.RecordingController
import cz.recapp.data.RecordingStore
import cz.recapp.data.ModelState
import cz.recapp.data.TranscriptionScheduler
import cz.recapp.search.SemanticModelDownloader
import cz.recapp.search.SemanticSearch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class RecappApp : Application() {
    val store by lazy { RecordingStore(this) }
    val downloader by lazy { ModelDownloader(this) }
    val engines by lazy { ModelEngine(this, downloader) }
    val semantic by lazy { SemanticSearch(this) { store.transcripts.value.keys } }
    val semanticModels by lazy { SemanticModelDownloader(this) }
    val transcriptions by lazy { TranscriptionManager(this, store, engines, semantic) }
    val scheduler by lazy { TranscriptionScheduler(this, store) }
    val recorder by lazy { RecordingController(this, store) }

    override fun onCreate() {
        super.onCreate()
        // magic recovery after the crash, hopefully we can save the survivors
        store.recoverOrphans()
        // A new recording, or a model that just finished downloading, may mean there is work to schedule
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(store.count, downloader.states) { _, models -> models.values.any { it == ModelState.Ready } }
                .collect { ready ->
                    if (ready) {
                        scheduler.schedule()
                        // Phones that already have a chat model get the files of the search too (no-op once they are there)
                        semanticModels.ensure(getSharedPreferences("recapp", 0).getBoolean("wifi_only", true), viaPlay = false)
                        cz.recapp.search.SemanticIndexWorker.enqueue(this@RecappApp)
                    }
                }
        }
    }
}