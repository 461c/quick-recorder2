package com.propromote.app

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import javax.crypto.spec.SecretKeySpec

class PrivacyTest {
    private val text="""{"private":"机密 🌿 8b6230c0","time":12345}"""
    private val password="备份测试-strong-Random-2026".toCharArray()
    @Test fun encryptedZipRoundTrip() {
        val out=ByteArrayOutputStream()
        Archive.write(out,text,password)
        val bytes=out.toByteArray()
        assertFalse(String(bytes).contains("8b6230c0"))
        assertEquals(text,Archive.read(bytes.inputStream(),password))
        assertThrows(Exception::class.java) { Archive.read(bytes.inputStream(),"wrong".toCharArray()) }
        assertThrows(Exception::class.java) { Archive.read(bytes.copyOf(50).inputStream(),password) }
        val corrupt=bytes.clone()
        corrupt[76]=(corrupt[76].toInt() xor 1).toByte()
        assertThrows(Exception::class.java) { Archive.read(corrupt.inputStream(),password) }
    }
    @Test fun refusesCleartextAndWeakExport() {
        assertThrows(Exception::class.java) { Archive.read(text.byteInputStream(),password) }
        assertThrows(Exception::class.java) { Archive.write(ByteArrayOutputStream(),text,"short".toCharArray()) }
        val out=ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use {
            it.putNextEntry(java.util.zip.ZipEntry("records.json"))
            it.write(text.toByteArray())
        }
        assertThrows(Exception::class.java) { Archive.read(out.toByteArray().inputStream(),password) }
    }
    @Test fun authenticatedRecords() {
        val vault=Vault(SecretKeySpec(ByteArray(32),"AES"))
        val label="entries/7"
        val blob=vault.seal(label,text.toByteArray())
        assertFalse(blob.contentEquals(vault.seal(label,text.toByteArray())))
        assertEquals(text,String(vault.open(label,blob)))
        assertThrows(Exception::class.java) { vault.open("entries/8",blob) }
        blob[15]=(blob[15].toInt() xor 1).toByte()
        assertThrows(Exception::class.java) { vault.open(label,blob) }
    }
}
