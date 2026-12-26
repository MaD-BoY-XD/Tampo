package com.personal.assistant.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Encrypted text. Room stores only [stored] (the AES-GCM ciphertext) as a normal TEXT column.
 * The plain text is decrypted on demand (and cached) when you read [text].
 * Create one with:  Secret("my text")
 */
data class SecretBox(val stored: String) {
    val text: String get() = Crypto.decrypt(stored)
}

/** Encrypts [plain] and wraps it. Kept as a function named Secret so the rest of the app reads naturally. */
fun Secret(plain: String): SecretBox = SecretBox(Crypto.encrypt(plain))

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @Embedded(prefix = "title_") val title: SecretBox,
    @Embedded(prefix = "details_") val details: SecretBox = Secret(""),
    val dueAt: Long? = null,
    val priority: Int = 1, // 0 = Low, 1 = Normal, 2 = High
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @Embedded(prefix = "name_") val name: SecretBox,
    val daysMask: Int = 127, // bit 0 = Monday ... bit 6 = Sunday
    val createdAt: Long = System.currentTimeMillis(),
    val isArchived: Boolean = false
)

@Entity(
    tableName = "habit_logs",
    foreignKeys = [ForeignKey(
        entity = HabitEntity::class,
        parentColumns = ["id"],
        childColumns = ["habitId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["habitId", "epochDay"], unique = true)]
)
data class HabitLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val epochDay: Long
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @Embedded(prefix = "title_") val title: SecretBox,
    @Embedded(prefix = "body_") val body: SecretBox = Secret(""),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isLocked: Boolean = false
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @Embedded(prefix = "title_") val title: SecretBox,
    val triggerAt: Long,
    val isEnabled: Boolean = true,
    val repeat: Int = 0 // 0 = once, 1 = daily, 2 = weekly
)

fun HabitEntity.isScheduled(epochDay: Long): Boolean {
    val bit = java.time.LocalDate.ofEpochDay(epochDay).dayOfWeek.value - 1
    return (daysMask and (1 shl bit)) != 0
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks") fun observeAll(): Flow<List<TaskEntity>>
    @Query("SELECT * FROM tasks") suspend fun getAll(): List<TaskEntity>
    @Upsert suspend fun upsert(task: TaskEntity): Long
    @Delete suspend fun delete(task: TaskEntity)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE isArchived = 0 ORDER BY createdAt ASC")
    fun observeHabits(): Flow<List<HabitEntity>>
    @Query("SELECT * FROM habit_logs") fun observeLogs(): Flow<List<HabitLogEntity>>
    @Query("SELECT * FROM habits") suspend fun getAllHabits(): List<HabitEntity>
    @Query("SELECT * FROM habit_logs") suspend fun getAllLogs(): List<HabitLogEntity>
    @Upsert suspend fun upsert(habit: HabitEntity): Long
    @Delete suspend fun delete(habit: HabitEntity)
    @Query("DELETE FROM habit_logs WHERE habitId = :habitId AND epochDay = :day")
    suspend fun deleteLog(habitId: Long, day: Long): Int
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertLog(log: HabitLogEntity): Long
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes") fun observeAll(): Flow<List<NoteEntity>>
    @Query("SELECT * FROM notes") suspend fun getAll(): List<NoteEntity>
    @Upsert suspend fun upsert(note: NoteEntity): Long
    @Delete suspend fun delete(note: NoteEntity)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders") fun observeAll(): Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminders") suspend fun getAll(): List<ReminderEntity>
    @Query("SELECT * FROM reminders WHERE isEnabled = 1") suspend fun getEnabled(): List<ReminderEntity>
    @Query("SELECT * FROM reminders WHERE id = :id") suspend fun get(id: Long): ReminderEntity?
    @Upsert suspend fun upsert(reminder: ReminderEntity): Long
    @Delete suspend fun delete(reminder: ReminderEntity)
}

/** v2: kept from an earlier build (a notes column that is no longer used). Existing data is never lost. */
val MIGRATION_1_2 = androidx.room.migration.Migration(1, 2) { db ->
    db.execSQL("ALTER TABLE notes ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0")
}

@Database(
    entities = [TaskEntity::class, HabitEntity::class, HabitLogEntity::class, NoteEntity::class, ReminderEntity::class],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun habitDao(): HabitDao
    abstract fun noteDao(): NoteDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "assistant_secure.db"
            ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
        }
    }
}
