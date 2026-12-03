package com.example.scanner

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.data.model.DetectedCredential
import com.example.data.model.ScanSourceType
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * Spatial text line abstraction used to reconstruct two-column/tabular OCR layouts
 * (such as printed login sheets or router labels) before credential parsing.
 */
data class PositionedOcrLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerY: Float get() = (top + bottom) / 2f
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

/**
 * Structured result returned by [CameraXOcrProcessingService] for a captured CameraX frame or file.
 */
data class CameraXOcrResult(
    val rawText: String,
    val blockCount: Int,
    val lineCount: Int,
    val detectedCredentials: List<DetectedCredential>,
    val processingTimeMs: Long,
    val sourceLabel: String,
    val errorMessage: String? = null
) {
    fun toScanBatchResult(): ScanBatchResult = ScanBatchResult(
        candidates = detectedCredentials,
        rawExtractedText = rawText,
        itemsScanned = 1,
        sourceType = ScanSourceType.CAMERA_SCAN,
        sourceLabel = sourceLabel,
        errorMessage = errorMessage
    )
}

/**
 * Lightweight live viewfinder summary emitted by the throttled CameraX [ImageAnalysis.Analyzer].
 */
data class LiveOcrFrameHint(
    val textLinesDetected: Int = 0,
    val potentialCredentialsCount: Int = 0,
    val detectedServiceHint: String? = null,
    val hasUsernameSignal: Boolean = false,
    val hasPasswordSignal: Boolean = false
)

/**
 * Dedicated on-device OCR service for processing images captured by CameraX
 * (both in-memory [ImageProxy] frames and high-resolution [ImageCapture] files)
 * using ML Kit's Latin Text Recognition and parsing potential usernames and passwords.
 */
class CameraXOcrProcessingService(
    private val context: Context
) {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /**
     * Processes an in-memory CameraX [ImageProxy] (e.g., from ImageCapture.OnImageCapturedCallback
     * or ImageAnalysis) using ML Kit Text Recognition, extracts layout-reconstructed text,
     * and parses potential usernames and passwords. Always closes [imageProxy] safely.
     */
    @OptIn(ExperimentalGetImage::class)
    suspend fun processImageProxy(
        imageProxy: ImageProxy,
        sourceLabel: String = DEFAULT_SOURCE_LABEL
    ): CameraXOcrResult = withContext(Dispatchers.Default) {
        val startMs = SystemClock.elapsedRealtime()
        try {
            val inputImage = imageProxyToInputImage(imageProxy)
                ?: return@withContext CameraXOcrResult(
                    rawText = "",
                    blockCount = 0,
                    lineCount = 0,
                    detectedCredentials = emptyList(),
                    processingTimeMs = SystemClock.elapsedRealtime() - startMs,
                    sourceLabel = sourceLabel,
                    errorMessage = "Unsupported CameraX image frame format."
                )

            val visionText = recognizer.process(inputImage).await()
            buildResultFromVisionText(
                visionText = visionText,
                sourceLabel = sourceLabel,
                elapsedMs = SystemClock.elapsedRealtime() - startMs
            )
        } catch (t: Throwable) {
            CameraXOcrResult(
                rawText = "",
                blockCount = 0,
                lineCount = 0,
                detectedCredentials = emptyList(),
                processingTimeMs = SystemClock.elapsedRealtime() - startMs,
                sourceLabel = sourceLabel,
                errorMessage = t.localizedMessage ?: "Failed to process CameraX frame."
            )
        } finally {
            imageProxy.close()
        }
    }

    /**
     * Processes a high-resolution photo file captured by CameraX [ImageCapture], preserving
     * EXIF rotation via [InputImage.fromFilePath], reconstructing multi-column layouts,
     * extracting credentials, and optionally shredding the temporary capture file immediately.
     */
    suspend fun processCapturedFile(
        uri: Uri,
        tempFile: File? = null,
        sourceLabel: String = DEFAULT_SOURCE_LABEL,
        shredTempFile: Boolean = true
    ): CameraXOcrResult = withContext(Dispatchers.IO) {
        val startMs = SystemClock.elapsedRealtime()
        try {
            val inputImage = InputImage.fromFilePath(context, uri)
            val visionText = recognizer.process(inputImage).await()
            buildResultFromVisionText(
                visionText = visionText,
                sourceLabel = sourceLabel,
                elapsedMs = SystemClock.elapsedRealtime() - startMs
            )
        } catch (t: Throwable) {
            CameraXOcrResult(
                rawText = "",
                blockCount = 0,
                lineCount = 0,
                detectedCredentials = emptyList(),
                processingTimeMs = SystemClock.elapsedRealtime() - startMs,
                sourceLabel = sourceLabel,
                errorMessage = t.localizedMessage ?: "Failed to run OCR on captured document."
            )
        } finally {
            if (shredTempFile) {
                runCatching { tempFile?.delete() }
            }
        }
    }

    /**
     * Creates a throttled CameraX [ImageAnalysis.Analyzer] that scans live preview frames
     * on-device and reports whether potential usernames or passwords are visible in the frame.
     */
    @OptIn(ExperimentalGetImage::class)
    fun createLiveAnalyzer(
        throttleIntervalMs: Long = DEFAULT_LIVE_THROTTLE_MS,
        isEnabled: () -> Boolean = { true },
        onFrameHint: (LiveOcrFrameHint) -> Unit
    ): ImageAnalysis.Analyzer {
        val isBusy = AtomicBoolean(false)
        val lastRunMs = AtomicLong(0L)

        return ImageAnalysis.Analyzer { imageProxy ->
            val now = SystemClock.elapsedRealtime()
            if (!isEnabled() ||
                now - lastRunMs.get() < throttleIntervalMs ||
                !isBusy.compareAndSet(false, true)
            ) {
                imageProxy.close()
                return@Analyzer
            }

            val inputImage = imageProxyToInputImage(imageProxy)
            if (inputImage == null) {
                isBusy.set(false)
                imageProxy.close()
                return@Analyzer
            }

            lastRunMs.set(now)
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val structuredText = extractStructuredText(visionText)
                    val lineCount = visionText.textBlocks.sumOf { it.lines.size }
                    val candidates = if (structuredText.isNotBlank()) {
                        CredentialParser.parseText(
                            rawText = structuredText,
                            sourceType = ScanSourceType.CAMERA_SCAN,
                            sourceLabel = DEFAULT_SOURCE_LABEL
                        )
                    } else {
                        emptyList()
                    }
                    onFrameHint(
                        LiveOcrFrameHint(
                            textLinesDetected = lineCount,
                            potentialCredentialsCount = candidates.size,
                            detectedServiceHint = candidates.firstOrNull()?.title,
                            hasUsernameSignal = candidates.any { it.username.isNotBlank() },
                            hasPasswordSignal = candidates.any { it.password.isNotBlank() }
                        )
                    )
                }
                .addOnCompleteListener {
                    isBusy.set(false)
                    imageProxy.close()
                }
        }
    }

    @OptIn(ExperimentalGetImage::class)
    private fun imageProxyToInputImage(imageProxy: ImageProxy): InputImage? {
        val rotation = imageProxy.imageInfo.rotationDegrees
        val mediaImage = imageProxy.image
        if (mediaImage != null && imageProxy.format == ImageFormat.YUV_420_888) {
            return InputImage.fromMediaImage(mediaImage, rotation)
        }
        return runCatching {
            val bitmap = imageProxy.toBitmap()
            InputImage.fromBitmap(bitmap, rotation)
        }.getOrNull()
    }

    private fun buildResultFromVisionText(
        visionText: Text,
        sourceLabel: String,
        elapsedMs: Long
    ): CameraXOcrResult {
        val structuredText = extractStructuredText(visionText)
        val blockCount = visionText.textBlocks.size
        val lineCount = visionText.textBlocks.sumOf { it.lines.size }

        val candidates = if (structuredText.isNotBlank()) {
            CredentialParser.parseText(
                rawText = structuredText,
                sourceType = ScanSourceType.CAMERA_SCAN,
                sourceLabel = sourceLabel,
                previewUri = null
            )
        } else {
            emptyList()
        }

        return CameraXOcrResult(
            rawText = structuredText,
            blockCount = blockCount,
            lineCount = lineCount,
            detectedCredentials = candidates,
            processingTimeMs = elapsedMs,
            sourceLabel = sourceLabel
        )
    }

    private fun extractStructuredText(visionText: Text): String {
        val positioned = mutableListOf<PositionedOcrLine>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val text = line.text.trim()
                val box: Rect? = line.boundingBox
                if (text.isNotEmpty() && box != null) {
                    positioned.add(
                        PositionedOcrLine(
                            text = text,
                            left = box.left,
                            top = box.top,
                            right = box.right,
                            bottom = box.bottom
                        )
                    )
                }
            }
        }
        if (positioned.isEmpty()) return visionText.text.trim()
        return reconstructLayoutLines(positioned).joinToString("\n")
    }

    fun close() {
        runCatching { recognizer.close() }
    }

    companion object {
        private const val DEFAULT_SOURCE_LABEL = "CameraX Document Scan"
        private const val DEFAULT_LIVE_THROTTLE_MS = 900L

        private val KEY_ONLY_REGEX = Regex(
            """^(?:service|site|website|portal|account|ssid|network(?:\s*name)?|wi-?fi|user\s*name|username|user\s*id|user|login(?:\s*id)?|e-?mail(?:\s*address)?|mail|pass\s*word|password|passcode|pass|pwd|pw|pin(?:\s*code)?|security\s*key|network\s*key|wpa\d?|psk|secret(?:\s*key)?|recovery\s*(?:code|key)|api\s*key|token)\s*[:=\-—]?$""",
            RegexOption.IGNORE_CASE
        )

        /**
         * Groups OCR lines into visual rows using bounding-box vertical overlap so that
         * side-by-side label/value columns (e.g. "Username" on left, "alex@acme.io" on right)
         * are rejoined cleanly before credential parsing.
         */
        fun reconstructLayoutLines(lines: List<PositionedOcrLine>): List<String> {
            if (lines.isEmpty()) return emptyList()

            val sortedByTop = lines.sortedWith(compareBy<PositionedOcrLine> { it.top }.thenBy { it.left })
            val heights = sortedByTop.map { it.height }.sorted()
            val medianHeight = heights[heights.size / 2].coerceAtLeast(12)
            val rowTolerance = medianHeight * 0.55f

            val rows = mutableListOf<MutableList<PositionedOcrLine>>()
            for (line in sortedByTop) {
                val matchingRow = rows.lastOrNull { row ->
                    val avgCenterY = row.map { it.centerY }.average().toFloat()
                    abs(line.centerY - avgCenterY) <= rowTolerance
                }
                if (matchingRow != null) {
                    matchingRow.add(line)
                } else {
                    rows.add(mutableListOf(line))
                }
            }

            val output = mutableListOf<String>()
            var previousRowBottom: Int? = null

            for (row in rows) {
                val ordered = row.sortedBy { it.left }
                val rowTop = ordered.minOf { it.top }
                val rowBottom = ordered.maxOf { it.bottom }

                // Preserve blank paragraph breaks between separate credential blocks
                if (previousRowBottom != null && (rowTop - previousRowBottom) > medianHeight * 1.4f) {
                    output.add("")
                }

                val merged = if (ordered.size == 2 && KEY_ONLY_REGEX.matches(ordered[0].text.trim())) {
                    val key = ordered[0].text.trim().trimEnd(':', '=', '-', '—').trim()
                    val value = ordered[1].text.trim()
                    "$key: $value"
                } else {
                    ordered.joinToString(" ") { it.text.trim() }
                }

                if (merged.isNotBlank()) {
                    output.add(merged)
                }
                previousRowBottom = rowBottom
            }

            return output
        }
    }
}
