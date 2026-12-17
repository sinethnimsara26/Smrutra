package com.smrutra.app

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.SystemClock
import android.util.AtomicFile
import java.io.File
import java.security.MessageDigest

private const val HEADER = "SMA1\ten-US-AvaNeural\t+0%\t+0Hz\tmp3\tgain1"
private const val MULTI = "SMA2\troles\t+0%\t+0Hz\tmp3\tgain1"
private const val AVA = "en-US-AvaNeural"
private const val SWARA = "hi-IN-SwaraNeural"
internal val Item.hasDemoVoice get() = language == "en" || language == "hi"
internal data class VoiceClip(val file: File, val id: String, val revision: Long, val role: String,
    val text: String, val hash: String, val size: Int, val ms: Int, val course: String = "en", val voice: String = AVA) {
    fun fits(item: Item) = item.language == course && item.hasDemoVoice && item.senseId == id && revision == item.revision &&
        when (role) {
            "target" -> text == item.form
            "meaning" -> text == item.meaning
            "example" -> revision == 1L && demoExamples[id] == text && text.contains(item.form)
            else -> false
        }
}

private fun ByteArray.digest() = MessageDigest.getInstance("SHA-256").digest(this)
private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

// A single atomic index is the commit point. Media never enters Room or a backup.
internal class VoicePack(private val root: File) {
    private val index = AtomicFile(File(root, "active"))
    private val validHash = Regex("[0-9a-f]{64}")

    private fun parse(header: String): List<VoiceClip> {
        val rows = header.split('\n')
        val multi = rows.first() == MULTI
        require((multi || rows.first() == HEADER) && rows.size in 2..257)
        val keys = mutableSetOf<Pair<String,String>>()
        return rows.drop(1).map { line ->
            val f = line.split('\t')
            require(f.size == (if (multi) 10 else 7) && validHash.matches(f[4]) && keys.add(f[0] to f[2]))
            require(f[3].length in 1..1024 && f[3].none(Char::isISOControl))
            val course = if (multi) f[7] else "en"
            require(course in setOf("en", "hi"))
            val expected = if (course == "hi" && f[2] != "meaning") SWARA else AVA
            if (multi) require(f[8] == expected.take(5) && f[9] == expected)
            VoiceClip(File(root, f[4]+".mp3"), f[0], f[1].toLong(), f[2], f[3], f[4], f[5].toInt(), f[6].toInt(), course, expected).also {
                require(it.size in 1872..72000 && it.size % 144 == 0 && it.ms == it.size / 6)
            }
        }
    }

    // Only call on Dispatchers.IO. Verify persisted files, including same-size corruption.
    fun load(): List<VoiceClip> = runCatching {
        val checked = mutableMapOf<String, Boolean>()
        parse(index.readFully().decodeToString()).filter { clip ->
            checked.getOrPut(clip.hash) {
                runCatching {
                    clip.file.length() == clip.size.toLong() && clip.file.readBytes().digest().hex() == clip.hash
                }.getOrDefault(false)
            }
        }
    }.getOrDefault(emptyList())

    @Synchronized fun install(bytes: ByteArray, items: List<Item>): List<VoiceClip> {
        require(bytes.size in 64..4194304)
        val end = bytes.size - 32
        val checksum = MessageDigest.getInstance("SHA-256").apply { update(bytes, 0, end) }.digest()
        require(checksum.contentEquals(bytes.copyOfRange(end, bytes.size))) { "Audio checksum mismatch" }
        val split = (0 until minOf(65600, end - 1)).first { bytes[it] == 10.toByte() && bytes[it+1] == 10.toByte() }
        val header = bytes.copyOf(split)
        val clips = parse(header.decodeToString(throwOnInvalidSequence = true))
        val senses = items.associateBy { it.senseId }
        require(clips.all { it.fits(requireNotNull(senses[it.id])) }) { "Audio does not match these senses" }
        // Replace only the incoming language scopes. Validate the complete new index
        // before touching storage, leaving the other course and its bytes intact.
        val scopes = clips.map { it.course }.toSet()
        val retained = load().filter { it.course !in scopes }
        val merged = retained + clips
        val next = if (retained.isEmpty()) header else buildString {
            append(MULTI)
            for (c in merged) {
                append('\n')
                append(listOf(c.id,c.revision,c.role,c.text,c.hash,c.size,c.ms,c.course,c.voice.take(5),c.voice).joinToString("\t"))
            }
        }.encodeToByteArray()
        require(next.size <= 65536 && parse(next.decodeToString()) == merged)
        require(merged.distinctBy { it.hash }.sumOf { it.size } + next.size + 34 <= 4194304)
        val assets = clips.distinctBy { it.hash }
        var offset = split + 2
        for (clip in assets) {
            require(offset + clip.size <= end && clips.none { it.hash == clip.hash && it.size != clip.size })
            val data = bytes.copyOfRange(offset, offset + clip.size)
            require(data.digest().hex() == clip.hash)
            offset += clip.size
        }
        require(offset == end)
        root.mkdirs()
        offset = split + 2
        try {
            for (clip in assets) {
                val data = bytes.copyOfRange(offset, offset+clip.size)
                offset += clip.size
                if (clip.file.length() == data.size.toLong() && clip.file.readBytes().contentEquals(data)) continue
                decode(data)
                AtomicFile(clip.file).commit(data)
            }
            index.commit(next)
            return merged
        } finally {
            val keep = load().mapTo(mutableSetOf()) { it.file.name }
            root.listFiles()?.filter { it.extension == "mp3" && it.name !in keep }?.forEach { it.delete() }
        }
    }

    private fun AtomicFile.commit(data: ByteArray) {
        val stream = startWrite()
        try {
            stream.write(data)
            finishWrite(stream)
        } catch (e: Exception) {
            failWrite(stream)
            throw e
        }
    }

    // Decode each fixed-size Edge frame once during import. Never hold decoded lessons.
    private fun decode(data: ByteArray) {
        val codec = MediaCodec.createDecoderByType("audio/mpeg")
        try {
            codec.configure(MediaFormat.createAudioFormat("audio/mpeg", 24000, 1), null, null, 0)
            codec.start()
            val until = SystemClock.elapsedRealtime() + 5000
            var pos = 0
            var pcm = 0
            var audible = false
            val info = MediaCodec.BufferInfo()
            while (true) {
                require(SystemClock.elapsedRealtime() < until) { "Audio decoder timeout" }
                val i = if (pos <= data.size) codec.dequeueInputBuffer(1000) else -1
                if (i >= 0) {
                    val eos = pos == data.size
                    if (!eos) {
                        require(data[pos].toInt() == -1 && data[pos+1].toInt() == -13 &&
                            data[pos+2].toInt() == 100 && data[pos+3].toInt() in -64..-1)
                        codec.getInputBuffer(i)!!.put(data, pos, 144)
                    }
                    codec.queueInputBuffer(i, 0, if (eos) 0 else 144, pos / 144 * 24000L,
                        if (eos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    pos += 144
                }
                val o = codec.dequeueOutputBuffer(info, if (i < 0) 1000 else 0)
                if (o >= 0) {
                    pcm += info.size
                    if (!audible && info.size > 0) {
                        val buf = codec.getOutputBuffer(o)!!
                        while (buf.hasRemaining() && !audible) audible = buf.get().toInt() != 0
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            require(audible && pcm >= (data.size/144-2)*1152)
        } finally {
            codec.release()
        }
    }
}
