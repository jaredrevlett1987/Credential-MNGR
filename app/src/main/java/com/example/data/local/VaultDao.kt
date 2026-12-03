package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {

    @Query("SELECT * FROM encrypted_credentials ORDER BY isFavorite DESC, updatedAt DESC")
    fun observeAllCredentials(): Flow<List<EncryptedCredentialEntity>>

    @Query("SELECT * FROM encrypted_credentials WHERE id = :id LIMIT 1")
    fun observeCredentialById(id: Long): Flow<EncryptedCredentialEntity?>

    @Query("SELECT * FROM encrypted_credentials WHERE id = :id LIMIT 1")
    suspend fun getCredentialById(id: Long): EncryptedCredentialEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCredential(entity: EncryptedCredentialEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCredentials(entities: List<EncryptedCredentialEntity>): List<Long>

    @Update
    suspend fun updateCredential(entity: EncryptedCredentialEntity)

    @Query("UPDATE encrypted_credentials SET isFavorite = :isFavorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean, updatedAt: Long)

    @Query("DELETE FROM encrypted_credentials WHERE id = :id")
    suspend fun deleteCredentialById(id: Long)

    @Query("DELETE FROM encrypted_credentials")
    suspend fun deleteAllCredentials()

    @Query("SELECT * FROM scan_sessions ORDER BY timestamp DESC LIMIT 25")
    fun observeRecentScanSessions(): Flow<List<ScanSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScanSession(session: ScanSessionEntity): Long

    @Query("DELETE FROM scan_sessions")
    suspend fun deleteAllScanSessions()
}
