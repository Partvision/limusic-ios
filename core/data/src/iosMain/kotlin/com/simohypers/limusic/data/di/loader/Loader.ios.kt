package com.simohypers.limusic.data.di.loader

import com.simohypers.limusic.common.Config.SERVICE_SCOPE
import com.simohypers.limusic.data.mediaservice.AvPlayerMediaPlayer
import com.simohypers.limusic.data.mediaservice.IosDownloadHandler
import com.simohypers.limusic.data.repository.IosCacheRepository
import com.simohypers.limusic.domain.mediaservice.handler.DownloadHandler
import com.simohypers.limusic.domain.mediaservice.player.MediaPlayerInterface
import com.simohypers.limusic.domain.repository.CacheRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.context.loadKoinModules
import org.koin.core.qualifier.named
import org.koin.dsl.module

actual fun loadMediaService() {
    loadKoinModules(
        module {
            single<CoroutineScope>(
                createdAtStart = true,
                qualifier = named(SERVICE_SCOPE),
            ) {
                CoroutineScope(Dispatchers.Main + SupervisorJob())
            }
            single<MediaPlayerInterface>(createdAtStart = true) {
                AvPlayerMediaPlayer(streamRepository = get(), dataStoreManager = get())
            }
            // Bindings Android declares in its media3 module: the shared ViewModels inject them,
            // so without an iOS answer Koin throws while composing the first screen.
            single<CacheRepository> { IosCacheRepository() }
            single<DownloadHandler> {
                IosDownloadHandler(
                    streamRepository = get(),
                    songRepository = get(),
                    dataStoreManager = get(),
                )
            }
        },
    )
}
