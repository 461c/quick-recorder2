package com.propromote.app

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream

class StorageTest {
    @Test fun shortcutLabelsAndMasking() {
        val lang=UiLanguage.SIMPLIFIED
        val project=Project(1,"晨跑",emptyList(),"🏃")
        fun label(mode:ShortcutMode,mask:Boolean=false)=shortcutName(2,lang,mode,project,"训练",mask)
        assertEquals("🏃 晨跑",label(ShortcutMode.PROJECT))
        assertEquals("🏃",label(ShortcutMode.EMOJI))
        assertEquals("瞬记 2",label(ShortcutMode.HIDDEN))
        assertEquals("训练",label(ShortcutMode.ALIAS))
        for(mode in ShortcutMode.entries) assertEquals("瞬记 2",label(mode,true))
        assertEquals("瞬记",shortcutName(0,lang,ShortcutMode.ALIAS,project," ",false))
        val encrypted=Vault.sealAlias(2,"训练")
        assertEquals("训练",Vault.openAlias(2,encrypted))
        assertThrows(Exception::class.java) { Vault.openAlias(3,encrypted) }
    }

    @Test fun defaultsReorderAndPixels() {
        assertEquals(fieldKey("",Kind.SINGLE),fieldKey("  ",Kind.MULTI))
        val defaults=listOf(Kind.TEXT,Kind.PHOTO,Kind.STARS,Kind.SINGLE).map { fieldKey("",it) }
        assertEquals(4,defaults.distinct().size)
        assertEquals("Text",fieldTitle(defaults.first(),UiLanguage.ENGLISH))
        assertEquals("文字",fieldTitle(defaults.first(),UiLanguage.TRADITIONAL))
        assertEquals("文本",fieldTitle("文本",UiLanguage.ENGLISH))
        for(year in listOf(2023,2024,2028,2012)) {
            val days=pixelWeeks(year).flatten().filterNotNull()
            val start=java.time.LocalDate.of(year,1,1)
            assertEquals(List(start.lengthOfYear()) { start.plusDays(it.toLong()) },days)
        }
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file="test-"+java.util.UUID.randomUUID()+".db"
        try {
            Records(context,file).use { db ->
                db.save(Project(0,"A",defaults))
                db.save(Project(0,"B",emptyList()))
                db.save(Project(0,"C",emptyList()))
                val first=db.projects().first()
                db.update(db.record(first.id,60000).copy(values=mapOf(defaults.first() to "memo")))
                val order=orderedProjects(db.projects(),0,2)
                db.reorder(order.map { it.id })
                db.save(first.copy(name="D"))
            }
            Records(context,file).use { db ->
                assertEquals(listOf("B","C","D"),db.projects().map { it.name })
                assertEquals(defaults,db.projects().last().fields)
                assertEquals("memo",db.entries().single().values[defaults.first()])
                val json=db.exportJson()
                db.projects().forEach { db.deleteProject(it.id) }
                db.restore(json)
                assertEquals(listOf("B","C","D"),db.projects().map { it.name })
                assertEquals(defaults,db.projects().last().fields)
                assertEquals("memo",db.entries().single().values[defaults.first()])
            }
        } finally { context.deleteDatabase(file) }
    }

    @Test fun ringRequiresTwoProjectsWithEntriesInScope() {
        val projects=listOf(Project(1,"A",emptyList()),Project(2,"B",emptyList()))
        val first=Entry(1,1,0,emptyMap())
        val second=first.copy(id=2,project=2)
        assertNull(projectShares(emptyList(),projects))
        assertNull(projectShares(listOf(first),projects))
        assertNull(projectShares(listOf(first,first.copy(id=3)),projects))
        assertNull(projectShares(listOf(first,second),projects.take(1)))
        assertEquals(mapOf(1L to 2,2L to 1),projectShares(listOf(first,first.copy(id=3),second),projects))
    }

    @Test fun sharesAndCalendarBoundaries() {
        val counts=listOf(1,2,1)
        assertEquals(listOf(90f,180f,90f),ringSweeps(counts))
        val jan=java.time.LocalDate.of(2024,1,1)
        fun record(day:java.time.LocalDate,id:Long)=Entry(id,1L,
            day.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),emptyMap())
        val rows=listOf(record(jan.plusYears(1),4),record(jan.plusDays(59),3),record(jan,2),record(jan.minusDays(1),1))
        assertEquals(listOf(2L,3L),entriesInRange(jan,2,rows).map { it.id })
        assertEquals(listOf(3L),entriesInRange(jan.plusMonths(1),1,rows).map { it.id })
        assertEquals(listOf(2L),entriesInRange(jan,0,rows).map { it.id })
    }

    @Test fun widgetLayoutsInflateAsRemoteViews() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        instrumentation.runOnMainSync {
            for(layout in listOf(R.layout.widget_quick,R.layout.widget_summary,R.layout.widget_month)) {
                val root=android.widget.RemoteViews(context.packageName,layout)
                    .apply(context,android.widget.FrameLayout(context))
                assertEquals(R.id.widget_root,root.id)
                assertNotNull(root.findViewById<android.widget.TextView>(R.id.widget_title))
            }
        }
    }

    @Test fun minutePrecisionAndScopedBatchDelete() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file="test-"+java.util.UUID.randomUUID()+".db"
        Records(context,file).use { db ->
            db.save(Project(0,"first",emptyList()))
            db.save(Project(0,"second",emptyList()))
            val (first,second)=db.projects()
            val a=db.record(first.id,61000)
            val b=db.record(first.id,119999)
            val c=db.record(second.id,120050)
            val d=db.record(first.id,120202)
            assertEquals(60000L,a.time)
            assertEquals(a.time,b.time)
            assertTrue(db.entries().all { it.time%60000L==0L })
            db.deleteRows(first.id,setOf(a.id,b.id,c.id))
            assertEquals(setOf(c.id,d.id),db.entries().map { it.id }.toSet())
            assertEquals(2,db.projects().size)
        }
        context.deleteDatabase(file)
    }

    @Test fun encryptedPhotosAreOptionalAndRestorable() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file="test-"+java.util.UUID.randomUUID()+".db"
        val specs=mapOf("picture" to FieldSpec(Kind.PHOTO),"tags" to FieldSpec(Kind.MULTI,listOf("A","B")),"value" to FieldSpec(Kind.NUMBER))
        val bytes=ByteArrayOutputStream().also {
            android.graphics.Bitmap.createBitmap(32,32,android.graphics.Bitmap.Config.ARGB_8888)
                .compress(android.graphics.Bitmap.CompressFormat.JPEG,85,it)
        }.toByteArray()
        val pass="Test-Only-Long-Pass-321".toCharArray()
        val with=ByteArrayOutputStream()
        val without=ByteArrayOutputStream()
        Records(context,file).use { db ->
            db.save(Project(0,"sample",specs.keys.toList(),specs=specs))
            val row=db.record(db.projects().single().id,1712345678901).copy(values=mapOf("tags" to "A\nB","value" to "12.5"))
            db.attachImage(row,"picture",bytes.clone())
            db.exportArchive(with,pass,true)
            db.exportArchive(without,pass,false)
            assertEquals(1,db.entries().single().photos.size)
            assertFalse(String(without.toByteArray()).contains("images/"))
            assertFalse(Archive.read(without.toByteArray().inputStream(),pass).contains("\"photos\""))
        }
        for(mode in ZipMode.entries) {
            val password=if(mode==ZipMode.PLAIN) charArrayOf() else pass
            val out=ByteArrayOutputStream()
            Records(context,file).use { it.exportArchive(out,password,true,mode) }
            val data=out.toByteArray()
            assertEquals(mode!=ZipMode.PLAIN,Archive.needsPassword(data.inputStream()))
            val archive=java.io.File.createTempFile("zip-test",".zip",context.cacheDir)
            try {
                archive.writeBytes(data)
                net.lingala.zip4j.ZipFile(archive).use { zip ->
                    val json=zip.fileHeaders.single { it.fileName=="records.json" }
                    val image=zip.fileHeaders.single { it.fileName.startsWith("images/") }
                    assertEquals(mode!=ZipMode.PLAIN,json.isEncrypted)
                    assertEquals(mode==ZipMode.FULL,image.isEncrypted)
                    if(!image.isEncrypted) assertArrayEquals(bytes,zip.getInputStream(image).use { it.readBytes() })
                }
            } finally { archive.delete() }
            val target="test-"+java.util.UUID.randomUUID()+".db"
            try {
                Records(context,target).use { db ->
                    if(mode!=ZipMode.PLAIN) {
                        assertThrows(Exception::class.java) { db.importArchive(data.inputStream(),"wrong-password".toCharArray()) }
                        assertTrue(db.projects().isEmpty())
                    }
                    db.importArchive(data.inputStream(),password)
                    val restored=db.entries().single()
                    assertEquals("12.5",restored.values["value"])
                    assertArrayEquals(bytes,db.photo(restored.photos.getValue("picture")))
                }
            } finally { context.deleteDatabase(target) }
        }
        Records(context,file).use { db ->
            db.importArchive(without.toByteArray().inputStream(),pass)
            assertTrue(db.entries().first().photos.isEmpty())
            db.importArchive(with.toByteArray().inputStream(),pass)
            assertEquals(specs,db.projects().single().specs)
            val e=db.entries().first()
            assertEquals("A\nB",e.values["tags"])
            assertEquals("12.5",e.values["value"])
            val token=e.photos.getValue("picture")
            assertArrayEquals(bytes,db.photo(token))
            db.delete(e)
            assertThrows(Exception::class.java) { db.photo(token) }
            assertArrayEquals(bytes,db.photo(db.entries().last().photos.getValue("picture")))
        }
        context.deleteDatabase(file)
    }

    @Test fun legacyToEncryptedToZip() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val testDB="test-"+java.util.UUID.randomUUID()+".db"
        val marker="private-fixture-bc87"
        val raw="""{"format":"quick-recorder2/1","projects":[{"id":17,"name":"$marker","fields":["note"],"emoji":"🌿"}],"entries":[{"project":17,"time":1712345678901,"values":{"note":"$marker"}}]}"""
        val password="test-only-backup-321".toCharArray()
        val exported=ByteArrayOutputStream()
        Records(context,testDB).use { db ->
            db.restore(raw)
            Archive.write(exported,db.exportJson(),password)
            assertThrows(Exception::class.java) { db.restore(raw.replace("17,\"time", "42,\"time")) }
            assertEquals(1,db.entries().size)
        }
        assertFalse(context.getDatabasePath(testDB).readBytes().toString(Charsets.ISO_8859_1).contains(marker))
        Records(context,testDB).use { db ->
            val project=db.projects().single()
            assertEquals(marker,project.name)
            val e=db.entries().single()
            assertEquals(marker,e.values["note"])
            db.update(e.copy(values=mapOf("note" to "changed")))
            assertEquals("changed",db.entries().single().values["note"])
            db.record(project.id,12345678)
            db.restore(Archive.read(exported.toByteArray().inputStream(),password))
            assertEquals(3,db.entries().size)
            db.deleteProject(project.id)
            assertTrue(db.entries().isEmpty())
        }
        context.deleteDatabase(testDB)
    }
}
