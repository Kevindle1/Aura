package com.aura.tv.sources

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Gros fichiers chiffrés en flux (cache de catalogue de plusieurs dizaines de Mo) :
 * chiffrement d'enveloppe. Une clé de données AES-256 aléatoire par fichier, elle-même scellée
 * par le [Vault] (Keystore) ; le contenu est découpé en blocs AES-GCM de 256 Kio, chacun
 * authentifié. Mémoire bornée en lecture comme en écriture, quel que soit le volume.
 *
 * Format : "AUR1" | int longueur | clé scellée | { int longueur | IV(12) | bloc chiffré }* | int 0
 * L'index du bloc et le drapeau « dernier bloc » sont authentifiés (AAD) : ni réordonnancement ni troncature.
 */
class SealedFiles(private val vault: Vault, private val random: SecureRandom = SecureRandom()) {

    fun write(file: File, block: (OutputStream) -> Unit) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().buffered().use { raw -> writer(raw).use(block) }
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    fun <T> read(file: File, block: (InputStream) -> T): T = file.inputStream().buffered().use { raw -> reader(raw).use(block) }

    fun writer(out: OutputStream): OutputStream {
        val key = ByteArray(32).also(random::nextBytes)
        val data = DataOutputStream(out)
        data.write(MAGIC)
        val sealed = vault.seal(key)
        data.writeInt(sealed.size)
        data.write(sealed)
        return ChunkWriter(data, SecretKeySpec(key, "AES"))
    }

    fun reader(input: InputStream): InputStream {
        val data = DataInputStream(input)
        val magic = ByteArray(4).also(data::readFully)
        if (!magic.contentEquals(MAGIC)) throw IOException("Fichier chiffré inconnu")
        val sealed = ByteArray(data.readInt().also { require(it in 1..4096) }).also(data::readFully)
        return ChunkReader(data, SecretKeySpec(vault.open(sealed), "AES"))
    }

    private inner class ChunkWriter(private val out: DataOutputStream, private val key: SecretKeySpec) : OutputStream() {
        private val buffer = ByteArray(CHUNK)
        private var size = 0
        private var index = 0L
        private var closed = false

        override fun write(b: Int) {
            if (size == CHUNK) flushChunk(last = false)
            buffer[size++] = b.toByte()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            var o = off
            var l = len
            while (l > 0) {
                if (size == CHUNK) flushChunk(last = false)
                val n = minOf(l, CHUNK - size)
                System.arraycopy(b, o, buffer, size, n)
                size += n; o += n; l -= n
            }
        }

        private fun flushChunk(last: Boolean) {
            val iv = ByteArray(12).also(random::nextBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.updateAAD(aad(index++, last))
            val ct = cipher.doFinal(buffer, 0, size)
            out.writeInt(ct.size + 1)
            out.writeByte(if (last) 1 else 0)
            out.write(iv)
            out.write(ct)
            size = 0
        }

        override fun close() {
            if (closed) return
            closed = true
            flushChunk(last = true)
            out.flush()
        }
    }

    private class ChunkReader(private val input: DataInputStream, private val key: SecretKeySpec) : InputStream() {
        private var buffer = ByteArray(0)
        private var pos = 0
        private var index = 0L
        private var finished = false

        private fun next(): Boolean {
            if (finished) return false
            val len = try { input.readInt() } catch (e: EOFException) { throw IOException("Fichier chiffré tronqué", e) }
            if (len !in 1..(CHUNK + 64)) throw IOException("Bloc chiffré invalide")
            val last = input.readByte().toInt() == 1
            val iv = ByteArray(12).also(input::readFully)
            val ct = ByteArray(len - 1).also(input::readFully)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.updateAAD(aad(index++, last))
            buffer = cipher.doFinal(ct)
            pos = 0
            finished = last
            return true
        }

        override fun read(): Int {
            while (pos >= buffer.size) if (!next()) return -1
            return buffer[pos++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= buffer.size) if (!next()) return -1
            val n = minOf(len, buffer.size - pos)
            System.arraycopy(buffer, pos, b, off, n)
            pos += n
            return n
        }
    }

    private companion object {
        val MAGIC = "AUR1".toByteArray()
        const val CHUNK = 256 * 1024

        fun aad(index: Long, last: Boolean) = ByteArray(9).also {
            for (i in 0 until 8) it[i] = (index shr (56 - 8 * i)).toByte()
            it[8] = if (last) 1 else 0
        }
    }
}
