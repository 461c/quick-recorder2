package com.propromote.app

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.*
import org.json.*
import java.time.*

data class Project(val id: Long, val name: String, val fields: List<String>)
data class Entry(val id: Long, val project: Long, val time: Long, val values: Map<String,String>) {
    fun local() = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
}

fun week(days: List<LocalDate>, today: LocalDate): List<Int> {
    val counts = days.groupingBy { it }.eachCount()
    return (6L downTo 0L).map { counts[today.minusDays(it)] ?: 0 }
}

class Records(context: Context): SQLiteOpenHelper(context,"records.db",null,1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY, name TEXT UNIQUE, fields TEXT)")
        db.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, project INTEGER, time INTEGER, details TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun projects() = readableDatabase.rawQuery("SELECT * FROM projects ORDER BY id",null).use { c ->
        buildList {
            while(c.moveToNext()) {
                val names = JSONArray(c.getString(2))
                add(Project(c.getLong(0),c.getString(1),List(names.length()){ names.getString(it) }))
            }
        }
    }
    fun entries() = readableDatabase.rawQuery("SELECT * FROM entries ORDER BY id DESC",null).use { c ->
        buildList {
            while(c.moveToNext()) {
                val data = JSONObject(c.getString(3))
                add(Entry(c.getLong(0),c.getLong(1),c.getLong(2),data.keys().asSequence().associateWith { data.getString(it) }))
            }
        }
    }
    fun save(p: Project) {
        val fields = ContentValues().apply {
            put("name",p.name)
            put("fields",JSONArray(p.fields).toString())
        }
        if (p.id == 0L) writableDatabase.insertOrThrow("projects",null,fields)
        else writableDatabase.update("projects",fields,"id=?",arrayOf(p.id.toString()))
    }
    fun record(project: Long, now: Long): Entry {
        val id = writableDatabase.insertOrThrow("entries",null,ContentValues().apply {
            put("project",project)
            put("time",now)
            put("details","{}")
        })
        return Entry(id,project,now,emptyMap())
    }
    fun update(e: Entry) {
        writableDatabase.execSQL("UPDATE entries SET details=? WHERE id=?",arrayOf(JSONObject(e.values).toString(),e.id))
    }
    fun delete(e: Entry) {
        writableDatabase.delete("entries","id=?",arrayOf(e.id.toString()))
    }
}
