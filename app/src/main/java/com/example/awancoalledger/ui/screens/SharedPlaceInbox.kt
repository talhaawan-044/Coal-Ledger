package com.example.awancoalledger.ui.screens

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

internal data class SharedMapsItem(val raw: String, val owner: String, val id: String = UUID.randomUUID().toString())

/** Main-thread queue. A second Android share must not replace an open review. */
internal object SharedPlaceInbox {
    private val queue = ArrayDeque<SharedMapsItem>()
    private val active = MutableStateFlow<SharedMapsItem?>(null)
    val pending = active.asStateFlow()

    fun submit(rawText: String?) {
        val text = rawText?.trim().orEmpty()
        if (text.isEmpty() || text.length > 32768 || !containsMapsLinkOrCoords(text)) return
        val item = SharedMapsItem(text, importOwner())
        if (active.value == null) active.value = item else queue.addLast(item)
    }

    fun consume() {
        active.value = queue.removeFirstOrNull()
    }
}
