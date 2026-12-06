package eu.kanade.tachiyomi.animesource.model

import java.nio.ByteBuffer

interface MPVStreamable {
    fun read(buffer: ByteBuffer): Int
    fun seek(position: Long): Long
    fun size(): Long
    fun cancel()
    fun close()
}
