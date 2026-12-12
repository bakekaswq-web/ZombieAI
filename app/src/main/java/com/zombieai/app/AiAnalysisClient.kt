package com.zombieai.app

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Sends explicitly selected frames to the user's own HTTPS analysis server. */
data class AiAnalysisResult(val analysisId: Long, val displayText: String)

object AiAnalysisClient {
    fun analyzeFrame(serverUrl: String, imagePath: String): AiAnalysisResult = postFrames(serverUrl, listOf(imagePath), "live")

    fun analyzeVideo(serverUrl: String, imagePaths: List<String>): AiAnalysisResult {
        require(imagePaths.isNotEmpty()) { "먼저 동영상 프레임을 추출해 주세요." }
        // Limit cost and request size. Sample evenly from the extracted frames.
        val selected = if (imagePaths.size <= 8) imagePaths else
            (0 until 8).map { i -> imagePaths[(i * (imagePaths.size - 1)) / 7] }
        return postFrames(serverUrl, selected, "video")
    }

    fun sendFeedback(serverUrl: String, analysisId: Long, outcome: String) {
        require(outcome == "good" || outcome == "bad")
        val base = serverUrl.trim().trimEnd('/')
        require(base.startsWith("https://")) { "서버 주소는 https://로 시작해야 합니다." }
        val connection = (URL("$base/memory/feedback").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 10_000; readTimeout = 15_000; doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            val body = JSONObject().put("analysis_id", analysisId).put("outcome", outcome).put("note", "앱에서 사용자 평가").toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode !in 200..299) throw IllegalStateException("피드백 저장 실패 (${connection.responseCode})")
        } finally { connection.disconnect() }
    }

    private fun postFrames(serverUrl: String, paths: List<String>, source: String): AiAnalysisResult {
        val base = serverUrl.trim().trimEnd('/')
        require(base.startsWith("https://")) { "서버 주소는 https://로 시작해야 합니다." }
        val frames = JSONArray()
        paths.forEachIndexed { index, path ->
            val file = File(path)
            require(file.isFile && file.length() > 0L) { "프레임 파일을 찾을 수 없습니다: $path" }
            require(file.length() <= 8L * 1024L * 1024L) { "이미지가 너무 큽니다." }
            frames.put(JSONObject().put("image_base64", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)).put("index", index))
        }
        val payload = JSONObject().put("source", source).put("frames", frames)
        val connection = (URL("$base/analyze/frames").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(body).optString("detail") }.getOrNull().orEmpty()
                throw IllegalStateException(detail.ifBlank { "서버 오류 ($code)" })
            }
            val result = JSONObject(body)
            val display = buildString {
                appendLine(result.optString("summary", "분석이 완료되었습니다."))
                val role = result.optString("player_role", "unknown")
                val map = result.optString("map_name", "unknown")
                appendLine("역할: ${roleLabel(role)} · 맵: $map")
                val elements = result.optJSONArray("visible_elements") ?: JSONArray()
                if (elements.length() > 0) {
                    append("화면 요소: ")
                    append((0 until elements.length()).map { elements.optString(it) }.joinToString(", "))
                    appendLine()
                }
                val actions = result.optJSONArray("suggested_decisions") ?: JSONArray()
                if (actions.length() > 0) {
                    appendLine("판단 제안:")
                    for (i in 0 until actions.length()) appendLine("• ${actions.optString(i)}")
                }
                val confidence = result.optDouble("confidence", 0.0)
                append("인식 신뢰도: ${(confidence * 100).toInt().coerceIn(0, 100)}%")
                appendLine("\n※ 화면 인식은 틀릴 수 있으므로 실제 게임 상태와 비교해 확인하세요.")
            }
            return AiAnalysisResult(result.optLong("analysis_id", -1L), display)
        } finally {
            connection.disconnect()
        }
    }

    private fun roleLabel(role: String): String = when (role.lowercase()) {
        "human" -> "인간"
        "zombie" -> "좀비"
        "common" -> "공통"
        else -> "판별 불가"
    }
}
