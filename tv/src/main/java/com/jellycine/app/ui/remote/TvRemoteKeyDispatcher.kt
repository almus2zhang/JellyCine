package com.jellycine.app.ui.remote

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent

class TvRemoteKeyDispatcher(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun dispatch(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false

        return when (event.keyCode) {
            KeyEvent.KEYCODE_MENU -> {
                TvRemoteBus.emitMenu()
                true
            }

            KeyEvent.KEYCODE_SETTINGS -> {
                TvRemoteBus.emitSettings()
                true
            }

            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> {
                val direction = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                    AudioManager.ADJUST_RAISE
                } else {
                    AudioManager.ADJUST_LOWER
                }
                audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
                val max = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                val level = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                TvRemoteBus.emitVolume(level, max)
                true
            }

            else -> false
        }
    }
}
