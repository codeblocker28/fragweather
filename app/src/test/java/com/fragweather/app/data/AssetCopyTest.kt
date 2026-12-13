package com.fragweather.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/**
 * Regression tests for verified asset copies (AssetCopy): the committed
 * catalogue must match the packaged asset byte-for-byte, corruption is
 * detected, and a failed copy never leaves a partial target behind.
 */
class AssetCopyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    @Test
    fun `copies bytes and returns the source digest`() {
        val source = "perfume-db-bytes".toByteArray()
        val target = File(tempFolder.root, "perfumes_catalogue.db")
        val digest = AssetCopy.copyVerified(ByteArrayInputStream(source), target)
        assertEquals(sha256(source), digest)
        assertEquals(source.size.toLong(), target.length())
        assertTrue(target.isFile)
    }

    @Test
    fun `detects a corrupted destination`() {
        val original = "original".toByteArray()
        val target = File(tempFolder.root, "corrupted.db")
        target.writeBytes(original)
        val tampered = original.copyOf().also { it[0] = (it[0] + 1).toByte() }
        target.writeBytes(tampered)
        assertFalse(AssetCopy.verifyCopiedFile(target, sha256(original)))
        assertTrue(AssetCopy.verifyCopiedFile(target, sha256(tampered)))
    }

    @Test
    fun `rejects a corrupt source mid-stream and leaves no partial file`() {
        val target = File(tempFolder.root, "partial.db")
        val failing = object : InputStream() {
            private val data = "0123456789".toByteArray()
            private var pos = 0

            override fun read(): Int {
                if (pos >= 5) throw IOException("simulated disk failure")
                return if (pos < data.size) data[pos++].toInt() else -1
            }

            override fun read(buf: ByteArray, off: Int, len: Int): Int {
                if (pos >= 5) throw IOException("simulated disk failure")
                val n = minOf(len, data.size - pos, 5 - pos)
                System.arraycopy(data, pos, buf, off, n)
                pos += n
                return n
            }
        }
        try {
            AssetCopy.copyVerified(failing, target)
            org.junit.Assert.fail("expected IOException")
        } catch (_: IOException) {
            // expected
        }
        assertFalse(target.exists())
        assertFalse(File(tempFolder.root, "partial.db.tmp").exists())
    }

    @Test
    fun `handles an empty source`() {
        val target = File(tempFolder.root, "empty.db")
        val digest = AssetCopy.copyVerified(ByteArrayInputStream(ByteArray(0)), target)
        assertEquals(sha256(ByteArray(0)), digest)
        assertEquals(0L, target.length())
    }

    @Test
    fun `verifyCopiedFile rejects a missing file`() {
        assertFalse(AssetCopy.verifyCopiedFile(File(tempFolder.root, "nope.db"), "00"))
    }
}