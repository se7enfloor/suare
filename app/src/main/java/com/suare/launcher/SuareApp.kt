package com.suare.launcher

import com.suare.launcher.data.Lang
import android.app.Application
import android.content.res.Configuration
import android.text.format.DateFormat
import android.util.Log
import coil3.EventListener
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import com.suare.launcher.data.Apps
import com.suare.launcher.data.History
import com.suare.launcher.data.Posters
import com.suare.launcher.data.Settings
import com.suare.launcher.data.Shelf
import com.suare.launcher.data.Updates
import com.suare.launcher.data.Weather
import com.suare.launcher.system.Sys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class SuareApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        app = this
        Settings.init(this, firstRun = { it.copy(performance = Sys.isWeakDevice(this), clock24 = DateFormat.is24HourFormat(this)) })
        Settings.migrate()
        Lang.use(Settings.value.language)
        History.init(this)
        Apps.init(this)
        Posters.init(this)
        Shelf.init(this)
        Posters.start()
        Weather.init()
        Updates.init(this)
        Updates.start(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Lang.use(Settings.value.language) // televizyonun dili değişmiş olabilir
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.15).build() }
        .diskCache {
            DiskCache.Builder().directory(cacheDir.resolve("posters")).maxSizeBytes(60L shl 20).build()
        }
        .allowRgb565(true)
        .eventListener(object : EventListener() {
            override fun onError(request: ImageRequest, result: ErrorResult) {
                Log.w("Suare", "Görsel yüklenemedi: ${request.data} (${result.throwable})")
            }
        })
        .build()

    companion object {
        lateinit var app: SuareApp
            private set
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
