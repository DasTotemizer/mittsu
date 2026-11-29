package app.mittsu

import android.app.Application
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

class MittsuApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
        // Send any real reviews and lessons finished while offline or before the app was last closed.
        if (container.accountRepository.isConnected) {
            container.reviewRepository.sendSoon()
            container.lessonRepository.sendSoon()
        }
        watchForReconnect()
    }

    /** Back online: send anything waiting and refresh from WaniKani if it's been a while. */
    private fun watchForReconnect() {
        container.appScope.launch {
            container.networkMonitor.online
                .drop(1)
                .filter { it }
                .collect {
                    if (container.accountRepository.isConnected) {
                        container.reviewRepository.sendSoon()
                        container.lessonRepository.sendSoon()
                        container.accountRepository.sync(force = false)
                    }
                }
        }
    }
}
