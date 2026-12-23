package de.woller.weihnachtsanruf

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Fügt einzelne WAV-Dateien der Sprachausgabe mit Pausen zu einer durchgehenden Datei zusammen. */
object Wav {
    private class Pcm(val rate: Int, val channels: Int, val data: ByteArray)

    private fun read(f: File): Pcm {
        val b = f.readBytes()
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var rate = 0
        var ch = 0
        while (pos + 8 <= b.size) {
            val id = String(b, pos, 4, Charsets.US_ASCII)
            val size = bb.getInt(pos + 4)
            val start = pos + 8
            if (id == "fmt ") {
                require(bb.getShort(start).toInt() == 1 && bb.getShort(start + 14).toInt() == 16) { "kein PCM16" }
                ch = bb.getShort(start + 2).toInt()
                rate = bb.getInt(start + 4)
            } else if (id == "data") {
                require(rate > 0) { "fmt fehlt" }
                // Manche Engines schreiben eine falsche Laenge, dann bis Dateiende lesen.
                val end = if (size <= 0 || size > b.size - start) b.size else start + size
                return Pcm(rate, ch, b.copyOfRange(start, end - (end - start) % (2 * ch)))
            }
            pos = start + size + (size and 1)
            require(size >= 0) { "defekte Datei" }
        }
        error("data fehlt")
    }

    /** [items]: File = Sprache, Long = Pause in Millisekunden. Liefert die Gesamtlänge in ms. */
    fun join(items: List<Any>, out: File): Long {
        val parts = items.map { if (it is File) read(it) else it }
        val first = parts.filterIsInstance<Pcm>().first()
        val frame = 2 * first.channels
        fun silence(ms: Long) = ByteArray((first.rate * ms / 1000).toInt() * frame)
        val chunks = parts.map {
            if (it is Pcm) {
                require(it.rate == first.rate && it.channels == first.channels) { "Formate verschieden" }
                it.data
            } else silence(it as Long)
        }
        val total = chunks.sumOf { it.size }
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + total).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(first.channels.toShort()).putInt(first.rate).putInt(first.rate * frame)
            .putShort(frame.toShort()).putShort(16).put("data".toByteArray()).putInt(total)
        out.outputStream().buffered().use { o -> o.write(h.array()); chunks.forEach { o.write(it) } }
        return total * 1000L / (first.rate * frame)
    }
}
