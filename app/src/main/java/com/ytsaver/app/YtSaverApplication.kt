package com.ytsaver.app

import android.app.Application
import com.ytsaver.app.data.history.HistoryRepository
import com.ytsaver.app.data.prefs.PreferencesRepository
import com.ytsaver.app.data.queue.DownloadQueueRepository
import com.ytsaver.app.engine.StorageSaver
import com.ytsaver.app.engine.UpdateChecker
import com.ytsaver.app.engine.YoutubeDlEngine
import com.ytsaver.app.service.DownloadForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class YtSaverApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var historyRepository: HistoryRepository
        private set
    lateinit var queueRepository: DownloadQueueRepository
        private set
    lateinit var youtubeDlEngine: YoutubeDlEngine
        private set
    lateinit var oEmbedClient: OEmbedClient
        private set
    lateinit var storageSaver: StorageSaver
        private set
    lateinit var updateChecker: UpdateChecker
        private set

    val userSettingsFlow by lazy { preferencesRepository.userSettingsFlow }
    val appearanceFlow by lazy { preferencesRepository.appearanceFlow }

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = PreferencesRepository(this)
        historyRepository = HistoryRepository(this)
        queueRepository = DownloadQueueRepository(this)
        youtubeDlEngine = YoutubeDlEngine(this)
        oEmbedClient = OEmbedClient()
        storageSaver = StorageSaver(this)
        updateChecker = UpdateChecker()

        DownloadForegroundService.ensureChannels(this)

        appScope.launch {
            queueRepository.loadInitial()
            val ready = youtubeDlEngine.ensureInitialized()
            if (ready) {
                val settings = preferencesRepository.userSettingsFlow.first()
                if (settings.autoUpdateYtDlp) {
                    youtubeDlEngine.updateEngine()
                }
            }
        }
    }
}
