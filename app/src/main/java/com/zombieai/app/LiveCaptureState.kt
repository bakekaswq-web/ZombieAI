package com.zombieai.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** UI state shared by the foreground capture service and the activity. */
data class LiveCaptureUiState(
    val isCapturing: Boolean = false,
    val frameCount: Int = 0,
    val latestFramePath: String = "",
    val sessionDirectory: String = "",
    val status: String = "화면 캡처 대기 중"
)

object LiveCaptureState {
    private val _state = MutableStateFlow(LiveCaptureUiState())
    val state = _state.asStateFlow()

    fun started(directory: String) {
        _state.value = LiveCaptureUiState(
            isCapturing = true,
            sessionDirectory = directory,
            status = "화면 캡처 중 · 2초 간격"
        )
    }

    fun frameSaved(path: String, count: Int) {
        _state.value = _state.value.copy(
            isCapturing = true,
            frameCount = count,
            latestFramePath = path,
            status = "화면 캡처 중 · ${count}개 저장됨"
        )
    }

    fun stopped(message: String = "화면 캡처가 종료되었습니다.") {
        _state.value = _state.value.copy(isCapturing = false, status = message)
    }

    fun failed(message: String) {
        _state.value = _state.value.copy(isCapturing = false, status = message)
    }
}
