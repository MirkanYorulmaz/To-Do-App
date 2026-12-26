package io.github.mirkanyorulmaz.todo.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoDao {
    @Query("SELECT * FROM todos WHERE doneAt IS NULL ORDER BY dueAt IS NULL, dueAt, id DESC")
    fun openFlow(): Flow<List<Todo>>

    @Query("SELECT * FROM todos WHERE doneAt IS NULL ORDER BY dueAt IS NULL, dueAt, id DESC")
    suspend fun open(): List<Todo>

    @Query("SELECT * FROM todos WHERE doneAt IS NOT NULL ORDER BY doneAt DESC LIMIT 300")
    fun doneFlow(): Flow<List<Todo>>

    @Query("SELECT * FROM todos WHERE id = :id")
    suspend fun get(id: Long): Todo?

    @Insert
    suspend fun insert(todo: Todo): Long

    @Upsert
    suspend fun upsert(todo: Todo): Long

    @Query("DELETE FROM todos WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM todos WHERE seriesId = :id")
    suspend fun deleteHistory(id: Long)

    /** Erledigte Wartungen, neueste zuerst. */
    @Query("SELECT * FROM todos WHERE doneAt IS NOT NULL AND area != 'NONE' ORDER BY doneAt DESC")
    fun careHistoryFlow(): Flow<List<Todo>>

    /** Der Verlauf laufender Wartungen bleibt erhalten. */
    @Query("DELETE FROM todos WHERE doneAt IS NOT NULL AND (area = 'NONE' OR seriesId IS NULL)")
    suspend fun clearDone()

    @Query("SELECT * FROM templates ORDER BY id")
    fun templatesFlow(): Flow<List<Template>>

    @Query("SELECT * FROM templates ORDER BY id")
    suspend fun templates(): List<Template>

    @Query("SELECT * FROM templates WHERE id = :id")
    suspend fun template(id: Long): Template?

    @Query("SELECT COUNT(*) FROM templates")
    suspend fun templateCount(): Int

    @Upsert
    suspend fun upsertTemplate(template: Template)

    @Query("DELETE FROM templates WHERE id = :id")
    suspend fun deleteTemplate(id: Long)
}

@Database(entities = [Todo::class, Template::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): TodoDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).addMigrations(*migrations).build()

        const val NAME = "todo.db"

        private val migrations = arrayOf(
            Migration(1, 2) { db ->
                db.execSQL("ALTER TABLE todos ADD COLUMN area TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE todos ADD COLUMN fromDone INTEGER NOT NULL DEFAULT 0")
            },
        )
    }
}
