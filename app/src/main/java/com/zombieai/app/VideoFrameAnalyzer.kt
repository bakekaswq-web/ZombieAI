package com.zombieai.app

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class VideoAnalysisResult(
    val durationMs: Long,
    val framePaths: List<String>,
    val message: String
)

object VideoFrameAnalyzer {
    suspend fun extract(context: Context, uri: Uri): VideoAnalysisResult = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val paths = mutableListOf<String>()
        try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L
            require(duration > 0L) { "동영상 길이를 확인할 수 없습니다." }

            val folder = File(context.filesDir, "video_frames/${UUID.randomUUID()}")
            require(folder.mkdirs() || folder.isDirectory) { "프레임 저장 폴더를 만들 수 없습니다." }

            val intervalMs = 2_000L
            val maxFrames = 60
            var timeMs = 0L
            var index = 0
            while (timeMs < duration && index < maxFrames) {
                val bitmap = retriever.getFrameAtTime(
                    timeMs * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                if (bitmap != null) {
                    val file = File(folder, "frame_${index.toString().padStart(3, '0')}.jpg")
                    FileOutputStream(file).use { output ->
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)) {
                            "프레임 JPEG 저장에 실패했습니다."
                        }
                    }
                    paths += file.absolutePath
                    bitmap.recycle()
                }
                index++
                timeMs += intervalMs
            }
            VideoAnalysisResult(
                durationMs = duration,
                framePaths = paths,
                message = "${paths.size}개 프레임 추출 완료"
            )
        } finally {
            retriever.release()
        }
    }
}
