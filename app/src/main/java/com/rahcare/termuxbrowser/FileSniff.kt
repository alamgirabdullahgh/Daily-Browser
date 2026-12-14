package com.rahcare.termuxbrowser

import android.webkit.MimeTypeMap

/**
 * ফাইলের শুরুর বাইট দেখে ধরন ঠিক করা: সার্ভার MIME না দিলে বা application/octet-stream দিলে
 * Android নিজে .bin বসায় (mp4 ভিডিওও .bin হয়ে যেত)। তাই ভেতরের সংকেত (magic bytes) দেখে আসল এক্সটেনশন বের করা হয়।
 */
object FileSniff {

    fun ext(buf: ByteArray, n: Int): String? {
        if (n < 4) return null
        fun at(i: Int, s: String): Boolean {
            if (n < i + s.length) return false
            for (k in s.indices) if ((buf[i + k].toInt() and 0xFF) != (s[k].code and 0xFF)) return false
            return true
        }
        val b0 = buf[0].toInt() and 0xFF
        val b1 = buf[1].toInt() and 0xFF
        val b2 = buf[2].toInt() and 0xFF
        val b3 = buf[3].toInt() and 0xFF
        return when {
            // MP4 / MOV / M4A / 3GP পরিবার: ৪ বাইট মাপের পর "ftyp"
            at(4, "ftyp") -> {
                val brand = if (n >= 12) String(buf, 8, 4, Charsets.ISO_8859_1) else ""
                when {
                    brand.startsWith("M4A") || brand.startsWith("M4B") -> "m4a"
                    brand.startsWith("qt") -> "mov"
                    brand.startsWith("3g") -> "3gp"
                    brand.startsWith("heic") || brand.startsWith("heix") || brand.startsWith("mif1") -> "heic"
                    brand.startsWith("avif") -> "avif"
                    else -> "mp4"
                }
            }
            b0 == 0x1A && b1 == 0x45 && b2 == 0xDF && b3 == 0xA3 -> "webm" // EBML (webm/mkv)
            at(0, "ID3") -> "mp3"
            b0 == 0xFF && (b1 and 0xE0) == 0xE0 -> "mp3"
            at(0, "OggS") -> "ogg"
            at(0, "fLaC") -> "flac"
            at(0, "RIFF") && at(8, "WAVE") -> "wav"
            at(0, "RIFF") && at(8, "WEBP") -> "webp"
            at(0, "RIFF") && at(8, "AVI ") -> "avi"
            at(0, "%PDF") -> "pdf"
            b0 == 0x89 && at(1, "PNG") -> "png"
            b0 == 0xFF && b1 == 0xD8 -> "jpg"
            at(0, "GIF8") -> "gif"
            at(0, "PK") -> "zip"
            at(0, "Rar!") -> "rar"
            else -> {
                val head = try { String(buf, 0, n, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\n', '\r', '\t') } catch (_: Exception) { "" }
                when {
                    head.startsWith("<?xml") -> "xml"
                    head.startsWith("<!DOCTYPE html", true) || head.startsWith("<html", true) -> "html"
                    head.startsWith("{") || head.startsWith("[") -> "json"
                    (0 until n).none { buf[it].toInt() == 0 } -> "txt"
                    else -> null
                }
            }
        }
    }

    /** এক্সটেনশন থেকে MIME (DownloadManager/MediaStore-কে ঠিক ধরন বলার জন্য) */
    fun mime(ext: String?): String? =
        if (ext.isNullOrBlank()) null else MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
}
