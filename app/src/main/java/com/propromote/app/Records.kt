package com.propromote.app

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.*
import org.json.*
import java.time.*

data class Project(val id: Long, val name: String, val fields: List<String>, val emoji: String = "📝", val specs:Map<String,FieldSpec> = emptyMap(),val position:Int=Int.MAX_VALUE)
data class Entry(val id: Long, val project: Long, val time: Long, val values: Map<String,String>, val photos:Map<String,String> = emptyMap()) {
    fun local() = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
}

internal fun minuteOf(time:Long)=Math.floorDiv(time,60000L)*60000L

fun week(days: List<LocalDate>, today: LocalDate): List<Int> {
    val counts = days.groupingBy { it }.eachCount()
    return (6L downTo 0L).map { counts[today.minusDays(it)] ?: 0 }
}

class Records(context: Context, databaseName:String="private.db"): SQLiteOpenHelper(context,databaseName,null,2,
    android.database.DatabaseErrorHandler { throw SQLiteException("Private database is corrupt") }) {
    private lateinit var vault:Vault
    override fun onCreate(db:SQLiteDatabase) {
        createPhotos(db)
        db.execSQL("CREATE TABLE metadata(wrapped BLOB NOT NULL)")
        db.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY AUTOINCREMENT, payload BLOB NOT NULL)")
        db.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, payload BLOB NOT NULL)")
        db.insertOrThrow("metadata",null,ContentValues().apply { put("wrapped",Vault.newWrappedKey()) })
    }
    private fun createPhotos(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE photos(token TEXT PRIMARY KEY, payload BLOB NOT NULL)")
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
        if(oldVersion<2) createPhotos(db)
    }
    override fun onOpen(db:SQLiteDatabase) {
        val wrapped=db.rawQuery("SELECT wrapped FROM metadata",null).use { check(it.moveToFirst()); it.getBlob(0) }
        vault=Vault.unwrap(wrapped)
    }
    private fun payload(table:String,id:Long,json:JSONObject)=ContentValues().apply {
        val bytes=json.toString().toByteArray()
        require(bytes.size<=1024*1024)
        put("payload",vault.seal("$table/$id",bytes))
    }
    private fun insert(db:SQLiteDatabase,table:String,json:JSONObject):Long {
        check(db.inTransaction())
        val id=db.insertOrThrow(table,null,ContentValues().apply { put("payload",ByteArray(0)) })
        check(db.update(table,payload(table,id,json),"id=?",arrayOf(id.toString()))==1)
        return id
    }
    private fun <T> read(table:String,decode:(Long,JSONObject)->T):List<T> =
        readableDatabase.rawQuery("SELECT id,payload FROM $table ORDER BY id",null).use { c ->
            buildList {
                while(c.moveToNext()) {
                    val id=c.getLong(0)
                    val data=JSONObject(String(vault.open("$table/$id",c.getBlob(1)),Charsets.UTF_8))
                    add(decode(id,data))
                }
            }
        }
    fun projects()=read("projects") { id,data ->
        val names=data.getJSONArray("fields")
        Project(id,data.getString("name"),List(names.length()){ names.getString(it) },data.getString("emoji"),decodeSpecs(data),data.optInt("position",Int.MAX_VALUE))
    }.sortedBy { it.position }
    fun entries()=read("entries") { id,data ->
        val fields=data.getJSONObject("values")
        Entry(id,data.getLong("project"),minuteOf(data.getLong("time")),fields.keys().asSequence().associateWith {fields.getString(it)},photoRefs(data))
    }.sortedWith(compareByDescending<Entry>{it.time}.thenByDescending{it.id})

    private fun projectData(p:Project)=JSONObject().put("name",p.name).put("emoji",p.emoji).put("fields",JSONArray(p.fields)).put("specs",encodeSpecs(p.specs)).put("position",p.position)
    private fun entryData(e:Entry)=JSONObject().put("project",e.project).put("time",minuteOf(e.time)).put("values",JSONObject(e.values)).put("photos",JSONObject(e.photos))
    fun reorder(ids:List<Long>) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            val saved=projects().associateBy { it.id }
            require(ids.size==ids.toSet().size)
            ids.mapNotNull { saved[it] }.forEachIndexed { index,p ->
                if(index!=p.position) {
                    val updated=payload("projects",p.id,projectData(p.copy(position=index)))
                    check(db.update("projects",updated,"id=?",arrayOf(p.id.toString()))==1)
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun save(p:Project) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            val all=projects()
            require(all.none { it.id!=p.id && it.name==p.name })
            if(p.id==0L) insert(db,"projects",projectData(p))
            else check(db.update("projects",payload("projects",p.id,projectData(p.copy(position=all.first { it.id==p.id }.position))),"id=?",arrayOf(p.id.toString()))==1)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun record(project:Long,now:Long):Entry {
        val db=writableDatabase
        db.beginTransaction()
        try {
            check(db.rawQuery("SELECT 1 FROM projects WHERE id=?",arrayOf(project.toString())).use { it.moveToFirst() })
            val e=Entry(0,project,minuteOf(now),emptyMap())
            val id=insert(db,"entries",entryData(e))
            db.setTransactionSuccessful()
            return e.copy(id=id)
        } finally { db.endTransaction() }
    }
    fun deleteRows(project:Long,ids:Set<Long>) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            entries().filter { it.project==project && it.id in ids }.forEach { delete(it) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun deleteProject(id:Long) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            entries().filter { it.project==id }.forEach { delete(it) }
            db.delete("projects","id=?",arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    private fun photoRefs(data:JSONObject):Map<String,String> {
        val obj=data.optJSONObject("photos") ?: return emptyMap()
        return obj.keys().asSequence().associateWith { obj.getString(it) }
    }
    fun photo(id:String):ByteArray {
        return readableDatabase.rawQuery("SELECT payload FROM photos WHERE token=?",arrayOf(id)).use {
            check(it.moveToFirst())
            vault.open("photo/$id",it.getBlob(0))
        }
    }
    private fun putPhoto(bytes:ByteArray):String {
        require(bytes.size in 1..1024*1024)
        val token=java.util.UUID.randomUUID().toString()
        writableDatabase.insertOrThrow("photos",null,ContentValues().apply {
            put("token",token)
            put("payload",vault.seal("photo/$token",bytes))
        })
        return token
    }
    private fun purge(id:Long,keep:Collection<String>) {
        writableDatabase.rawQuery("SELECT payload FROM entries WHERE id=?",arrayOf(id.toString())).use {
            check(it.moveToFirst())
            val old=photoRefs(JSONObject(String(vault.open("entries/$id",it.getBlob(0)),Charsets.UTF_8)))
            for(token in old.values) if(token !in keep) writableDatabase.delete("photos","token=?",arrayOf(token))
        }
    }
    fun attachImage(e:Entry,key:String,bytes:ByteArray):Entry {
        val db=writableDatabase
        db.beginTransaction()
        try {
            val changed=e.copy(photos=e.photos+(key to putPhoto(bytes)),values=e.values-key)
            update(changed)
            db.setTransactionSuccessful()
            return changed
        } finally { bytes.fill(0); db.endTransaction() }
    }
    fun update(e:Entry) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            purge(e.id,e.photos.values)
            check(db.update("entries",payload("entries",e.id,entryData(e)),"id=?",arrayOf(e.id.toString()))==1)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun delete(e:Entry) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            purge(e.id,emptyList())
            db.delete("entries","id=?",arrayOf(e.id.toString()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun exportJson(includeImages:Boolean=false):String {
        val ps=JSONArray()
        for(p in projects()) ps.put(projectData(p).put("id",p.id))
        val es=JSONArray()
        for(e in entries().asReversed()) {
            val data=entryData(e)
            if(!includeImages) data.remove("photos")
            es.put(data)
        }
        return JSONObject().put("format","quick-recorder2/1").put("projects",ps).put("entries",es).toString()
    }

    private fun digest(bytes:ByteArray)=android.util.Base64.encodeToString(
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes),android.util.Base64.NO_WRAP)
    fun exportArchive(out:java.io.OutputStream,password:CharArray,includeImages:Boolean,mode:ZipMode=ZipMode.FULL) {
        val json=exportJson(includeImages)
        val ids=if(includeImages) entries().flatMap { it.photos.values }.distinct() else emptyList()
        val manifest=if(mode==ZipMode.RECORDS && ids.isNotEmpty()) {
            val checks=JSONObject()
            for(id in ids) {
                val bytes=photo(id)
                try { checks.put(id,digest(bytes)) } finally { bytes.fill(0) }
            }
            JSONObject(json).put("publicImageHashes",checks).toString()
        } else json
        Archive.write(out,manifest,password,ids,mode,::photo)
    }
    fun importArchive(input:java.io.InputStream,password:CharArray) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            val files=mutableMapOf<String,String>()
            var checks:JSONObject?=null
            val json=Archive.read(input,password,plainImages={ text ->
                checks=JSONObject(text).optJSONObject("publicImageHashes")
                checks!=null
            }) { id,bytes ->
                checks?.let { require(it.getString(id)==digest(bytes)) }
                require(id !in files && files.size<100000)
                validatePhoto(bytes)
                files[id]=putPhoto(bytes)
            }
            restore(json,files)
            check(files.isEmpty())
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun restore(json: String,files:MutableMap<String,String> = mutableMapOf()) {
        val root = JSONObject(json)
        require(root.getString("format")=="quick-recorder2/1")
        val ps = root.getJSONArray("projects")
        val es = root.getJSONArray("entries")
        require(ps.length()<=5000 && es.length()<=100000)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = projects().associateBy { it.name }.toMutableMap()
            val ids = mutableMapOf<Long,Long>()
            for(i in 0 until ps.length()) {
                val obj = ps.getJSONObject(i)
                val name = obj.getString("name")
                val fields = obj.getJSONArray("fields")
                val src = Project(0,name,List(fields.length()){ fields.getString(it) },obj.getString("emoji"),decodeSpecs(obj))
                require(name.isNotBlank() && src.emoji.isNotBlank() && src.fields.none { it.isBlank() })
                var candidate = name
                var suffix = 2
                while(existing.containsKey(candidate) && existing.getValue(candidate).copy(id=0,name=name,position=Int.MAX_VALUE)!=src) {
                    candidate = name + " (" + suffix++ + ")"
                }
                if(candidate !in existing) {
                    val p=src.copy(name=candidate)
                    existing[candidate]=p.copy(id=insert(db,"projects",projectData(p)))
                }
                require(ids.put(obj.getLong("id"),existing.getValue(candidate).id)==null)
            }
            for(i in 0 until es.length()) {
                val obj = es.getJSONObject(i)
                val data = obj.getJSONObject("values")
                require(data.keys().asSequence().all { it.isNotBlank() && data.get(it) is String })
                val time=obj.getLong("time")
                require(time in -62135596800000L..253402300799999L)
                val photos=photoRefs(obj).mapValues { requireNotNull(files.remove(it.value)) }
                insert(db,"entries",JSONObject().put("photos",JSONObject(photos)).put("project",ids.getValue(obj.getLong("project"))).put("time",minuteOf(time)).put("values",data))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
}
