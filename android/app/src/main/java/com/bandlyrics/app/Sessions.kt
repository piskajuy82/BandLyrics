package com.bandlyrics.app

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.*
import android.os.*
import android.service.notification.NotificationListenerService

class MediaAccess : NotificationListenerService() {
    override fun onListenerConnected() { Bridge.active?.sessions?.refresh() }
    override fun onListenerDisconnected() { Bridge.active?.sessions?.refresh() }
}

class Sessions(private val context: Context, private val changed: () -> Unit) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, MediaAccess::class.java)
    private var controllers = emptyList<MediaController>()
    var selected: MediaController? = null
        private set
    private var listening = false
    private val listener = MediaSessionManager.OnActiveSessionsChangedListener { replace(it.orEmpty()) }
    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = select()
        override fun onMetadataChanged(metadata: MediaMetadata?) = select()
        override fun onSessionDestroyed() = refresh()
    }

    fun refresh() {
        try {
            if (!listening) {
                manager.addOnActiveSessionsChangedListener(listener, component, Handler(Looper.getMainLooper()))
                listening = true
            }
            replace(manager.getActiveSessions(component))
        } catch (_: SecurityException) { stop(); changed() }
    }

    private fun replace(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = list
        controllers.forEach { it.registerCallback(callback, Handler(Looper.getMainLooper())) }
        select()
    }
    private fun select() {
        selected = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: controllers.firstOrNull()
        changed()
    }
    fun stop() {
        if (listening) manager.removeOnActiveSessionsChangedListener(listener)
        listening = false
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = emptyList()
        selected = null
    }
}

fun MediaController.track(): Track? {
    val m = metadata ?: return null
    val title = m.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m.description.title?.toString() ?: return null
    return Track(title, m.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(),
        m.getLong(MediaMetadata.METADATA_KEY_DURATION), m.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty())
}
