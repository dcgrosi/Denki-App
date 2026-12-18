package org.groteck.luna.stage0

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import org.groteck.luna.core.SqlDriver

class AndroidSqlDriver(context: Context, databaseName: String = "luna-android.db") : SqlDriver {
    private val file = context.getDatabasePath(databaseName).apply { parentFile?.mkdirs() }
    private val database = SQLiteDatabase.openOrCreateDatabase(file, null)

    override fun execute(sql: String, args: List<Any?>) {
        database.execSQL(sql, args.toTypedArray())
    }

    override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> {
        val selectionArgs = args.map { it?.toString() ?: "" }.toTypedArray()
        database.rawQuery(sql, selectionArgs).use { cursor ->
            val rows = mutableListOf<Map<String, Any?>>()
            while (cursor.moveToNext()) {
                val row = mutableMapOf<String, Any?>()
                for (index in 0 until cursor.columnCount) {
                    row[cursor.getColumnName(index)] = readValue(cursor, index)
                }
                rows.add(row)
            }
            return rows
        }
    }

    override fun <T> transaction(block: () -> T): T {
        database.beginTransaction()
        try {
            val result = block()
            database.setTransactionSuccessful()
            return result
        } finally {
            database.endTransaction()
        }
    }

    override fun close() = database.close()

    private fun readValue(cursor: Cursor, index: Int): Any? = when (cursor.getType(index)) {
        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
        Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
        Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(index)
        else -> null
    }
}
