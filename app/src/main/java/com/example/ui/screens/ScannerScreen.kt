package com.example.ui.screens

import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DetectedCredential
import com.example.data.model.ScanSessionRecord
import com.example.ui.components.DetectedCandidateCard
import com.example.ui.components.PasteTextScanDialog
import com.example.ui.components.RawOcrTextDialog
import com.example.ui.state.ScannerUiState

@Composable
fun ScannerScreen(
    scannerState: ScannerUiState,
    recentSessions: List<ScanSessionRecord>,
    onScanGooglePhotos: (List<Uri>) -> Unit,
    onScanDocuments: (List<Uri>) -> Unit,
    onOpenCameraCapture: () -> Unit,
    onScanPastedText: (String) -> Unit,
    onToggleCandidate: (String) -> Unit,
    onUpdateCandidate: (DetectedCredential) -> Unit,
    onCommitCandidates: () -> Unit,
    onDismissReview: () -> Unit,
    onAddManualFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPasteDialog by remember { mutableStateOf(false) }
    var showRawOcrDialog by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker (natively integrates Google Photos + local screenshots)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                onScanGooglePhotos(uris)
            }
        }
    )

    // Storage Access Framework document picker for PDFs and document images
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                onScanDocuments(uris)
            }
        }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "scanner_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.scan_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.tagline_encrypted),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            when (scannerState) {
                is ScannerUiState.Idle -> {
                    item(key = "hero_banner") {
                        ScannerHeroBanner()
                    }

                    item(key = "source_photos") {
                        ScanSourceActionCard(
                            title = stringResource(R.string.scan_google_photos_title),
                            description = stringResource(R.string.scan_google_photos_desc),
                            badge = "ZERO-PERMISSION PICKER",
                            icon = Icons.Filled.PhotoLibrary,
                            accentContainer = MaterialTheme.colorScheme.primaryContainer,
                            accentTint = MaterialTheme.colorScheme.primary,
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("scan_google_photos_card")
                        )
                    }

                    item(key = "source_docs") {
                        ScanSourceActionCard(
                            title = stringResource(R.string.scan_documents_title),
                            description = stringResource(R.string.scan_documents_desc),
                            badge = "MULTI-PAGE PDF + IMAGES",
                            icon = Icons.Filled.Description,
                            accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                            accentTint = MaterialTheme.colorScheme.secondary,
                            onClick = {
                                documentPickerLauncher.launch(
                                    arrayOf("application/pdf", "image/*")
                                )
                            },
                            modifier = Modifier.testTag("scan_documents_card")
                        )
                    }

                    item(key = "source_camera") {
                        ScanSourceActionCard(
                            title = stringResource(R.string.scan_camera_title),
                            description = stringResource(R.string.scan_camera_desc),
                            badge = "CAMERAX LIVE VIEWFINDER",
                            icon = Icons.Filled.CameraAlt,
                            accentContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            accentTint = MaterialTheme.colorScheme.tertiary,
                            onClick = onOpenCameraCapture,
                            modifier = Modifier.testTag("scan_camera_card")
                        )
                    }

                    item(key = "source_paste") {
                        ScanSourceActionCard(
                            title = stringResource(R.string.scan_text_title),
                            description = stringResource(R.string.scan_text_desc),
                            badge = "INSTANT PARSER",
                            icon = Icons.Filled.ContentPaste,
                            accentContainer = MaterialTheme.colorScheme.surfaceContainerHighest,
                            accentTint = MaterialTheme.colorScheme.onSurface,
                            onClick = { showPasteDialog = true },
                            modifier = Modifier.testTag("scan_paste_text_card")
                        )
                    }

                    item(key = "source_manual") {
                        ScanSourceActionCard(
                            title = stringResource(R.string.scan_manual_title),
                            description = stringResource(R.string.scan_manual_desc),
                            badge = "NO SCAN REQUIRED",
                            icon = Icons.Filled.EditNote,
                            accentContainer = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            accentTint = MaterialTheme.colorScheme.primary,
                            onClick = onAddManualFallback,
                            modifier = Modifier.testTag("scan_manual_entry_card")
                        )
                    }

                    if (recentSessions.isNotEmpty()) {
                        item(key = "recent_header") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.scan_recent_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }

                        items(
                            items = recentSessions.take(8),
                            key = { "session_${it.id}" }
                        ) { session ->
                            ScanSessionHistoryRow(session = session)
                        }
                    }
                }

                is ScannerUiState.Scanning -> {
                    item(key = "scanning_progress") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 4.dp,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = stringResource(R.string.scan_in_progress),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(
                                        R.string.scan_progress_detail,
                                        scannerState.progress.currentItem,
                                        scannerState.progress.totalItems
                                    ) + " • ${scannerState.progress.currentLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val progressFraction =
                                    if (scannerState.progress.totalItems > 0) {
                                        scannerState.progress.currentItem.toFloat() /
                                            scannerState.progress.totalItems.toFloat()
                                    } else 0.5f
                                LinearProgressIndicator(
                                    progress = { progressFraction.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                }

                is ScannerUiState.Review -> {
                    val selectedCount = scannerState.candidates.count { it.isSelected }

                    item(key = "review_header") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.scan_staging_title,
                                        scannerState.candidates.size
                                    ),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${scannerState.sourceType.displayName} • ${scannerState.sourceLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.scan_staging_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 6.dp)
                                ) {
                                    TextButton(
                                        onClick = { showRawOcrDialog = true },
                                        modifier = Modifier.testTag("inspect_raw_ocr_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.TextSnippet,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.scan_view_raw_text))
                                    }
                                }
                            }
                        }
                    }

                    if (scannerState.candidates.isEmpty()) {
                        item(key = "none_found") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.scan_none_found_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = scannerState.errorMessage
                                            ?: stringResource(R.string.scan_none_found_desc),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(
                                            onClick = onDismissReview,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Back to Scanner")
                                        }
                                        Button(
                                            onClick = {
                                                onDismissReview()
                                                onAddManualFallback()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Add Manually")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = scannerState.candidates,
                            key = { it.tempId }
                        ) { candidate ->
                            DetectedCandidateCard(
                                candidate = candidate,
                                onToggleSelect = { onToggleCandidate(candidate.tempId) },
                                onEditCandidate = onUpdateCandidate
                            )
                        }

                        item(key = "review_actions") {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onDismissReview,
                                    modifier = Modifier
                                        .weight(0.38f)
                                        .height(50.dp)
                                        .testTag("discard_scan_button")
                                ) {
                                    Text(stringResource(R.string.scan_discard_all))
                                }

                                Button(
                                    onClick = onCommitCandidates,
                                    enabled = selectedCount > 0,
                                    modifier = Modifier
                                        .weight(0.62f)
                                        .height(50.dp)
                                        .testTag("commit_scan_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.scan_save_all, selectedCount))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        PasteTextScanDialog(
            onDismiss = { showPasteDialog = false },
            onScanText = { text ->
                showPasteDialog = false
                onScanPastedText(text)
            }
        )
    }

    if (showRawOcrDialog && scannerState is ScannerUiState.Review) {
        RawOcrTextDialog(
            rawText = scannerState.rawText,
            onDismiss = { showRawOcrDialog = false }
        )
    }
}

@Composable
private fun ScannerHeroBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(178.dp)
            .clip(MaterialTheme.shapes.large)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_vault_hero_1795298746928),
            contentDescription = stringResource(R.string.cd_hero_banner),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x66081217),
                            Color(0xDD0A141A)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = Color(0xCC0D3D2E),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "100% ON-DEVICE ML KIT OCR",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFA7F3D0),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.scan_hero_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color(0xFFF0F8F6)
                )
                Text(
                    text = stringResource(R.string.scan_hero_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFC2D5DC),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ScanSourceActionCard(
    title: String,
    description: String,
    badge: String,
    icon: ImageVector,
    accentContainer: Color,
    accentTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentTint
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ScanSessionHistoryRow(session: ScanSessionRecord) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.sourceLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val relativeTime = DateUtils.getRelativeTimeSpanString(
                    session.timestamp,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS
                ).toString()
                Text(
                    text = "${session.sourceType.displayName} • ${session.itemsScanned} item${if (session.itemsScanned == 1) "" else "s"} • $relativeTime",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (session.credentialsSaved > 0)
                    MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Text(
                    text = "${session.credentialsSaved}/${session.credentialsFound} saved",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (session.credentialsSaved > 0)
                        MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
