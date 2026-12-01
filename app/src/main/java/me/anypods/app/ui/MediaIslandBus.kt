package me.anypods.app.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tiny event bus carrying now-playing info from [me.anypods.app.service.MediaListenerService]
 * to the Dynamic Island overlay. Null = nothing playing / no listener access.
 */
object MediaIslandBus {
    private val _nowPlaying = MutableStateFlow<Pair<String, String>?>(null)
    val nowPlaying: StateFlow<Pair<String, String>?> = _nowPlaying.asStateFlow()

    fun update(title: String, artist: String?) {
        _nowPlaying.value = title to (artist ?: "")
    }

    fun clear() {
        _nowPlaying.value = null
    }
}
