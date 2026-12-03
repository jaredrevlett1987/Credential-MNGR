package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity storing AES-256-GCM encrypted credential fields on local disk.
 * Plaintext titles, usernames, passwords, URLs, notes, and OCR snippets are NEVER stored unencrypted.
 */
@Entity(tableName = "encrypted_credentials")
data class EncryptedCredentialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val encryptedTitle: String,
    val encryptedUsername: String,
    val encryptedPassword: String,
    val encryptedWebsite: String,
    val category: String,
    val encryptedNotes: String,
    val sourceType: String,
    val encryptedSourceLabel: String,
    val encryptedRawSnippet: String,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "scan_sessions")
data class ScanSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceType: String,
    val sourceLabel: String,
    val itemsScanned: Int,
    val credentialsFound: Int,
    val credentialsSaved: Int,
    val timestamp: Long = System.currentTimeMillis()
)
