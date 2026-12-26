package com.example.awancoalledger.ui.screens

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight in-memory handoff for Google Maps links or coordinates shared via Android's Share Sheet.
 */
internal object SharedPlaceInbox {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    fun submit(rawText: String?) {
        val text = rawText?.trim().orEmpty()
        if (text.isNotEmpty() && containsMapsLinkOrCoords(text)) {
            _pending.value = text
        }
    }

    fun consume() {
        _pending.value = null
    }
}
