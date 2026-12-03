package com.example.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.DetectedCredential
import com.example.data.model.ScanSourceType
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

data class ScanProgress(
    val currentItem: Int,
    val totalItems: Int,
    val currentLabel: String
)

data class ScanBatchResult(
    val candidates: List<DetectedCredential>,
    val rawExtractedText: String,
    val itemsScanned: Int,
    val sourceType: ScanSourceType,
    val sourceLabel: String,
    val errorMessage: String? = null
)

/**
 * 100% on-device OCR scanning engine powered by ML Kit Text Recognition and Android PdfRenderer.
 * Zero images or extracted credentials are ever transmitted over the network.
 */
class OnDeviceScannerEngine(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun scanImageUris(
        uris: List<Uri>,
        sourceType: ScanSourceType,
        onProgress: (ScanProgress) -> Unit
    ): ScanBatchResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext ScanBatchResult(
                candidates = emptyList(),
                rawExtractedText = "",
                itemsScanned = 0,
                sourceType = sourceType,
                sourceLabel = sourceType.displayName
            )
        }

        val allCandidates = mutableListOf<DetectedCredential>()
        val rawBuilder = StringBuilder()
        val labels = mutableListOf<String>()
        var lastError: String? = null

        uris.forEachIndexed { idx, uri ->
            val label = resolveDisplayName(uri) ?: "Image ${idx + 1}"
            labels.add(label)
            onProgress(ScanProgress(idx + 1, uris.size, label))

            runCatching {
                val inputImage = InputImage.fromFilePath(context, uri)
                val visionText = recognizer.process(inputImage).await()
                val extracted = visionText.text.trim()
                if (extracted.isNotEmpty()) {
                    if (rawBuilder.isNotEmpty()) rawBuilder.append("\n\n--- $label ---\n")
                    else rawBuilder.append("--- $label ---\n")
                    rawBuilder.append(extracted)
                    val parsed = CredentialParser.parseText(
                        rawText = extracted,
                        sourceType = sourceType,
                        sourceLabel = label,
                        previewUri = uri.toString()
                    )
                    allCandidates.addAll(parsed)
                }
            }.onFailure { err ->
                lastError = err.localizedMessage ?: "Failed to read $label"
            }
        }

        val summaryLabel = when {
            labels.size == 1 -> labels.first()
            labels.isNotEmpty() -> "${labels.size} photos (${sourceType.displayName})"
            else -> sourceType.displayName
        }

        ScanBatchResult(
            candidates = allCandidates.distinctBy {
                "${it.title.lowercase()}|${it.username.lowercase()}|${it.password}"
            },
            rawExtractedText = rawBuilder.toString(),
            itemsScanned = uris.size,
            sourceType = sourceType,
            sourceLabel = summaryLabel,
            errorMessage = if (allCandidates.isEmpty() && rawBuilder.isEmpty()) lastError else null
        )
    }

    suspend fun scanDocumentUris(
        uris: List<Uri>,
        onProgress: (ScanProgress) -> Unit
    ): ScanBatchResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext ScanBatchResult(
                candidates = emptyList(),
                rawExtractedText = "",
                itemsScanned = 0,
                sourceType = ScanSourceType.DOCUMENT_PDF,
                sourceLabel = ScanSourceType.DOCUMENT_PDF.displayName
            )
        }

        val allCandidates = mutableListOf<DetectedCredential>()
        val rawBuilder = StringBuilder()
        val labels = mutableListOf<String>()
        var lastError: String? = null

        uris.forEachIndexed { idx, uri ->
            val label = resolveDisplayName(uri) ?: "Document ${idx + 1}"
            labels.add(label)
            onProgress(ScanProgress(idx + 1, uris.size, label))

            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val isPdf = mime.contains("pdf") || label.lowercase().endsWith(".pdf")

            runCatching {
                val extracted = if (isPdf) {
                    extractTextFromPdf(uri)
                } else {
                    val inputImage = InputImage.fromFilePath(context, uri)
                    recognizer.process(inputImage).await().text.trim()
                }
                if (extracted.isNotEmpty()) {
                    if (rawBuilder.isNotEmpty()) rawBuilder.append("\n\n--- $label ---\n")
                    else rawBuilder.append("--- $label ---\n")
                    rawBuilder.append(extracted)
                    val parsed = CredentialParser.parseText(
                        rawText = extracted,
                        sourceType = ScanSourceType.DOCUMENT_PDF,
                        sourceLabel = label,
                        previewUri = if (isPdf) null else uri.toString()
                    )
                    allCandidates.addAll(parsed)
                }
            }.onFailure { err ->
                lastError = err.localizedMessage ?: "Could not scan $label"
            }
        }

        val summaryLabel = when {
            labels.size == 1 -> labels.first()
            labels.isNotEmpty() -> "${labels.size} documents"
            else -> ScanSourceType.DOCUMENT_PDF.displayName
        }

        ScanBatchResult(
            candidates = allCandidates.distinctBy {
                "${it.title.lowercase()}|${it.username.lowercase()}|${it.password}"
            },
            rawExtractedText = rawBuilder.toString(),
            itemsScanned = uris.size,
            sourceType = ScanSourceType.DOCUMENT_PDF,
            sourceLabel = summaryLabel,
            errorMessage = if (allCandidates.isEmpty() && rawBuilder.isEmpty()) lastError else null
        )
    }

    suspend fun scanCameraCapture(
        uri: Uri,
        tempFile: File?,
        onProgress: (ScanProgress) -> Unit
    ): ScanBatchResult = withContext(Dispatchers.IO) {
        try {
            val result = scanImageUris(
                uris = listOf(uri),
                sourceType = ScanSourceType.CAMERA_SCAN,
                onProgress = onProgress
            )
            result.copy(
                sourceLabel = "Camera Document Scan",
                candidates = result.candidates.map { it.copy(previewUri = null) }
            )
        } finally {
            // Immediately shred the temporary paper-scan JPEG from cache storage
            runCatching { tempFile?.delete() }
        }
    }

    fun scanPastedText(text: String): ScanBatchResult {
        val candidates = CredentialParser.parseText(
            rawText = text,
            sourceType = ScanSourceType.TEXT_IMPORT,
            sourceLabel = "Pasted Text Snippet"
        )
        return ScanBatchResult(
            candidates = candidates,
            rawExtractedText = text.trim(),
            itemsScanned = 1,
            sourceType = ScanSourceType.TEXT_IMPORT,
            sourceLabel = "Pasted Text Snippet"
        )
    }

    private suspend fun extractTextFromPdf(uri: Uri): String {
        val sb = StringBuilder()
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val pageLimit = renderer.pageCount.coerceAtMost(MAX_PDF_PAGES)
                for (pageIndex in 0 until pageLimit) {
                    renderer.openPage(pageIndex).use { page ->
                        val scale = 2.0f
                        val width = (page.width * scale).toInt().coerceIn(400, 2400)
                        val height = (page.height * scale).toInt().coerceIn(400, 3200)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val inputImage = InputImage.fromBitmap(bitmap, 0)
                            val visionText = recognizer.process(inputImage).await()
                            if (visionText.text.isNotBlank()) {
                                if (sb.isNotEmpty()) sb.append("\n\n")
                                sb.append(visionText.text.trim())
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val colIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (colIdx >= 0) cursor.getString(colIdx) else null
                } else null
            }
        }.getOrNull()
    }

    fun close() {
        runCatching { recognizer.close() }
    }

    companion object {
        private const val MAX_PDF_PAGES = 10
    }
}
