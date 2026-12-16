package com.propromote.app

import java.io.*
import net.lingala.zip4j.io.inputstream.ZipInputStream
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod

internal object Archive {
    private const val LIMIT=16*1024*1024
    fun write(out:OutputStream,json:String,password:CharArray) {
        require(password.size>=12)
        val plain=json.toByteArray()
        try {
            require(plain.size<=LIMIT)
            ZipOutputStream(out,password).use { zip ->
                val entry=ZipParameters().apply {
                    fileNameInZip="records.json"
                    isEncryptFiles=true
                    encryptionMethod=EncryptionMethod.AES
                    aesKeyStrength=AesKeyStrength.KEY_STRENGTH_256
                }
                zip.putNextEntry(entry)
                zip.write(plain)
                zip.closeEntry()
            }
        } finally { plain.fill(0) }
    }
    fun read(input:InputStream,password:CharArray):String {
        require(password.isNotEmpty())
        return ZipInputStream(input,password).use { zip ->
            val entry=requireNotNull(zip.nextEntry)
            require(entry.fileName=="records.json" && entry.isEncrypted &&
                entry.encryptionMethod==EncryptionMethod.AES &&
                entry.aesExtraDataRecord?.aesKeyStrength==AesKeyStrength.KEY_STRENGTH_256)
            val text=readLimited(zip)
            require(zip.nextEntry==null)
            text
        }
    }
    fun readLimited(input:InputStream):String {
        val buffer=ByteArray(8192)
        val out=ByteArrayOutputStream()
        while(true) {
            val n=input.read(buffer)
            if(n<0) break
            require(n>0 && out.size()+n<=LIMIT)
            out.write(buffer,0,n)
        }
        return out.toString("UTF-8")
    }
}
