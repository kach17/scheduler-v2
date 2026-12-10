package sched.app

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import sched.engine.Schema
import sched.engine.Tables

/** The engine's [Tables] on the phone's SQLite. Only plain reads and writes live here; what is stored is decided in the engine. */
class Db(context: Context) : SQLiteOpenHelper(context, "scheduler.db", null, Schema.VERSION), Tables {

    override fun onCreate(db: SQLiteDatabase) {
        Schema.ALL.forEach { db.execSQL(it.createSql()) }
    }

    /** Each version's step, in order, before the tables are made sure to exist. 2: how many times an item was moved on. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE items ADD COLUMN moves INTEGER")
        onCreate(db)
    }

    override fun rows(table: String): List<Map<String, Any?>> =
        readableDatabase.query(table, null, null, null, null, null, null).use { c ->
            val out = ArrayList<Map<String, Any?>>()
            while (c.moveToNext()) out += (0 until c.columnCount).associate { i -> c.getColumnName(i) to value(c, i) }
            out
        }

    override fun write(block: Tables.Writer.() -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            object : Tables.Writer {
                override fun put(table: String, row: Map<String, Any?>) {
                    db.replaceOrThrow(table, null, values(row))
                }
                override fun delete(table: String, where: Map<String, Any?>) {
                    val keys = where.keys.toList()
                    db.delete(table, keys.joinToString(" AND ") { "$it = ?" }, keys.map { where[it].toString() }.toTypedArray())
                }
            }.block()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun value(c: Cursor, i: Int): Any? = when (c.getType(i)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
        else -> c.getString(i)
    }

    private fun values(row: Map<String, Any?>) = ContentValues().apply {
        for ((k, v) in row) when (v) {
            null -> putNull(k)
            is Long -> put(k, v)
            is Int -> put(k, v)
            is Boolean -> put(k, if (v) 1L else 0L)
            else -> put(k, v.toString())
        }
    }
}
