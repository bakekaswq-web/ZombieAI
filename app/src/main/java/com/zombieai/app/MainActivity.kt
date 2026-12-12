package com.zombieai.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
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
    var aiServerUrl by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var aiResult by remember { mutableStateOf("") }
    var aiAnalysisId by remember { mutableLongStateOf(-1L) }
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
                        Text("AI 화면 분석 연결 · v2.0", style = MaterialTheme.typography.labelSmall)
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
                    AiAnalysisCard(
                        serverUrl = aiServerUrl,
                        onServerUrlChange = { aiServerUrl = it },
                        busy = aiBusy,
                        result = aiResult,
                        analysisId = aiAnalysisId,
                        canAnalyzeLive = captureState.latestFramePath.isNotBlank(),
                        canAnalyzeVideo = analysisResult?.framePaths?.isNotEmpty() == true,
                        onAnalyzeLive = {
                            aiBusy = true; aiResult = "AI 서버에 화면을 보내 분석 중..."
                            scope.launch {
                                runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    AiAnalysisClient.analyzeFrame(aiServerUrl, captureState.latestFramePath)
                                } }.onSuccess { aiResult = it.displayText; aiAnalysisId = it.analysisId }.onFailure { aiResult = "분석 실패: ${it.message ?: "연결 오류"}" }
                                aiBusy = false
                            }
                        },
                        onFeedback = { outcome ->
                            val id = aiAnalysisId
                            scope.launch {
                                runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    AiAnalysisClient.sendFeedback(aiServerUrl, id, outcome)
                                } }.onSuccess { aiResult += "\n평가가 서버에 저장되었습니다." }
                                    .onFailure { aiResult += "\n평가 저장 실패: ${it.message}" }
                            }
                        },
                        onAnalyzeVideo = {
                            val paths = analysisResult?.framePaths.orEmpty()
                            aiBusy = true; aiResult = "영상 프레임을 AI 서버로 보내 분석 중..."
                            scope.launch {
                                runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    AiAnalysisClient.analyzeVideo(aiServerUrl, paths)
                                } }.onSuccess { aiResult = it.displayText; aiAnalysisId = it.analysisId }.onFailure { aiResult = "분석 실패: ${it.message ?: "연결 오류"}" }
                                aiBusy = false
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
                            StatusLine("게임 요소 자동 인식 및 전략 분석", true)
                            StatusLine("경험 결과 기반 전략 갱신", false)
                            StatusLine("게임 자동 조작", false)
                            Text("AI 분석은 사용자가 입력한 HTTPS 서버로 선택한 프레임을 전송할 때만 실행됩니다. 이 버전은 화면 분석·전략 제안 단계이며 게임을 자동 조작하지 않습니다.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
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
private fun AiAnalysisCard(
    serverUrl: String,
    onServerUrlChange: (String) -> Unit,
    busy: Boolean,
    result: String,
    analysisId: Long,
    canAnalyzeLive: Boolean,
    canAnalyzeVideo: Boolean,
    onAnalyzeLive: () -> Unit,
    onAnalyzeVideo: () -> Unit,
    onFeedback: (String) -> Unit
) {
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("AI 화면 인식 · 전략 판단", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("직접 운영하는 HTTPS AI 서버 주소를 입력하세요. API 키는 앱에 넣지 않고 서버에만 보관합니다.")
            OutlinedTextField(
                value = serverUrl,
                onValueChange = onServerUrlChange,
                label = { Text("AI 서버 주소 (https://...)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
            Button(onClick = onAnalyzeLive, enabled = !busy && canAnalyzeLive && serverUrl.startsWith("https://"), modifier = Modifier.fillMaxWidth()) {
                Text(if (busy) "AI 분석 중..." else "최근 실시간 화면 분석")
            }
            Button(onClick = onAnalyzeVideo, enabled = !busy && canAnalyzeVideo && serverUrl.startsWith("https://"), modifier = Modifier.fillMaxWidth()) {
                Text("추출한 영상 프레임 AI 분석")
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (result.isNotBlank()) Text(result, style = MaterialTheme.typography.bodyMedium)
            if (analysisId > 0L) {
                Text("이 분석이 실제 화면과 맞았나요? 평가를 저장하면 서버에 기록되어 이후 전략 검토에 활용할 수 있습니다.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onFeedback("good") }) { Text("도움 됨") }
                    Button(onClick = { onFeedback("bad") }) { Text("틀림") }
                }
            }
            Text("분석 결과는 참고용입니다. 이 기능은 게임 입력을 자동 실행하지 않습니다. 화면에 개인정보나 채팅이 보이지 않도록 확인하세요.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
