package com.propromote.app

import java.io.*
import net.lingala.zip4j.io.inputstream.ZipInputStream
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod

enum class ZipMode(val title:String) { FULL("全部加密"), RECORDS("仅加密记录"), PLAIN("不加密") }

internal object Archive {
    private const val LIMIT=16*1024*1024
    fun needsPassword(input:InputStream):Boolean {
        val header=DataInputStream(input)
        require(header.readInt()==0x504b0304)
        header.readUnsignedShort()
        return (header.readUnsignedByte() and 1)!=0
    }
    private fun entry(path:String,encrypted:Boolean)=ZipParameters().apply {
        fileNameInZip=path
        isEncryptFiles=encrypted
        if(encrypted) {
            encryptionMethod=EncryptionMethod.AES
            aesKeyStrength=AesKeyStrength.KEY_STRENGTH_256
        }
    }
    fun write(out:OutputStream,json:String,password:CharArray,photos:List<String> = emptyList(),mode:ZipMode=ZipMode.FULL,load:(String)->ByteArray = {error("Missing image")}) {
        require(if(mode==ZipMode.PLAIN) password.isEmpty() else password.size>=12)
        val plain=json.toByteArray()
        try {
            require(plain.size<=LIMIT)
            val stream=if(mode==ZipMode.PLAIN) ZipOutputStream(out) else ZipOutputStream(out,password)
            stream.use { zip ->
                zip.putNextEntry(entry("records.json",mode!=ZipMode.PLAIN))
                zip.write(plain)
                zip.closeEntry()
                for(id in photos) {
                    val bytes=load(id)
                    try {
                        zip.putNextEntry(entry("images/$id.jpg",mode==ZipMode.FULL))
                        zip.write(bytes)
                        zip.closeEntry()
                    } finally { bytes.fill(0) }
                }
            }
        } finally { plain.fill(0) }
    }
    fun read(input:InputStream,password:CharArray,plainImages:(String)->Boolean={false},store:(String,ByteArray)->Unit={_,_->error("Unexpected attachment")}):String {
        val encrypted=password.isNotEmpty()
        return (if(encrypted) ZipInputStream(input,password) else ZipInputStream(input)).use { zip ->
            val entry=requireNotNull(zip.nextEntry)
            require(entry.fileName=="records.json" && entry.isEncrypted==encrypted)
            if(encrypted) require(
                entry.encryptionMethod==EncryptionMethod.AES &&
                entry.aesExtraDataRecord?.aesKeyStrength==AesKeyStrength.KEY_STRENGTH_256)
            val text=readLimited(zip)
            val protectImages=encrypted && !plainImages(text)
            while(true) {
                val item=zip.nextEntry ?: break
                require(item.isEncrypted==protectImages)
                if(protectImages) require(item.encryptionMethod==EncryptionMethod.AES &&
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
