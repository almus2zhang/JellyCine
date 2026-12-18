package com.jellycine.app.ui.remote

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

data class TvVolumeState(val level: Int, val max: Int)

data class TvRemotePlayRequest(
    val itemId: String,
    val startPositionMs: Long = 0L
)

sealed interface TvRemotePlaybackCommand {
    data object TogglePlayPause : TvRemotePlaybackCommand
    data object Pause : TvRemotePlaybackCommand
    data object Resume : TvRemotePlaybackCommand
    data object Stop : TvRemotePlaybackCommand
    data class Seek(val positionMs: Long) : TvRemotePlaybackCommand
    data class SetVolume(val volume: Float) : TvRemotePlaybackCommand
}

object TvRemoteBus {
    private val _menu = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val menu: SharedFlow<Unit> = _menu

    private val _settings = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val settings: SharedFlow<Unit> = _settings

    private val _volume = MutableSharedFlow<TvVolumeState>(extraBufferCapacity = 2)
    val volume: SharedFlow<TvVolumeState> = _volume

    private val _volumeState = MutableStateFlow<TvVolumeState?>(null)
    val volumeState: StateFlow<TvVolumeState?> = _volumeState

    @Volatile
    private var settingsPending = false

    @Volatile
    private var menuHandler: (() -> Boolean)? = null

    @Volatile
    private var settingsHandler: (() -> Unit)? = null

    fun registerMenuHandler(handler: () -> Boolean): () -> Unit {
        menuHandler = handler
        return {
            if (menuHandler === handler) {
                menuHandler = null
            }
        }
    }

    fun registerSettingsHandler(handler: () -> Unit): () -> Unit {
        settingsHandler = handler
        return {
            if (settingsHandler === handler) {
                settingsHandler = null
            }
        }
    }

    fun emitMenu() {
        if (menuHandler?.invoke() == true) return
        _menu.tryEmit(Unit)
    }

    fun emitSettings() {
        val handler = settingsHandler
        if (handler != null) {
            handler()
            return
        }
        settingsPending = true
        _settings.tryEmit(Unit)
    }

    fun consumeSettingsRequest(): Boolean {
        val pending = settingsPending
        settingsPending = false
        return pending
    }

    fun emitVolume(level: Int, max: Int) {
        val state = TvVolumeState(level.coerceAtLeast(0), max.coerceAtLeast(1))
        _volumeState.value = state
        _volume.tryEmit(state)
    }
}

object TvRemotePlaybackBus {
    private val _playRequests = MutableSharedFlow<TvRemotePlayRequest>(extraBufferCapacity = 4)
    val playRequests: SharedFlow<TvRemotePlayRequest> = _playRequests

    private val _playbackCommands = MutableSharedFlow<TvRemotePlaybackCommand>(extraBufferCapacity = 8)
    val playbackCommands: SharedFlow<TvRemotePlaybackCommand> = _playbackCommands

    @Volatile
    private var pendingStartPositionMs = 0L

    fun requestPlay(itemId: String, startPositionMs: Long = 0L) {
        if (itemId.isBlank()) return
        pendingStartPositionMs = startPositionMs.coerceAtLeast(0L)
        _playRequests.tryEmit(TvRemotePlayRequest(itemId, pendingStartPositionMs))
    }

    fun consumeStartPositionMs(): Long {
        val position = pendingStartPositionMs
        pendingStartPositionMs = 0L
        return position
    }

    fun emit(command: TvRemotePlaybackCommand) {
        _playbackCommands.tryEmit(command)
    }
}
