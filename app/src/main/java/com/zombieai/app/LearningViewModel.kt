package com.zombieai.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zombieai.app.data.LearningItem
import com.zombieai.app.data.LearningRepository
import com.zombieai.app.data.PlayerRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LearningViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LearningRepository(application)
    private val _items = MutableStateFlow<List<LearningItem>>(emptyList())
    val items: StateFlow<List<LearningItem>> = _items.asStateFlow()
    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    init { viewModelScope.launch { repository.items.collect { _items.value = it } } }

    fun add(
        title: String,
        url: String,
        role: PlayerRole,
        mapName: String,
        notes: String,
        analysis: VideoAnalysisResult? = null,
        sourceVideoName: String = ""
    ): Boolean {
        val cleanUrl = url.trim()
        if (title.isBlank()) { _message.value = "자료 제목을 입력해 주세요."; return false }
        if (cleanUrl.isNotBlank() && !isYoutubeUrl(cleanUrl)) {
            _message.value = "YouTube 주소를 확인해 주세요."; return false
        }
        val item = LearningItem(
            title = title.trim(), url = cleanUrl, role = role,
            mapName = mapName.trim(), notes = notes.trim(),
            videoDurationMs = analysis?.durationMs ?: 0L,
            framePaths = analysis?.framePaths.orEmpty(),
            sourceVideoName = sourceVideoName
        )
        save(listOf(item) + _items.value)
        _message.value = if (analysis != null) {
            "학습 자료와 ${analysis.framePaths.size}개 분석 프레임을 저장했습니다."
        } else {
            "학습 자료를 기기에 저장했습니다."
        }
        return true
    }

    fun delete(id: String) {
        save(_items.value.filterNot { it.id == id })
        _message.value = "자료를 삭제했습니다."
    }

    private fun save(updated: List<LearningItem>) {
        _items.update { updated }
        viewModelScope.launch { repository.replace(updated) }
    }

    private fun isYoutubeUrl(url: String): Boolean =
        url.startsWith("https://www.youtube.com/", true) ||
            url.startsWith("https://youtu.be/", true) ||
            url.startsWith("https://m.youtube.com/", true)
}
