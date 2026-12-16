package com.propromote.app

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream

class StorageTest {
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
