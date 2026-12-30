package com.example.core.common

/**
 * Unified 10-state UI model supporting all enterprise lifecycle states.
 */
sealed interface UiState<out T> {
    data object Initial : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Content<T>(val data: T) : UiState<T>
    data class Empty(val message: String, val actionLabel: String? = null) : UiState<Nothing>
    data class Error(val message: String, val recoverable: Boolean = true) : UiState<Nothing>
    data class Offline(val message: String = "অফলাইন মোড সক্রিয়") : UiState<Nothing>
    data class Pending(val message: String) : UiState<Nothing>
    data class Success(val message: String) : UiState<Nothing>
    data class Warning(val message: String) : UiState<Nothing>
    data class Unauthorized(val message: String = "আপনার এই অংশে প্রবেশের অনুমতি নেই") : UiState<Nothing>
}

sealed interface AsyncOperationState {
    data object Idle : AsyncOperationState
    data object Loading : AsyncOperationState
    data class Streaming(val text: String) : AsyncOperationState
    data class Success(val message: String) : AsyncOperationState
    data class Error(val message: String) : AsyncOperationState
}
