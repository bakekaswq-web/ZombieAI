package com.zombieai.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val LABEL_PREFS = "zombie_ai_labels"
private val frameLabelNames = listOf("인간", "좀비", "스위치", "감옥", "기타")

@Composable
fun FrameLabelingCard(
    framePaths: List<String>,
    frameMapNames: Map<String, String>
) {
    val context = LocalContext.current
    val labels = remember { mutableStateMapOf<String, String>() }
    var loaded by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val frames = JSONArray()
            framePaths.forEach { path ->
                labels[path]?.let { label ->
                    frames.put(JSONObject().apply {
                        put("image_path", path)
                        put("label", label)
                        put("map", frameMapNames[path].orEmpty())
                    })
                }
            }
            val output = JSONObject().apply {
                put("format", "ZombieAI-Dataset")
                put("version", 1)
                put("frames", frames)
            }
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                writer.write(output.toString(2))
            } ?: error("파일을 열 수 없습니다.")
        }.onSuccess { exportMessage = "JSON 데이터셋 내보내기 완료" }
            .onFailure { exportMessage = "내보내기 오류: ${it.message ?: "알 수 없는 오류"}" }
    }

    LaunchedEffect(framePaths) {
        loaded = false
        val prefs = context.getSharedPreferences(LABEL_PREFS, Context.MODE_PRIVATE)
        framePaths.forEach { path -> prefs.getString(path, null)?.let { labels[path] = it } }
        loaded = true
    }

    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("프레임 인식 및 라벨링", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("추출된 프레임을 확인하고 인간·좀비·맵 요소를 직접 지정합니다.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabelStat("전체", framePaths.size)
                LabelStat("분류 완료", framePaths.count { labels.containsKey(it) })
            }
            if (framePaths.isEmpty()) {
                Text("먼저 플레이 영상을 불러와 프레임을 추출해 주세요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!loaded && framePaths.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(framePaths, key = { it }) { path ->
                    Card(Modifier.width(245.dp), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FramePreview(path)
                            Text(File(path).name, style = MaterialTheme.typography.labelSmall)
                            Text("대상 분류", fontWeight = FontWeight.Bold)
                            frameLabelNames.chunked(2).forEach { group ->
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    group.forEach { name ->
                                        FilterChip(
                                            selected = labels[path] == name,
                                            onClick = {
                                                labels[path] = name
                                                context.getSharedPreferences(LABEL_PREFS, Context.MODE_PRIVATE)
                                                    .edit().putString(path, name).apply()
                                            },
                                            label = { Text(name, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                            Text(labels[path]?.let { "분류 완료: $it" } ?: "아직 분류하지 않음", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            Button(onClick = { exportLauncher.launch("zombie_ai_dataset.json") }, enabled = labels.keys.any { it in framePaths }, modifier = Modifier.fillMaxWidth()) {
                Text("학습 데이터셋 JSON 내보내기")
            }
            if (exportMessage.isNotBlank()) Text(exportMessage, color = MaterialTheme.colorScheme.primary)
            Text("현재는 사람이 직접 라벨을 지정하는 단계입니다. 자동 객체 인식은 아직 연결되지 않았습니다.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FramePreview(path: String) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
    }
    if (bitmap != null) {
        Image(bitmap!!.asImageBitmap(), "학습 프레임", Modifier.fillMaxWidth().height(130.dp))
    } else {
        Box(Modifier.fillMaxWidth().height(130.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

@Composable
private fun LabelStat(title: String, count: Int) {
    Surface(shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text("$title $count", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium)
    }
}
