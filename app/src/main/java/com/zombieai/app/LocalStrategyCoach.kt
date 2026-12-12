package com.zombieai.app

import android.graphics.BitmapFactory
import com.zombieai.app.data.PlayerRole
import java.io.File

/** Offline rule-based coach. It deliberately does not claim to recognize game entities. */
object LocalStrategyCoach {
    fun analyze(paths: List<String>, role: PlayerRole, mapName: String, source: String): String {
        require(paths.isNotEmpty()) { "분석할 화면 프레임이 없습니다." }
        val readable = paths.mapNotNull { path ->
            val file = File(path)
            if (!file.isFile || file.length() <= 0L) return@mapNotNull null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) bounds.outWidth to bounds.outHeight else null
        }
        val avgWidth = if (readable.isEmpty()) 0 else readable.map { it.first }.average().toInt()
        val avgHeight = if (readable.isEmpty()) 0 else readable.map { it.second }.average().toInt()
        val advice = when (role) {
            PlayerRole.HUMAN -> listOf(
                "스위치가 목표인 상황에서는 팀원과 목표를 나눠 세 곳을 효율적으로 진행하세요.",
                "좀비가 가까워지면 주변 장애물과 탈출 경로를 먼저 확인하고, 무리하게 교전하지 마세요.",
                "활을 사용할 수 있는 상황에서는 조준 시간을 확보하고, 구조가 필요한 팀원이 있는지도 살피세요."
            )
            PlayerRole.ZOMBIE -> listOf(
                "인간의 이동 경로와 목표 지점을 예상해 출구나 좁은 통로를 지키는 전략을 고려하세요.",
                "한 명만 계속 쫓기보다 팀원과 접근 방향을 나눠 도주 경로를 제한하세요.",
                "인간이 구조나 스위치 목표에 집중하는 순간을 관찰하고 무리한 추격은 피하세요."
            )
            PlayerRole.COMMON -> listOf(
                "먼저 현재 역할과 승리 목표를 확인한 뒤 움직임을 결정하세요.",
                "맵의 통로·장애물·목표물 위치를 익혀 다음 이동 경로를 미리 정하세요.",
                "상황이 바뀌면 기존 계획을 고집하지 말고 팀원 위치와 남은 목표를 다시 확인하세요."
            )
        }
        return buildString {
            appendLine("[기기 내 기본 분석 완료]")
            appendLine("자료: $source")
            appendLine("역할: ${role.label} · 맵: ${mapName.ifBlank { "미지정" }}")
            appendLine("읽을 수 있는 프레임: ${readable.size}/${paths.size}")
            if (readable.isNotEmpty()) appendLine("평균 프레임 크기: ${avgWidth}×${avgHeight}")
            appendLine()
            appendLine("[전략 코칭]")
            advice.forEachIndexed { index, text -> appendLine("${index + 1}. $text") }
            appendLine()
            append("이 결과는 프레임 파일과 선택한 역할을 바탕으로 한 규칙형 조언입니다. 화면 속 캐릭터·스위치·상황을 실제로 인식한 결과는 아닙니다.")
        }
    }
}
