package com.suare.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.provider.Settings.Secure
import android.service.notification.NotificationListenerService
import com.suare.launcher.SuareApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class Session(
    val pkg: String,
    val title: String,
    val subtitle: String? = null,
    val art: String? = null,
    val aspect: Float = 16f / 9,
    val position: Long,
    val duration: Long,
    val time: Long,
) {
    val id get() = "ms:$pkg:$title:${subtitle.orEmpty()}"
    fun toItem() = ShelfItem(id, pkg, title, subtitle, null, art, aspect, position, duration, null, time, resume = true)
}

@Serializable
data class Sessions(val sessions: List<Session> = emptyList())

object History : JsonStore<Sessions>("history.json", Sessions.serializer(), Sessions()) {
    fun remove(id: String) {
        if (value.sessions.any { it.id == id }) update { h -> Sessions(h.sessions.filter { it.id != id }) }
    }
}

data class NowPlaying(val pkg: String, val title: String, val artist: String?, val playing: Boolean, val controller: MediaController) {
    fun toggle() = controller.transportControls.run { if (playing) pause() else play() }
}

/**
 * Bildirim içeriğine bakmaz. Android, etkin medya oturumlarını yalnızca bildirim erişimi olan
 * uygulamalara gösterdiği için bu servis vardır: "şimdi oynuyor" ve Watch Next desteklemeyen
 * oynatıcılar için kaldığın yeri hatırlama.
 */
class MediaWatcher : NotificationListenerService() {
    private val manager by lazy { getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager }
    private val callbacks = HashMap<MediaController, MediaController.Callback>()
    private var ticker: Job? = null

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { attach(it.orEmpty()) }

    override fun onListenerConnected() {
        val me = ComponentName(this, MediaWatcher::class.java)
        runCatching {
            manager.addOnActiveSessionsChangedListener(sessionsChanged, me)
            attach(manager.getActiveSessions(me))
        }
        ticker?.cancel()
        ticker = SuareApp.scope.launch(Dispatchers.Main) {
            while (true) {
                delay(30_000)
                callbacks.keys.forEach { if (it.playbackState?.state == PlaybackState.STATE_PLAYING) capture(it) }
            }
        }
    }

    override fun onListenerDisconnected() = release()
    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun release() {
        ticker?.cancel()
        runCatching { manager.removeOnActiveSessionsChangedListener(sessionsChanged) }
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
        nowPlaying.value = null
    }

    private fun attach(controllers: List<MediaController>) {
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
        for (c in controllers) {
            if (c.packageName == packageName) continue
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = changed(c)
                override fun onMetadataChanged(metadata: MediaMetadata?) = changed(c)
            }
            c.registerCallback(cb)
            callbacks[c] = cb
            capture(c)
        }
        publish()
    }

    private fun changed(c: MediaController) {
        capture(c)
        publish()
    }

    private fun publish() {
        val active = callbacks.keys
            .filter { it.playbackState?.state in setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING) }
            .maxByOrNull { if (it.playbackState?.state == PlaybackState.STATE_PLAYING) 1 else 0 }
        nowPlaying.value = active?.let { c ->
            val title = c.metadata?.title() ?: return@let null
            NowPlaying(c.packageName, title, c.metadata?.subtitle(), c.playbackState?.state == PlaybackState.STATE_PLAYING, c)
        }
    }

    private fun MediaMetadata.title() =
        (getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: getText(MediaMetadata.METADATA_KEY_TITLE))?.toString()?.trim()?.ifEmpty { null }

    private fun MediaMetadata.subtitle() =
        (getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: getText(MediaMetadata.METADATA_KEY_ARTIST)
            ?: getText(MediaMetadata.METADATA_KEY_ALBUM))?.toString()?.trim()?.ifEmpty { null }

    private fun capture(c: MediaController) {
        if (!Settings.value.capture || c.packageName in Settings.value.locked) return
        val meta = c.metadata ?: return
        val state = c.playbackState ?: return
        val title = meta.title() ?: return
        val duration = meta.getLong(MediaMetadata.METADATA_KEY_DURATION)
        if (duration < MIN_DURATION || isMusicApp(c.packageName)) return
        var position = state.position
        if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0)
            position += ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
        // Kapanırken konumu sıfırlayan oynatıcılar kaydı ezmesin.
        if (position < MIN_POSITION) return

        val session = Session(c.packageName, title, meta.subtitle(), null, 16f / 9, position, duration, System.currentTimeMillis())
        if (position > duration * 0.95) return History.remove(session.id)

        val previous = History.value.sessions.firstOrNull { it.id == session.id }
        val bitmap = if (previous?.art == null) meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) else null
        SuareApp.scope.launch(Dispatchers.IO) {
            val uri = listOf(MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
                .firstNotNullOfOrNull { meta.getString(it) }
            val art = previous?.art ?: bitmap?.let { save(session.id, it) } ?: uri
            val aspect = previous?.takeIf { it.art != null }?.aspect
                ?: bitmap?.let { (it.width.toFloat() / it.height).coerceIn(0.66f, 1.78f) } ?: session.aspect
            History.update { h ->
                Sessions((listOf(session.copy(art = art, aspect = aspect)) + h.sessions.filter { it.id != session.id }).take(20))
            }
            prune()
        }
    }

    private fun save(id: String, b: Bitmap): String? = runCatching {
        val f = File(filesDir.resolve("sessions").apply { mkdirs() }, "%08x.jpg".format(id.hashCode()))
        val scaled = if (b.width > 640) Bitmap.createScaledBitmap(b, 640, 640 * b.height / b.width, true) else b
        f.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        f.path
    }.getOrNull()

    private fun prune() {
        val used = History.value.sessions.mapNotNull { it.art }.toSet()
        filesDir.resolve("sessions").listFiles()
            ?.filter { it.path !in used && System.currentTimeMillis() - it.lastModified() > 60_000 }?.forEach { it.delete() }
    }

    private fun isMusicApp(pkg: String): Boolean {
        if ("spotify" in pkg || "music" in pkg) return true
        return Build.VERSION.SDK_INT >= 26 &&
            runCatching { packageManager.getApplicationInfo(pkg, 0).category == ApplicationInfo.CATEGORY_AUDIO }.getOrDefault(false)
    }

    companion object {
        private const val MIN_DURATION = 8 * 60_000L
        private const val MIN_POSITION = 60_000L
        val nowPlaying = MutableStateFlow<NowPlaying?>(null)

        fun enabled(c: Context) = Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it)?.packageName == c.packageName }
    }
}
