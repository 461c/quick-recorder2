package com.propromote.app

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.*
import org.json.*
import java.time.*

data class Project(val id: Long, val name: String, val fields: List<String>, val emoji: String = "📝")
data class Entry(val id: Long, val project: Long, val time: Long, val values: Map<String,String>) {
    fun local() = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
}

fun week(days: List<LocalDate>, today: LocalDate): List<Int> {
    val counts = days.groupingBy { it }.eachCount()
    return (6L downTo 0L).map { counts[today.minusDays(it)] ?: 0 }
}

class Records(context: Context): SQLiteOpenHelper(context,"records.db",null,2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY, name TEXT UNIQUE, fields TEXT)")
        db.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, project INTEGER, time INTEGER, details TEXT)")
        onUpgrade(db,1,2)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if(oldVersion < 2) {
            db.execSQL("ALTER TABLE projects ADD COLUMN emoji TEXT NOT NULL DEFAULT '📝'")
            db.execSQL("ALTER TABLE entries ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
        }
    }

    fun projects() = readableDatabase.rawQuery("SELECT * FROM projects ORDER BY id",null).use { c ->
        buildList {
            while(c.moveToNext()) {
                val names = JSONArray(c.getString(2))
                add(Project(c.getLong(0),c.getString(1),List(names.length()){ names.getString(it) },c.getString(3)))
            }
        }
    }
    fun entries() = readableDatabase.rawQuery("SELECT * FROM entries ORDER BY time DESC, id DESC",null).use { c ->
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
            put("emoji",p.emoji)
            put("fields",JSONArray(p.fields).toString())
        }
        if (p.id == 0L) writableDatabase.insertOrThrow("projects",null,fields)
        else writableDatabase.update("projects",fields,"id=?",arrayOf(p.id.toString()))
    }
    fun record(project: Long, now: Long): Entry {
        // A tile tap and a project deletion can arrive from separate connections.
        val db=writableDatabase
        db.beginTransaction()
        try {
            val exists=db.rawQuery("SELECT 1 FROM projects WHERE id=?",arrayOf(project.toString())).use { it.moveToFirst() }
            if(!exists) throw SQLiteException("Project no longer exists")
            val id=db.insertOrThrow("entries",null,ContentValues().apply {
                put("project",project)
                put("time",now)
                put("details","{}")
            })
            db.setTransactionSuccessful()
            return Entry(id,project,now,emptyMap())
        } finally { db.endTransaction() }
    }
    fun deleteProject(id:Long) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            val args=arrayOf(id.toString())
            db.delete("entries","project=?",args)
            db.delete("projects","id=?",args)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun update(e: Entry) {
        writableDatabase.execSQL("UPDATE entries SET details=?,time=? WHERE id=?",arrayOf(JSONObject(e.values).toString(),e.time,e.id))
    }
    fun delete(e: Entry) {
        writableDatabase.delete("entries","id=?",arrayOf(e.id.toString()))
    }

    fun exportJson(): String {
        val ps = JSONArray()
        for(p in projects()) ps.put(JSONObject().put("id",p.id).put("name",p.name)
            .put("emoji",p.emoji).put("fields",JSONArray(p.fields)))
        val es = JSONArray()
        for(e in entries().asReversed()) es.put(JSONObject().put("project",e.project)
            .put("time",e.time).put("values",JSONObject(e.values)))
        return JSONObject().put("format","quick-recorder2/1").put("projects",ps).put("entries",es).toString()
    }

    fun restore(json: String) {
        val root = JSONObject(json)
        require(root.getString("format")=="quick-recorder2/1")
        val ps = root.getJSONArray("projects")
        val es = root.getJSONArray("entries")
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = projects().associateBy { it.name }.toMutableMap()
            val ids = mutableMapOf<Long,Long>()
            for(i in 0 until ps.length()) {
                val obj = ps.getJSONObject(i)
                val name = obj.getString("name")
                val fields = obj.getJSONArray("fields")
                val src = Project(0,name,List(fields.length()){ fields.getString(it) },obj.getString("emoji"))
                require(name.isNotBlank() && src.emoji.isNotBlank() && src.fields.none { it.isBlank() })
                var candidate = name
                var suffix = 2
                while(existing.containsKey(candidate) && existing.getValue(candidate).copy(id=0,name=name)!=src) {
                    candidate = name + " (" + suffix++ + ")"
                }
                if(candidate !in existing) {
                    save(src.copy(name=candidate))
                    existing[candidate] = projects().last()
                }
                require(ids.put(obj.getLong("id"),existing.getValue(candidate).id)==null)
            }
            for(i in 0 until es.length()) {
                val obj = es.getJSONObject(i)
                val data = obj.getJSONObject("values")
                require(data.keys().asSequence().all { it.isNotBlank() && data.get(it) is String })
                db.insertOrThrow("entries",null,ContentValues().apply {
                    put("project",ids.getValue(obj.getLong("project")))
                    put("time",obj.getLong("time"))
                    put("details",data.toString())
                })
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
}
