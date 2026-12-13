package com.fragweather.app.data

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/**
 * Verified copy of a packaged asset into app-private storage.
 *
 * The APK's v2 signature already authenticates assets/perfumes.db, but the
 * on-device copy can still be truncated or corrupted (interrupted copy, disk
 * error, leftover temp file). Copy-and-verify makes a bad copy fail loudly and
 * trigger a re-copy instead of being opened read-only and crashing or serving
 * stale/partial catalogue rows.
 *
 * Pure JVM (no Android imports) so the hashing/commit logic is unit-testable.
 */
object AssetCopy {

    class CopyIntegrityException(message: String) : IOException(message)

    /**
     * Copies [input] to [target] via a temp file + atomic rename, then verifies
     * the committed bytes against SHA-256 of the source.
     *
     * @return the lowercase hex SHA-256 of the committed copy.
     * @throws CopyIntegrityException if the copy is short or corrupted; the
     * target is deleted in that case so a bad file is never left behind.
     */
    fun copyVerified(input: InputStream, target: File, bufferSize: Int = 64 * 1024): String {
        require(bufferSize > 0) { "bufferSize must be positive" }
        val parent = target.parentFile ?: throw IOException("Target directory is unknown: $target")
        if (!parent.isDirectory && !parent.mkdirs()) {
            throw IOException("Cannot create directory: $parent")
        }
        val tmp = File(parent, "${target.name}.tmp")
        val sourceDigest = MessageDigest.getInstance("SHA-256")
        try {
            input.use { source ->
                tmp.outputStream().use { destination ->
                    val buffer = ByteArray(bufferSize)
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        sourceDigest.update(buffer, 0, read)
                        destination.write(buffer, 0, read)
                    }
                }
            }
            val expected = sourceDigest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            if (!verifyCopiedFile(target, expected)) {
                target.delete()
                throw CopyIntegrityException("Copy of ${target.name} failed SHA-256 verification")
            }
            return expected
        } catch (e: Exception) {
            // Never leave a partial/temp file behind for the next launch.
            tmp.delete()
            throw e
        }
    }

    /** True when [file]'s SHA-256 equals [expectedSha256] (hex, case-insensitive). */
    fun verifyCopiedFile(file: File, expectedSha256: String): Boolean {
        if (!file.isFile) return false
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                .equals(expectedSha256, ignoreCase = true)
        }.getOrDefault(false)
    }
}