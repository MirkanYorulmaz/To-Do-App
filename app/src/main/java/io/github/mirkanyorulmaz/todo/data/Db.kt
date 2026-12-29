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

    @Query("SELECT * FROM todos ORDER BY id")
    suspend fun all(): List<Todo>

    @Query("SELECT uuid FROM todos WHERE seriesId = :id")
    suspend fun historyUuids(id: Long): List<String>

    @Query("DELETE FROM todos WHERE seriesId = :id")
    suspend fun deleteHistory(id: Long)

    /** Erledigte Wartungen, neueste zuerst. */
    @Query("SELECT * FROM todos WHERE doneAt IS NOT NULL AND area != 'NONE' ORDER BY doneAt DESC")
    fun careHistoryFlow(): Flow<List<Todo>>

    @Query("SELECT uuid FROM todos WHERE $CLEARABLE")
    suspend fun clearableUuids(): List<String>

    @Query("DELETE FROM todos WHERE $CLEARABLE")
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

    @Query("SELECT * FROM deleted")
    suspend fun tombstones(): List<Tombstone>

    @Upsert
    suspend fun bury(tombstones: List<Tombstone>)

    @Insert
    suspend fun insertTodos(todos: List<Todo>)

    @Insert
    suspend fun insertTemplates(templates: List<Template>)

    @Query("DELETE FROM todos")
    suspend fun deleteTodos()

    @Query("DELETE FROM templates")
    suspend fun deleteTemplates()

    @Query("DELETE FROM deleted")
    suspend fun deleteTombstones()

    private companion object {
        /** Der Verlauf laufender Wartungen bleibt erhalten. */
        const val CLEARABLE = "doneAt IS NOT NULL AND (area = 'NONE' OR seriesId IS NULL " +
            "OR seriesId NOT IN (SELECT id FROM todos WHERE doneAt IS NULL))"
    }
}

@Database(entities = [Todo::class, Template::class, Tombstone::class], version = 4, exportSchema = false)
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
            Migration(2, 3) { db ->
                listOf("todos", "templates").forEach { table ->
                    db.execSQL("ALTER TABLE $table ADD COLUMN uuid TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN modifiedAt INTEGER NOT NULL DEFAULT 1")
                    // randomblob liefert je Zeile einen neuen Wert.
                    db.execSQL("UPDATE $table SET uuid = lower(hex(randomblob(16)))")
                    db.execSQL("CREATE UNIQUE INDEX index_${table}_uuid ON $table (uuid)")
                }
                db.execSQL("UPDATE todos SET modifiedAt = max(updatedAt, 1)")
                // Beispielvorlagen sind auf allen Geräten dieselben.
                Examples.templates.forEach {
                    db.execSQL(
                        "UPDATE templates SET uuid = ? WHERE id = (SELECT min(id) FROM templates WHERE name = ?)",
                        arrayOf(it.uuid, it.name),
                    )
                }
                db.execSQL("CREATE TABLE deleted (uuid TEXT NOT NULL, deletedAt INTEGER NOT NULL, PRIMARY KEY(uuid))")
            },
            Migration(3, 4) { db -> db.execSQL("ALTER TABLE todos ADD COLUMN vibrate INTEGER") },
        )
    }
}
