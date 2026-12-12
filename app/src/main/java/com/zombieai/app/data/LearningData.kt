package com.zombieai.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class PlayerRole(val label: String) {
    HUMAN("인간"), ZOMBIE("좀비"), COMMON("공통")
}

data class LearningItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String = "",
    val role: PlayerRole = PlayerRole.COMMON,
    val mapName: String = "",
    val notes: String = "",
    val videoDurationMs: Long = 0L,
    val framePaths: List<String> = emptyList(),
    val sourceVideoName: String = ""
)

fun encodeItems(items: List<LearningItem>): String = JSONArray().apply {
    items.forEach { item ->
        put(JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("url", item.url)
            put("role", item.role.name)
            put("mapName", item.mapName)
            put("notes", item.notes)
            put("videoDurationMs", item.videoDurationMs)
            put("sourceVideoName", item.sourceVideoName)
            put("framePaths", JSONArray(item.framePaths))
        })
    }
}.toString()

fun decodeItems(raw: String): List<LearningItem> = runCatching {
    val array = JSONArray(raw)
    (0 until array.length()).map { index ->
        val obj = array.getJSONObject(index)
        val pathsJson = obj.optJSONArray("framePaths")
        val paths = if (pathsJson == null) emptyList() else {
            (0 until pathsJson.length()).map { pathIndex -> pathsJson.optString(pathIndex) }
        }
        LearningItem(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            title = obj.optString("title"),
            url = obj.optString("url"),
            role = runCatching { PlayerRole.valueOf(obj.optString("role")) }.getOrDefault(PlayerRole.COMMON),
            mapName = obj.optString("mapName"),
            notes = obj.optString("notes"),
            videoDurationMs = obj.optLong("videoDurationMs", 0L),
            framePaths = paths,
            sourceVideoName = obj.optString("sourceVideoName")
        )
    }
}.getOrDefault(emptyList())
