package com.example.data.model

enum class CredentialCategory(val displayName: String) {
    WORK("Work"),
    FINANCE("Finance"),
    SOCIAL("Social"),
    WIFI("Wi-Fi & Network"),
    DEVELOPER("Developer"),
    SHOPPING("Shopping"),
    PERSONAL("Personal");

    companion object {
        fun fromStoredName(value: String): CredentialCategory =
            entries.firstOrNull { it.name == value } ?: PERSONAL
    }
}

enum class ScanSourceType(val displayName: String) {
    GOOGLE_PHOTOS("Google Photos"),
    DOCUMENT_PDF("PDF / Document"),
    CAMERA_SCAN("Camera Scan"),
    TEXT_IMPORT("Text Scan"),
    MANUAL("Manual Entry");

    companion object {
        fun fromStoredName(value: String): ScanSourceType =
            entries.firstOrNull { it.name == value } ?: MANUAL
    }
}

enum class DetectionConfidence(val label: String) {
    HIGH("High Match"),
    MEDIUM("Review"),
    LOW("Partial")
}

data class CredentialRecord(
    val id: Long = 0L,
    val title: String,
    val username: String,
    val password: String,
    val website: String = "",
    val category: CredentialCategory = CredentialCategory.PERSONAL,
    val notes: String = "",
    val sourceType: ScanSourceType = ScanSourceType.MANUAL,
    val sourceLabel: String = "",
    val rawSnippet: String = "",
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class DetectedCredential(
    val tempId: String,
    val title: String,
    val username: String,
    val password: String,
    val website: String = "",
    val category: CredentialCategory = CredentialCategory.PERSONAL,
    val notes: String = "",
    val confidence: DetectionConfidence = DetectionConfidence.MEDIUM,
    val sourceType: ScanSourceType,
    val sourceLabel: String,
    val rawSnippet: String = "",
    val previewUri: String? = null,
    val isSelected: Boolean = true
)

data class ScanSessionRecord(
    val id: Long = 0L,
    val sourceType: ScanSourceType,
    val sourceLabel: String,
    val itemsScanned: Int,
    val credentialsFound: Int,
    val credentialsSaved: Int,
    val timestamp: Long = System.currentTimeMillis()
)
