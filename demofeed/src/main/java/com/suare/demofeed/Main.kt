package com.suare.demofeed

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.media.tv.TvContract
import android.os.Bundle
import android.widget.TextView

/** Üç gerçek dünya davranışını taklit eder: Watch Next, yalnızca kanal (Nuvio gibi), yalnızca MediaSession. */
class Main : Activity() {
    private var session: MediaSession? = null
    private val art get() = "android.resource://$packageName/drawable/"

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(TextView(this).apply { textSize = 28f; text = "$packageName\n${intent.data ?: "seeded"}"; setPadding(80, 80, 80, 80) })
        when (packageName.substringAfterLast('.')) {
            "video" -> {
                contentResolver.delete(TvContract.WatchNextPrograms.CONTENT_URI, null, null)
                next("Sintel", null, "sintelposter", 4, 6, 14, "Yalnız bir kız, kaybettiği ejderhanın peşinden kar fırtınalarını aşar.")
                next("Big Buck Bunny", null, "bunnyposter", 4, 3, 10, null)
                next("Tears of Steel", "Köprü", "tears", 0, 41, 96, "Amsterdam'daki son savunma hattında geçmişle hesaplaşma.")
            }
            "kanal" -> {
                contentResolver.delete(TvContract.Channels.CONTENT_URI, null, null)
                val ch = ContentUris.parseId(contentResolver.insert(TvContract.Channels.CONTENT_URI, ContentValues().apply {
                    put("type", TvContract.Channels.TYPE_PREVIEW); put("display_name", "Bu akşam"); put("app_link_intent_uri", "suaredemo://home")
                })!!)
                program(ch, "Elephants Dream", "elephants", 4, 4, 11)
                program(ch, "Cosmos Laundromat", "olmayan_gorsel", 0, 0, 12)
            }
            else -> session = MediaSession(this, "demo").apply {
                setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Kuzey Işıkları")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "Belgesel").putLong(MediaMetadata.METADATA_KEY_DURATION, 52 * 60_000L).build())
                setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE)
                    .setState(PlaybackState.STATE_PLAYING, 17 * 60_000L, 1f).build())
                isActive = true
            }
        }
    }

    private fun base(title: String, art: String, aspect: Int, pos: Int, dur: Int) = ContentValues().apply {
        put("title", title); put("poster_art_uri", this@Main.art + art); put("poster_art_aspect_ratio", aspect); put("type", 0)
        put("last_playback_position_millis", pos * 60_000); put("duration_millis", dur * 60_000)
        put("intent_uri", "suaredemo://play/" + title.replace(' ', '-')); put("internal_provider_id", title)
    }

    private fun next(title: String, episode: String?, art: String, aspect: Int, pos: Int, dur: Int, desc: String?) {
        contentResolver.insert(TvContract.WatchNextPrograms.CONTENT_URI, base(title, art, aspect, pos, dur).apply {
            put("watch_next_type", 0); put("last_engagement_time_utc_millis", System.currentTimeMillis())
            if (episode != null) { put("type", 3); put("season_display_number", "1"); put("episode_display_number", "4"); put("episode_title", episode) }
            if (desc != null) put("short_description", desc)
        })
    }

    private fun program(ch: Long, title: String, art: String, aspect: Int, pos: Int, dur: Int) {
        contentResolver.insert(TvContract.PreviewPrograms.CONTENT_URI, base(title, art, aspect, pos, dur).apply { put("channel_id", ch) })
    }
}
