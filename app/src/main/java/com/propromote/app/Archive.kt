package com.propromote.app

import java.io.*
import net.lingala.zip4j.io.inputstream.ZipInputStream
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod

internal object Archive {
    private const val LIMIT=16*1024*1024
    fun write(out:OutputStream,json:String,password:CharArray,photos:List<String> = emptyList(),load:(String)->ByteArray = {error("Missing image")}) {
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
                for(id in photos) {
                    val bytes=load(id)
                    try {
                        val photo=ZipParameters().apply {
                            fileNameInZip="images/$id.jpg"
                            isEncryptFiles=true
                            encryptionMethod=EncryptionMethod.AES
                            aesKeyStrength=AesKeyStrength.KEY_STRENGTH_256
                        }
                        zip.putNextEntry(photo)
                        zip.write(bytes)
                        zip.closeEntry()
                    } finally { bytes.fill(0) }
                }
            }
        } finally { plain.fill(0) }
    }
    fun read(input:InputStream,password:CharArray,store:(String,ByteArray)->Unit={_,_->error("Unexpected attachment")}):String {
        require(password.isNotEmpty())
        return ZipInputStream(input,password).use { zip ->
            val entry=requireNotNull(zip.nextEntry)
            require(entry.fileName=="records.json" && entry.isEncrypted &&
                entry.encryptionMethod==EncryptionMethod.AES &&
                entry.aesExtraDataRecord?.aesKeyStrength==AesKeyStrength.KEY_STRENGTH_256)
            val text=readLimited(zip)
            while(true) {
                val item=zip.nextEntry ?: break
                require(item.isEncrypted && item.encryptionMethod==EncryptionMethod.AES &&
                    item.aesExtraDataRecord?.aesKeyStrength==AesKeyStrength.KEY_STRENGTH_256)
                val id=requireNotNull(Regex("images/([a-f0-9-]{36})[.]jpg").matchEntire(item.fileName)).groupValues[1]
                val bytes=readBytes(zip,1024*1024)
                try { store(id,bytes) } finally { bytes.fill(0) }
            }
            text
        }
    }
    fun readLimited(input:InputStream)=String(readBytes(input,LIMIT),Charsets.UTF_8)
    private fun readBytes(input:InputStream,limit:Int):ByteArray {
        val buffer=ByteArray(8192)
        val out=ByteArrayOutputStream()
        while(true) {
            val n=input.read(buffer)
            if(n<0) break
            require(n>0 && out.size()+n<=limit)
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }
}
