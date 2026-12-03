package com.example.data.repository

import com.example.data.local.EncryptedCredentialEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.local.VaultDao
import com.example.data.model.CredentialCategory
import com.example.data.model.CredentialRecord
import com.example.data.model.DetectedCredential
import com.example.data.model.ScanSessionRecord
import com.example.data.model.ScanSourceType
import com.example.security.VaultCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Repository mediating between Room SQLite and UI/ViewModel.
 * All credential fields are encrypted via Android Keystore AES-256-GCM before persistence
 * and decrypted on-the-fly on IO dispatchers when observed.
 */
class VaultRepository(
    private val dao: VaultDao,
    private val crypto: VaultCryptoManager
) {
    val allCredentials: Flow<List<CredentialRecord>> = dao.observeAllCredentials()
        .map { entities -> entities.map { it.toDecryptedDomain() } }
        .flowOn(Dispatchers.Default)

    val recentScanSessions: Flow<List<ScanSessionRecord>> = dao.observeRecentScanSessions()
        .map { list -> list.map { it.toDomain() } }

    fun observeCredential(id: Long): Flow<CredentialRecord?> =
        dao.observeCredentialById(id)
            .map { entity -> entity?.toDecryptedDomain() }
            .flowOn(Dispatchers.Default)

    suspend fun getCredential(id: Long): CredentialRecord? = withContext(Dispatchers.IO) {
        dao.getCredentialById(id)?.toDecryptedDomain()
    }

    suspend fun saveCredential(record: CredentialRecord): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val stamped = if (record.id == 0L) {
            record.copy(createdAt = now, updatedAt = now)
        } else {
            record.copy(updatedAt = now)
        }
        val entity = stamped.toEncryptedEntity()
        if (record.id == 0L) {
            dao.insertCredential(entity)
        } else {
            dao.updateCredential(entity)
            record.id
        }
    }

    suspend fun saveDetectedCredentials(
        candidates: List<DetectedCredential>
    ): Int = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) return@withContext 0
        val now = System.currentTimeMillis()
        val entities = candidates.mapIndexed { index, candidate ->
            CredentialRecord(
                title = candidate.title.ifBlank { "Scanned Account" },
                username = candidate.username.trim(),
                password = candidate.password.trim(),
                website = candidate.website.trim(),
                category = candidate.category,
                notes = candidate.notes.trim(),
                sourceType = candidate.sourceType,
                sourceLabel = candidate.sourceLabel,
                rawSnippet = candidate.rawSnippet,
                createdAt = now + index,
                updatedAt = now + index
            ).toEncryptedEntity()
        }
        dao.insertCredentials(entities).size
    }

    suspend fun toggleFavorite(id: Long, currentFavorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setFavorite(id, !currentFavorite, System.currentTimeMillis())
    }

    suspend fun deleteCredential(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteCredentialById(id)
    }

    suspend fun logScanSession(
        sourceType: ScanSourceType,
        sourceLabel: String,
        itemsScanned: Int,
        credentialsFound: Int,
        credentialsSaved: Int
    ) = withContext(Dispatchers.IO) {
        dao.insertScanSession(
            ScanSessionEntity(
                sourceType = sourceType.name,
                sourceLabel = sourceLabel,
                itemsScanned = itemsScanned,
                credentialsFound = credentialsFound,
                credentialsSaved = credentialsSaved,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun wipeAllData() = withContext(Dispatchers.IO) {
        dao.deleteAllCredentials()
        dao.deleteAllScanSessions()
    }

    private fun CredentialRecord.toEncryptedEntity(): EncryptedCredentialEntity =
        EncryptedCredentialEntity(
            id = id,
            encryptedTitle = crypto.encrypt(title),
            encryptedUsername = crypto.encrypt(username),
            encryptedPassword = crypto.encrypt(password),
            encryptedWebsite = crypto.encrypt(website),
            category = category.name,
            encryptedNotes = crypto.encrypt(notes),
            sourceType = sourceType.name,
            encryptedSourceLabel = crypto.encrypt(sourceLabel),
            encryptedRawSnippet = crypto.encrypt(rawSnippet),
            isFavorite = isFavorite,
            createdAt = createdAt,
            updatedAt = updatedAt
        )

    private fun EncryptedCredentialEntity.toDecryptedDomain(): CredentialRecord =
        CredentialRecord(
            id = id,
            title = crypto.decrypt(encryptedTitle).ifBlank { "Encrypted Account" },
            username = crypto.decrypt(encryptedUsername),
            password = crypto.decrypt(encryptedPassword),
            website = crypto.decrypt(encryptedWebsite),
            category = CredentialCategory.fromStoredName(category),
            notes = crypto.decrypt(encryptedNotes),
            sourceType = ScanSourceType.fromStoredName(sourceType),
            sourceLabel = crypto.decrypt(encryptedSourceLabel),
            rawSnippet = crypto.decrypt(encryptedRawSnippet),
            isFavorite = isFavorite,
            createdAt = createdAt,
            updatedAt = updatedAt
        )

    private fun ScanSessionEntity.toDomain(): ScanSessionRecord =
        ScanSessionRecord(
            id = id,
            sourceType = ScanSourceType.fromStoredName(sourceType),
            sourceLabel = sourceLabel,
            itemsScanned = itemsScanned,
            credentialsFound = credentialsFound,
            credentialsSaved = credentialsSaved,
            timestamp = timestamp
        )
}
