package com.classmate.app.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

enum class SyncState { PENDING, SYNCED, CONFLICT }

@Entity(tableName = "notebooks")
data class NotebookEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val title: String,
    val subject: String,
    val coverColor: Long,
    val isPinned: Boolean = false,
    val isDeleted: Boolean = false,
    val updatedAt: Long,
    val syncState: SyncState = SyncState.PENDING
)

@Entity(tableName = "pages")
data class PageEntity(
    @PrimaryKey val id: String,
    val notebookId: String,
    val ownerUid: String,
    val pageNumber: Int,
    val textContent: String,
    val bgColor: Long = 0xFFFFFFFF,
    val strokesJson: String = "[]",
    val version: Int = 1,
    val updatedAt: Long,
    val syncState: SyncState = SyncState.PENDING
)

@Dao
interface ClassMateDao {
    @Query("SELECT * FROM notebooks WHERE ownerUid = :uid AND isDeleted = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun observeNotebooks(uid: String): Flow<List<NotebookEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotebook(notebook: NotebookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPage(page: PageEntity)
}

@Database(
    entities = [NotebookEntity::class, PageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ClassMateDatabase : RoomDatabase() {
    abstract fun dao(): ClassMateDao
}
