package com.propromote.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// Fresh IV for each write. Authenticate the row type and identity as well as its contents.
internal class Vault(private val key:SecretKey) {
    fun seal(label:String,plain:ByteArray):ByteArray {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key)
        cipher.updateAAD(label.toByteArray())
        require(cipher.iv.size==12)
        return cipher.iv+cipher.doFinal(plain)
    }
    fun open(label:String,blob:ByteArray):ByteArray {
        require(blob.size>=28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,blob,0,12))
        cipher.updateAAD(label.toByteArray())
        return cipher.doFinal(blob,12,blob.size-12)
    }
    companion object {
        private const val ALIAS="recorder.wrap.v1"
        private fun wrapping(create:Boolean):Vault {
            val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key=store.getKey(ALIAS,null) as? SecretKey
            if(key!=null) return Vault(key)
            check(create)
            val spec=KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
            val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
            generator.init(spec)
            return Vault(generator.generateKey())
        }
        fun sealAlias(slot:Int,text:String):String=android.util.Base64.encodeToString(
            wrapping(true).seal("shortcut/$slot",text.toByteArray()),android.util.Base64.NO_WRAP)
        fun openAlias(slot:Int,blob:String):String=String(
            wrapping(false).open("shortcut/$slot",android.util.Base64.decode(blob,android.util.Base64.NO_WRAP)),Charsets.UTF_8)
        fun newWrappedKey():ByteArray {
            val bytes=ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
            return try { wrapping(true).seal("records-key-v1",bytes) } finally { bytes.fill(0) }
        }
        fun unwrap(blob:ByteArray):Vault {
            val bytes=wrapping(false).open("records-key-v1",blob)
            return try { Vault(SecretKeySpec(bytes,"AES")) } finally { bytes.fill(0) }
        }
    }
}
