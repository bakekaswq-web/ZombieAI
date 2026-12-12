package com.zombieai.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.util.Locale
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zombieai.app.data.LearningItem
import com.zombieai.app.data.PlayerRole
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ZombieAiApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZombieAiApp(vm: LearningViewModel = viewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allItems by vm.items.collectAsState()
    val message by vm.message.collectAsState()
    val captureState by LiveCaptureState.state.collectAsState()
    val projectionManager = remember(context) {
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(PlayerRole.HUMAN) }
    var mapName by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var extracting by remember { mutableStateOf(false) }
    var frameCount by remember { mutableIntStateOf(0) }
    var videoDuration by remember { mutableLongStateOf(0L) }
    var videoMessage by remember { mutableStateOf("") }
    var sourceVideoName by remember { mutableStateOf("") }
    var analysisResult by remember { mutableStateOf<VideoAnalysisResult?>(null) }
    var localBusy by remember { mutableStateOf(false) }
    var localResult by remember { mutableStateOf("") }
    var mistakeType by remember { mutableStateOf("추격 판단") }
    var mistakeNote by remember { mutableStateOf("") }
    var reportText by remember { mutableStateOf("") }
    var voiceEnabled by remember { mutableStateOf(true) }
    val tts = remember(context) { TextToSpeech(context) { status -> if (status == TextToSpeech.SUCCESS) { /* initialized below on use */ } } }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        sourceVideoName = displayName(context, uri)
        extracting = true
        videoMessage = "동영상을 분석하는 중..."
        scope.launch {
            runCatching { VideoFrameAnalyzer.extract(context, uri) }
                .onSuccess { result ->
                    analysisResult = result
                    frameCount = result.framePaths.size
                    videoDuration = result.durationMs
                    videoMessage = result.message
                }
                .onFailure { error ->
                    analysisResult = null
                    frameCount = 0
                    videoDuration = 0L
                    videoMessage = "분석 실패: ${error.message ?: "동영상을 읽을 수 없습니다."}"
                }
            extracting = false
        }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val permissionData = result.data
        if (result.resultCode == Activity.RESULT_OK && permissionData != null) {
            val serviceIntent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_PERMISSION_DATA, permissionData)
            }
            ContextCompat.startForegroundService(context, serviceIntent)
        } else {
            LiveCaptureState.failed("화면 캡처 권한이 취소되었습니다.")
        }
    }

    val filteredItems = allItems.filter { item ->
        query.isBlank() || listOf(item.title, item.url, item.mapName, item.notes, item.role.label, item.sourceVideoName)
            .any { it.contains(query, ignoreCase = true) }
    }

    MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme(
        primary = Color(0xFF9BD7B2), secondary = Color(0xFFB9C7FF),
        background = Color(0xFF101411), surface = Color(0xFF1A211C)
    )) {
        Scaffold(topBar = {
            TopAppBar(title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SmartToy, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Zombie AI", fontWeight = FontWeight.Bold)
                        Text("오프라인 전략 코치 · v3.1", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface))
        }) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("학습 데이터 보관함", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("등록한 영상과 메모를 인간·좀비·맵별로 휴대폰에 저장합니다.")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatChip("전체", allItems.size.toString())
                                StatChip("인간", allItems.count { it.role == PlayerRole.HUMAN }.toString())
                                StatChip("좀비", allItems.count { it.role == PlayerRole.ZOMBIE }.toString())
                            }
                        }
                    }
                }
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("학습 자료 등록", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            OutlinedTextField(title, { title = it }, label = { Text("자료 제목") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(url, { url = it }, label = { Text("YouTube 링크 (선택)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                            if (url.startsWith("https://www.youtube.com/") || url.startsWith("https://youtu.be/") || url.startsWith("https://m.youtube.com/")) {
                                Button(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }, modifier = Modifier.fillMaxWidth()) { Text("YouTube 영상 열기") }
                                Text("YouTube 링크는 학습 참고자료로 저장돼. 영상 프레임을 실제 추출하려면 기기에 있는 동영상 파일을 아래에서 선택해야 해.", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PlayerRole.values().forEach { candidate ->
                                    FilterChip(selected = role == candidate, onClick = { role = candidate }, label = { Text(candidate.label) })
                                }
                            }
                            OutlinedTextField(mapName, { mapName = it }, label = { Text("맵 이름 (선택)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(notes, { notes = it }, label = { Text("관찰한 행동·전략 메모") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                            Button(onClick = {
                                if (vm.add(title, url, role, mapName, notes, analysisResult, sourceVideoName)) {
                                    title = ""; url = ""; mapName = ""; notes = ""; role = PlayerRole.HUMAN
                                    analysisResult = null; sourceVideoName = ""; frameCount = 0; videoDuration = 0L; videoMessage = ""
                                }
                            }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("자료 저장")
                            }
                            if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                item {
                    ScreenCaptureCard(
                        state = captureState,
                        onStart = { screenCaptureLauncher.launch(projectionManager.createScreenCaptureIntent()) },
                        onStop = {
                            context.startService(Intent(context, ScreenCaptureService::class.java).apply {
                                action = ScreenCaptureService.ACTION_STOP
                            })
                        }
                    )
                }
                item {
                    LocalCoachCard(
                        role = role,
                        mapName = mapName,
                        busy = localBusy,
                        result = localResult,
                        canAnalyzeLive = captureState.latestFramePath.isNotBlank(),
                        canAnalyzeVideo = analysisResult?.framePaths?.isNotEmpty() == true,
                        onAnalyzeLive = {
                            localBusy = true
                            scope.launch {
                                localResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    LocalStrategyCoach.analyze(
                                        listOf(captureState.latestFramePath), role, mapName,
                                        "실시간 캡처 ${captureState.frameCount}장"
                                    )
                                }
                                localBusy = false
                            }
                        },
                        onAnalyzeVideo = {
                            localBusy = true
                            val paths = analysisResult?.framePaths.orEmpty()
                            scope.launch {
                                localResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    LocalStrategyCoach.analyze(paths, role, mapName,
                                        "영상 ${sourceVideoName.ifBlank { "선택한 동영상" }} · ${videoDuration / 1000}초")
                                }
                                localBusy = false
                            }
                        }
                    )
                }
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("영상 프레임 분석", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("플레이 영상을 선택하면 2초 간격으로 최대 60개 화면을 추출해 앱 내부 저장소에 JPEG로 저장합니다.")
                            Button(onClick = { videoPicker.launch("video/*") }, enabled = !extracting, modifier = Modifier.fillMaxWidth()) {
                                Text(if (extracting) "프레임 추출 중..." else "동영상 불러오기")
                            }
                            if (extracting) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if (sourceVideoName.isNotBlank()) Text("선택한 영상: $sourceVideoName", style = MaterialTheme.typography.bodySmall)
                            if (videoMessage.isNotBlank()) Text(videoMessage, color = if (analysisResult != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                            if (frameCount > 0) {
                                Text("추출된 프레임: ${frameCount}개")
                                Text("영상 길이: ${videoDuration / 1000}초")
                                Text("분석 결과는 위의 자료 저장 버튼으로 기존 학습 자료 목록에 연결됩니다.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("기능 상태", fontWeight = FontWeight.Bold)
                            StatusLine("로컬 자료 및 YouTube 영상 프레임 추출", true)
                            StatusLine("역할·맵 분류 및 검색", true)
                            StatusLine("실시간 화면 캡처 및 로컬 프레임 저장", true)
                            StatusLine("오프라인 기본 전략 코칭", true)
                            StatusLine("캐릭터·스위치 자동 인식", false)
                            StatusLine("경험 결과 자동 학습", false)
                            StatusLine("게임 자동 조작", false)
                            Text("이 버전은 서버·API 키 없이 기기 안에서 기본 전략을 제안합니다. 프레임의 밝기와 크기 같은 기초 정보만 확인하며 캐릭터·스위치 자동 인식은 아직 지원하지 않습니다. 게임을 자동 조작하지 않습니다.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item {
                    MapStrategyCard(role = role, mapName = mapName, onMap = { mapName = it })
                }
                item {
                    MistakeReportCard(
                        mistakeType = mistakeType, onType = { mistakeType = it },
                        note = mistakeNote, onNote = { mistakeNote = it },
                        report = reportText,
                        onSave = {
                            val note = "실수 유형: $mistakeType\n상황 메모: ${mistakeNote.ifBlank { "메모 없음" }}\n역할: ${role.label}\n맵: ${mapName.ifBlank { "미지정" }}"
                            if (vm.add("플레이 기록 ${System.currentTimeMillis()}", "", role, mapName, note)) {
                                reportText = "기록을 저장했어. 누적 기록 ${allItems.size + 1}개를 바탕으로 다음 리포트에 참고할 수 있어."
                                mistakeNote = ""
                            }
                        },
                        onReport = {
                            val records = allItems.filter { it.notes.contains("실수 유형:") }
                            val grouped = records.groupingBy { it.notes.substringAfter("실수 유형:").substringBefore("\n").trim() }.eachCount()
                            reportText = buildString {
                                appendLine("[플레이 분석 리포트]")
                                appendLine("저장 자료: ${allItems.size}개 · 플레이 기록: ${records.size}개")
                                appendLine("역할: ${role.label} · 맵: ${mapName.ifBlank { "미지정 맵" }}")
                                if (grouped.isEmpty()) appendLine("아직 실수 기록이 없어. 플레이 후 실수 기록을 추가해 줘.")
                                else grouped.forEach { (type, count) -> appendLine("$type: ${count}회") }
                                append("이 리포트는 직접 기록한 내용을 집계한 것이며, 자동 승률 측정 결과는 아니야.")
                            }
                        }
                    )
                }
                item {
                    Button(onClick = {
                        val text = reportText.ifBlank { localResult.ifBlank { "역할 ${role.label}, 맵 ${mapName.ifBlank { "미지정" }}. 먼저 주변 경로와 목표를 확인해." } }
                        tts.language = Locale.KOREAN
                        tts.speak(text.take(1200), TextToSpeech.QUEUE_FLUSH, null, "zombieai-coach")
                    }, modifier = Modifier.fillMaxWidth()) { Text("AI 음성 코치로 읽어주기") }
                    Text("Android 내장 음성 합성을 사용하므로 별도 API 결제는 필요하지 않아. 음성 데이터 설치 여부에 따라 오프라인 지원이 달라질 수 있어.", style = MaterialTheme.typography.bodySmall)
                }
                item { OutlinedTextField(query, { query = it }, label = { Text("저장된 자료 검색") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                item { Text("저장된 자료 (${filteredItems.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                if (filteredItems.isEmpty()) item { Text(if (allItems.isEmpty()) "아직 저장된 자료가 없습니다." else "검색 결과가 없습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(filteredItems, key = { it.id }) { entry -> LearningItemCard(entry) { vm.delete(entry.id) } }
            }
        }
    }
}

@Composable
private fun LocalCoachCard(
    role: PlayerRole,
    mapName: String,
    busy: Boolean,
    result: String,
    canAnalyzeLive: Boolean,
    canAnalyzeVideo: Boolean,
    onAnalyzeLive: () -> Unit,
    onAnalyzeVideo: () -> Unit
) {
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("오프라인 전략 코치", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("서버나 유료 API 없이 작동합니다. 위의 학습 자료 등록에서 역할과 맵을 선택한 뒤 분석하세요.")
            Text("분석 역할: ${role.label} · 맵: ${mapName.ifBlank { "미지정" }}", style = MaterialTheme.typography.labelLarge)
            Button(onClick = onAnalyzeLive, enabled = !busy && canAnalyzeLive, modifier = Modifier.fillMaxWidth()) {
                Text(if (busy) "기기에서 분석 중..." else "최근 실시간 화면 코칭")
            }
            Button(onClick = onAnalyzeVideo, enabled = !busy && canAnalyzeVideo, modifier = Modifier.fillMaxWidth()) {
                Text("추출한 영상 프레임 코칭")
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (result.isNotBlank()) Text(result, style = MaterialTheme.typography.bodyMedium)
            Text("주의: 현재는 게임 화면의 캐릭터·스위치를 알아보는 비전 AI가 아니라, 선택한 역할과 게임 규칙을 바탕으로 한 기본 코치입니다. 분석은 이 기기 안에서만 처리됩니다.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MapStrategyCard(role: PlayerRole, mapName: String, onMap: (String) -> Unit) {
    val maps = listOf("맵 미지정", "학교", "연구실", "병원", "감옥", "기타")
    val advice = when (role) {
        PlayerRole.HUMAN -> listOf("목표물 진행 전 주변 통로와 퇴로를 확인해.", "팀원과 목표를 나누고 혼자 고립되지 않도록 해.", "위험이 커지면 목표 진행보다 안전한 이동을 우선해.")
        PlayerRole.ZOMBIE -> listOf("좁은 통로와 목표 주변의 이동 흐름을 관찰해.", "팀원과 서로 다른 접근 방향을 맡아 도주 경로를 압박해.", "한 명만 무리하게 쫓기보다 팀 전체 위치를 확인해.")
        PlayerRole.COMMON -> listOf("맵의 출입구와 장애물 위치를 먼저 익혀.", "현재 승리 조건과 남은 목표를 확인해.", "팀원 위치를 확인하고 계획을 상황에 맞게 바꿔.")
    }
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("맵별 전략 지도", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("맵 선택 (맵 이름을 모르면 미지정으로 두면 돼)")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                maps.take(3).forEach { m -> FilterChip(selected = mapName == m || (m == "맵 미지정" && mapName.isBlank()), onClick = { onMap(if (m == "맵 미지정") "" else m) }, label = { Text(m) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                maps.drop(3).forEach { m -> FilterChip(selected = mapName == m, onClick = { onMap(m) }, label = { Text(m) }) }
            }
            Text("${mapName.ifBlank { "미지정 맵" }} · ${role.label} 전략", fontWeight = FontWeight.SemiBold)
            advice.forEachIndexed { i, a -> Text("${i + 1}. $a") }
            Text("현재 맵 이름별 전략 템플릿이야. 실제 맵 지형을 자동으로 파악한 지도는 아니야.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MistakeReportCard(
    mistakeType: String, onType: (String) -> Unit, note: String, onNote: (String) -> Unit,
    report: String, onSave: () -> Unit, onReport: () -> Unit
) {
    val types = listOf("추격 판단", "도주 경로", "스위치 우선순위", "팀원 구조", "목표 분배", "상황 판단")
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("플레이 분석 · 실수 기록", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("실수 유형을 기록하면 기기 안에 저장하고 누적 횟수를 리포트로 보여줘.")
            types.chunked(3).forEach { group -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.forEach { type -> FilterChip(selected = mistakeType == type, onClick = { onType(type) }, label = { Text(type) }) }
            } }
            OutlinedTextField(note, onNote, label = { Text("당시 상황 / 다음에 바꿀 점") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("실수 기록 저장") }
            Button(onClick = onReport, modifier = Modifier.fillMaxWidth()) { Text("누적 플레이 리포트 만들기") }
            if (report.isNotBlank()) Text(report, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ScreenCaptureCard(
    state: LiveCaptureUiState,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val previewBitmap = remember(state.latestFramePath) {
        if (state.latestFramePath.isBlank()) null else runCatching {
            BitmapFactory.decodeFile(
                state.latestFramePath,
                BitmapFactory.Options().apply { inSampleSize = 4 }
            )
        }.getOrNull()
    }
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("실시간 게임 화면 캡처", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("시작을 누른 뒤 Android 화면 공유 창에서 Zombie High School 화면을 선택해 주세요. 약 2초마다 프레임을 JPEG로 저장합니다.")
            Text(state.status, color = if (state.isCapturing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Text("이번 세션 저장 프레임: ${state.frameCount}개", style = MaterialTheme.typography.labelMedium)
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "최근 실시간 캡처 프레임",
                    modifier = Modifier.fillMaxWidth().height(190.dp),
                    contentScale = ContentScale.Fit
                )
                Text("최근 캡처 미리보기", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.sessionDirectory.isNotBlank()) {
                Text("저장 위치: ${state.sessionDirectory}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.isCapturing) {
                Button(onClick = onStop, modifier = Modifier.fillMaxWidth()) { Text("화면 캡처 중지") }
            } else {
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("화면 공유 시작") }
            }
            Text("캡처는 이 기기 안에서만 저장되며 자동 업로드하지 않습니다. 알림의 화면 공유 표시 또는 이 버튼으로 언제든 중지할 수 있습니다.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun displayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) return cursor.getString(0)
    }
    return uri.lastPathSegment ?: "선택한 동영상"
}

@Composable
private fun LearningItemCard(entry: LearningItem, onDelete: () -> Unit) {
    Card(shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.title, fontWeight = FontWeight.Bold)
                Text("${entry.role.label} · ${entry.mapName.ifBlank { "맵 미지정" }}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (entry.url.isNotBlank()) Text(entry.url, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                if (entry.sourceVideoName.isNotBlank()) Text("분석 영상: ${entry.sourceVideoName}", style = MaterialTheme.typography.bodySmall)
                if (entry.framePaths.isNotEmpty()) Text("분석 프레임 ${entry.framePaths.size}개 · 영상 ${entry.videoDurationMs / 1000}초", style = MaterialTheme.typography.bodySmall)
                if (entry.notes.isNotBlank()) Text(entry.notes, style = MaterialTheme.typography.bodySmall)
                Text("상태: 학습 자료로 저장됨 (AI 학습 완료 아님)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "삭제") }
        }
    }
}

@Composable
private fun StatusLine(label: String, implemented: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(if (implemented) "사용 가능" else "준비 중", color = if (implemented) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun StatChip(label: String, value: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text("$label $value", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium)
    }
}
