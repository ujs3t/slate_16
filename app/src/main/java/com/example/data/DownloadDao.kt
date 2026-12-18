package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY created_at DESC")
    suspend fun getAll(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(download: DownloadEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateAll(downloads: List<DownloadEntity>)

    @Query("UPDATE downloads SET status = :status, progress = :progress, downloaded_bytes = :downloadedBytes, total_bytes = :totalBytes WHERE id = :id")
    suspend fun updateProgress(id: String, status: String, progress: Int, downloadedBytes: Long, totalBytes: Long)

    @Query("UPDATE downloads SET status = :status WHERE id IN (:ids)")
    suspend fun updateStatusForIds(ids: List<String>, status: String)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM downloads WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("SELECT * FROM downloads WHERE status = 'queued' ORDER BY created_at ASC LIMIT 1")
    suspend fun getNextQueued(): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status = 'failed'")
    suspend fun getFailed(): List<DownloadEntity>

    @Query("UPDATE downloads SET status = 'queued' WHERE status = 'failed'")
    suspend fun resetFailedToQueued()

    @Delete
    suspend fun delete(download: DownloadEntity)
}
