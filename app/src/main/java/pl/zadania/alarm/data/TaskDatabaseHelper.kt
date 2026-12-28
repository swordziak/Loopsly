package pl.zadania.alarm.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class TaskDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TASKS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TITLE TEXT NOT NULL,
                $COL_DESCRIPTION TEXT NOT NULL DEFAULT '',
                $COL_DUE_AT INTEGER,
                $COL_ALARM_ENABLED INTEGER NOT NULL DEFAULT 0,
                $COL_REMINDER_OFFSET INTEGER NOT NULL DEFAULT 15,
                $COL_LIVE_UPDATE_ENABLED INTEGER NOT NULL DEFAULT 0,
                $COL_RECURRENCE_TYPE TEXT NOT NULL DEFAULT 'NONE',
                $COL_RECURRENCE_INTERVAL INTEGER NOT NULL DEFAULT 1,
                $COL_RECURRENCE_DAYS_MASK INTEGER NOT NULL DEFAULT 0,
                $COL_STREAK_COUNT INTEGER NOT NULL DEFAULT 0,
                $COL_IS_COMPLETED INTEGER NOT NULL DEFAULT 0,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_tasks_due ON $TABLE_TASKS($COL_IS_COMPLETED, $COL_DUE_AT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_TASKS ADD COLUMN $COL_LIVE_UPDATE_ENABLED INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE $TABLE_TASKS ADD COLUMN $COL_RECURRENCE_TYPE TEXT NOT NULL DEFAULT 'NONE'")
            db.execSQL("ALTER TABLE $TABLE_TASKS ADD COLUMN $COL_RECURRENCE_INTERVAL INTEGER NOT NULL DEFAULT 1")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE $TABLE_TASKS ADD COLUMN $COL_RECURRENCE_DAYS_MASK INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE $TABLE_TASKS ADD COLUMN $COL_STREAK_COUNT INTEGER NOT NULL DEFAULT 0")
        }
    }

    fun insertTask(task: TaskItem): Long {
        val values = task.toContentValues()
        return writableDatabase.insertOrThrow(TABLE_TASKS, null, values)
    }

    fun updateTask(task: TaskItem): Int {
        return writableDatabase.update(
            TABLE_TASKS,
            task.toContentValues(),
            "$COL_ID = ?",
            arrayOf(task.id.toString())
        )
    }

    fun deleteTask(taskId: Long): Int {
        return writableDatabase.delete(
            TABLE_TASKS,
            "$COL_ID = ?",
            arrayOf(taskId.toString())
        )
    }

    fun getTaskById(taskId: Long): TaskItem? {
        readableDatabase.query(
            TABLE_TASKS,
            null,
            "$COL_ID = ?",
            arrayOf(taskId.toString()),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toTaskItem() else null
        }
    }

    fun getAllTasks(): List<TaskItem> {
        val tasks = mutableListOf<TaskItem>()
        val orderBy = "$COL_IS_COMPLETED ASC, CASE WHEN $COL_DUE_AT IS NULL THEN 1 ELSE 0 END ASC, $COL_DUE_AT ASC, $COL_CREATED_AT DESC"
        readableDatabase.query(TABLE_TASKS, null, null, null, null, null, orderBy).use { cursor ->
            while (cursor.moveToNext()) {
                tasks.add(cursor.toTaskItem())
            }
        }
        return tasks
    }

    fun getActiveTasks(): List<TaskItem> {
        val tasks = mutableListOf<TaskItem>()
        val orderBy = "CASE WHEN $COL_DUE_AT IS NULL THEN 1 ELSE 0 END ASC, $COL_DUE_AT ASC, $COL_CREATED_AT DESC"
        readableDatabase.query(
            TABLE_TASKS,
            null,
            "$COL_IS_COMPLETED = 0",
            null,
            null,
            null,
            orderBy
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tasks.add(cursor.toTaskItem())
            }
        }
        return tasks
    }

    private fun TaskItem.toContentValues(): ContentValues = ContentValues().apply {
        put(COL_TITLE, title.trim())
        put(COL_DESCRIPTION, description.trim())
        if (dueAtMillis != null) {
            put(COL_DUE_AT, dueAtMillis)
        } else {
            putNull(COL_DUE_AT)
        }
        put(COL_ALARM_ENABLED, if (alarmEnabled && dueAtMillis != null) 1 else 0)
        put(COL_REMINDER_OFFSET, reminderOffsetMinutes.coerceAtLeast(0))
        put(COL_LIVE_UPDATE_ENABLED, if (liveUpdateEnabled && !isCompleted) 1 else 0)
        put(COL_RECURRENCE_TYPE, if (dueAtMillis != null) recurrenceType.name else RecurrenceType.NONE.name)
        put(COL_RECURRENCE_INTERVAL, recurrenceInterval.coerceAtLeast(1))
        put(
            COL_RECURRENCE_DAYS_MASK,
            if (dueAtMillis != null && (recurrenceType == RecurrenceType.CUSTOM || recurrenceType == RecurrenceType.WEEKLY)) {
                recurrenceDaysMask
            } else {
                0
            }
        )
        put(
            COL_STREAK_COUNT,
            if (dueAtMillis != null && recurrenceType != RecurrenceType.NONE) {
                streakCount.coerceAtLeast(0)
            } else {
                0
            }
        )
        put(COL_IS_COMPLETED, if (isCompleted) 1 else 0)
        put(COL_CREATED_AT, createdAtMillis)
    }

    private fun Cursor.toTaskItem(): TaskItem = TaskItem(
        id = getLong(getColumnIndexOrThrow(COL_ID)),
        title = getString(getColumnIndexOrThrow(COL_TITLE)),
        description = getString(getColumnIndexOrThrow(COL_DESCRIPTION)),
        dueAtMillis = getColumnIndexOrThrow(COL_DUE_AT).let { idx ->
            if (isNull(idx)) null else getLong(idx)
        },
        alarmEnabled = getInt(getColumnIndexOrThrow(COL_ALARM_ENABLED)) == 1,
        reminderOffsetMinutes = getInt(getColumnIndexOrThrow(COL_REMINDER_OFFSET)),
        liveUpdateEnabled = getInt(getColumnIndexOrThrow(COL_LIVE_UPDATE_ENABLED)) == 1,
        recurrenceType = RecurrenceType.fromNameSafe(
            getString(getColumnIndexOrThrow(COL_RECURRENCE_TYPE))
        ),
        recurrenceInterval = getInt(getColumnIndexOrThrow(COL_RECURRENCE_INTERVAL)).coerceAtLeast(1),
        recurrenceDaysMask = getInt(getColumnIndexOrThrow(COL_RECURRENCE_DAYS_MASK)),
        streakCount = getInt(getColumnIndexOrThrow(COL_STREAK_COUNT)).coerceAtLeast(0),
        isCompleted = getInt(getColumnIndexOrThrow(COL_IS_COMPLETED)) == 1,
        createdAtMillis = getLong(getColumnIndexOrThrow(COL_CREATED_AT))
    )

    companion object {
        private const val DB_NAME = "zadania_alarm.db"
        private const val DB_VERSION = 5

        private const val TABLE_TASKS = "tasks"
        private const val COL_ID = "id"
        private const val COL_TITLE = "title"
        private const val COL_DESCRIPTION = "description"
        private const val COL_DUE_AT = "due_at"
        private const val COL_ALARM_ENABLED = "alarm_enabled"
        private const val COL_REMINDER_OFFSET = "reminder_offset"
        private const val COL_LIVE_UPDATE_ENABLED = "live_update_enabled"
        private const val COL_RECURRENCE_TYPE = "recurrence_type"
        private const val COL_RECURRENCE_INTERVAL = "recurrence_interval"
        private const val COL_RECURRENCE_DAYS_MASK = "recurrence_days_mask"
        private const val COL_STREAK_COUNT = "streak_count"
        private const val COL_IS_COMPLETED = "is_completed"
        private const val COL_CREATED_AT = "created_at"
    }
}
