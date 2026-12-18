package net.orderweb.lite.navigation

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A simple back stack for the signed-in part of the app. */
class AppNavigator : ViewModel() {
    private val _stack = MutableStateFlow<List<Destination>>(listOf(Destination.Home))
    val stack: StateFlow<List<Destination>> = _stack.asStateFlow()

    fun open(destination: Destination) { _stack.value = _stack.value + destination }

    /** Returns false when already on the home screen. */
    fun back(): Boolean {
        if (_stack.value.size <= 1) return false
        _stack.value = _stack.value.dropLast(1)
        return true
    }

    fun reset() { _stack.value = listOf(Destination.Home) }
}
