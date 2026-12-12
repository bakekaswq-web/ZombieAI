
package com.zombieai.app

import android.graphics.Bitmap
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CoachRole {
    HUMAN, ZOMBIE, COMMON
}

data class FrameAnalysis(
    val width: Int,
    val height: Int,
    val brightness: Float,
    val visualChange: Float,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class CoachEvent(
    val type: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class CoachReport(
    val totalFrames: Int,
    val totalEvents: Int,
    val role: String,
    val map: String,
    val observations: List<String>,
    val recommendations: List<String>,
    val generatedAt: String
)

object V4CoachEngine {

    private var previousSamples: IntArray? = null
    private val events = mutableListOf<CoachEvent>()
    private val analyses = mutableListOf<FrameAnalysis>()

    private const val MAX_HISTORY = 500

    @Synchronized
    fun analyzeFrame(bitmap: Bitmap): FrameAnalysis {
        val width = bitmap.width
        val height = bitmap.height
        val samples = samplePixels(bitmap)

        val brightness =
            samples.average().toFloat() / 255f

        val previous = previousSamples

        val change = if (previous == null || previous.size != samples.size) {
            0f
        } else {
            samples.indices.map {
                kotlin.math.abs(samples[it] - previous[it])
            }.average().toFloat() / 255f
        }

        previousSamples = samples

        val message = when {
            previous == null ->
                "화면 분석을 시작했어. 게임 상황을 관찰 중이야."

            change > 0.22f ->
                "화면 변화가 커. 주변 상황과 이동 경로를 다시 확인해."

            change > 0.10f ->
                "화면에 변화가 감지됐어. 목표와 팀원 위치를 확인해."

            brightness < 0.15f ->
                "화면이 어두워. 주변 환경을 확인해."

            else ->
                "화면 변화가 크지 않아. 현재 목표를 유지하면서 주변을 살펴봐."
        }

        val result = FrameAnalysis(
            width = width,
            height = height,
            brightness = brightness,
            visualChange = change,
            message = message
        )

        analyses.add(result)

        if (analyses.size > MAX_HISTORY) {
            analyses.removeAt(0)
        }

        return result
    }

    private fun samplePixels(bitmap: Bitmap): IntArray {
        val gridX = 16
        val gridY = 16
        val result = IntArray(gridX * gridY)

        var index = 0

        for (y in 0 until gridY) {
            for (x in 0 until gridX) {
                val px = ((x + 0.5f) * bitmap.width / gridX)
                    .toInt().coerceIn(0, bitmap.width - 1)

                val py = ((y + 0.5f) * bitmap.height / gridY)
                    .toInt().coerceIn(0, bitmap.height - 1)

                val color = bitmap.getPixel(px, py)

                val red = (color shr 16) and 0xff
                val green = (color shr 8) and 0xff
                val blue = color and 0xff

                result[index++] =
                    (red * 299 + green * 587 + blue * 114) / 1000
            }
        }

        return result
    }

    fun strategy(
        role: CoachRole,
        map: String,
        situation: String = ""
    ): List<String> {

        val advice = when (role) {
            CoachRole.HUMAN -> listOf(
                "팀원과 떨어져 고립되지 않도록 해.",
                "목표를 진행하기 전에 주변 통로를 확인해.",
                "위험한 상황에서는 안전한 이동 경로를 우선해.",
                "스위치 진행 상황을 팀원과 공유해."
            )

            CoachRole.ZOMBIE -> listOf(
                "현재 팀원들의 위치와 전체 상황을 확인해.",
                "한 방향만 보지 말고 주변 이동 흐름을 관찰해.",
                "무리하게 움직이기보다 팀 전체의 위치를 고려해.",
                "상대의 이동 경로와 목표 진행 상황을 파악해."
            )

            CoachRole.COMMON -> listOf(
                "현재 승리 조건을 먼저 확인해.",
                "맵의 출입구와 주요 목표 위치를 파악해.",
                "팀원과 상황을 공유해.",
                "상황이 바뀌면 기존 계획을 조정해."
            )
        }

        val mapAdvice = when {
            map.isBlank() ->
                "맵이 확인되지 않았어. 맵을 선택하면 전략을 구분할 수 있어."

            else ->
                "$map 맵 기준으로 전략을 적용하고 있어."
        }

        return listOf(mapAdvice) + advice +
            if (situation.isNotBlank()) {
                listOf("현재 상황: $situation")
            } else {
                emptyList()
            }
    }

    @Synchronized
    fun addEvent(type: String, detail: String) {
        events.add(CoachEvent(type, detail))

        if (events.size > MAX_HISTORY) {
            events.removeAt(0)
        }
    }

    @Synchronized
    fun createReport(
        role: CoachRole,
        map: String
    ): CoachReport {

        val observations = mutableListOf<String>()

        if (analyses.isNotEmpty()) {
            val averageChange =
                analyses.map { it.visualChange }.average()

            val averageBrightness =
                analyses.map { it.brightness }.average()

            observations.add("분석한 프레임: ${analyses.size}개")

            observations.add(
                "평균 화면 변화량: ${"%.1f".format(Locale.KOREA, averageChange * 100)}%"
            )

            observations.add(
                "평균 화면 밝기: ${"%.1f".format(Locale.KOREA, averageBrightness * 100)}%"
            )
        } else {
            observations.add("분석된 화면 프레임이 없어.")
        }

        observations.add("기록된 이벤트: ${events.size}개")

        events.takeLast(10).forEach {
            observations.add("${it.type}: ${it.detail}")
        }

        return CoachReport(
            totalFrames = analyses.size,
            totalEvents = events.size,
            role = role.name,
            map = map.ifBlank { "미지정" },
            observations = observations,
            recommendations = strategy(role, map),
            generatedAt = SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss",
                Locale.KOREA
            ).format(Date())
        )
    }

    @Synchronized
    fun saveReport(report: CoachReport, directory: File): File {
        if (!directory.exists()) {
            directory.mkdirs()
        }

        val file = File(
            directory,
            "ZombieAI_Report_${System.currentTimeMillis()}.txt"
        )

        file.writeText(
            buildString {
                appendLine("ZombieAI v4.0 플레이 분석 리포트")
                appendLine("생성 시간: ${report.generatedAt}")
                appendLine("역할: ${report.role}")
                appendLine("맵: ${report.map}")
                appendLine("분석 프레임: ${report.totalFrames}")
                appendLine("기록 이벤트: ${report.totalEvents}")
                appendLine()
                appendLine("[관찰 결과]")

                report.observations.forEach {
                    appendLine("- $it")
                }

                appendLine()
                appendLine("[추천 전략]")

                report.recommendations.forEach {
                    appendLine("- $it")
                }

                appendLine()
                appendLine(
                    "주의: 화면 변화량은 시각적 변화 측정이며 캐릭터나 스위치를 인식한 결과가 아닙니다."
                )
            },
            Charsets.UTF_8
        )

        return file
    }

    @Synchronized
    fun resetSession() {
        previousSamples = null
        events.clear()
        analyses.clear()
    }
}
