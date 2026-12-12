package com.fishbot.ui.release

/** Every screen renders one of these; Content is the normal case. */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Error(val message: String) : UiState<Nothing>
    data object Empty : UiState<Nothing>
    data class Content<T>(val value: T) : UiState<T>
}

@Suppress("UNCHECKED_CAST")
fun <T> UiState<T>.contentOrNull(): T? = (this as? UiState.Content<T>)?.value
