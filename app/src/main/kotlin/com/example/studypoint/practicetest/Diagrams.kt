package com.example.studypoint.practicetest

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject

/**
 * Question diagrams (Mathematics figure questions, 24 Dec 2026).
 *
 * Bundled PNG assets + manifest, keyed by "tab:id" because sheet ids are
 * unique only within a tab (id 5571 exists in Class_9th, Shorts and Longs):
 *
 *   assets/diagrams.json          {"Shorts:5573": {"file": "s5573.png", "place": "stem"}}
 *   assets/diagrams/s5573.png
 *
 * place "stem"   -> figure belongs WITH the question (unsolved paper,
 *                   picker thumbnail, Word stem).
 * place "answer" -> figure IS (part of) the answer: it renders ONLY in
 *                   Solved answer-key / solution sections, never in an
 *                   unsolved paper or the picker.
 *
 * Every lookup is a graceful no-op when the manifest or the PNG is
 * missing, so papers generated before the final diagram set lands (or
 * with a partial set) simply print without figures, exactly as before.
 * The same manifest content ships on the website as diagrams.js.
 */
object Diagrams {

    data class Entry(val file: String, val place: String)

    const val PLACE_STEM = "stem"
    const val PLACE_ANSWER = "answer"

    private val lock = Any()
    @Volatile private var manifest: Map<String, Entry>? = null
    private val bitmapCache = HashMap<String, Bitmap?>()
    private val bytesCache = HashMap<String, ByteArray?>()

    /** Manifest key for an MCQ: its class tab + id, e.g. "Class_10th:5119". */
    fun keyForMcq(q: Question): String? {
        val digits = q.class_num.filter { it.isDigit() }
        if (digits.isEmpty() || q.id <= 0) return null
        return "Class_${digits}th:${q.id}"
    }

    /** Manifest key for a written question; [tab] is "Shorts" or "Longs"
     *  (the caller knows which list the question came from — WrittenQuestion
     *  itself does not record it). */
    fun keyForWritten(tab: String, q: WrittenQuestion): String? =
        if (q.id <= 0) null else "$tab:${q.id}"

    private fun loadManifest(context: Context): Map<String, Entry> {
        manifest?.let { return it }
        synchronized(lock) {
            manifest?.let { return it }
            val out = HashMap<String, Entry>()
            try {
                val text = context.assets.open("diagrams.json")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = JSONObject(text)
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = root.optJSONObject(key) ?: continue
                    val file = obj.optString("file").substringAfterLast('/')
                    val place = obj.optString("place")
                    if (file.isNotBlank() && (place == PLACE_STEM || place == PLACE_ANSWER)) {
                        out[key] = Entry(file, place)
                    }
                }
            } catch (e: Exception) {
                // No manifest bundled yet: diagrams are simply off.
            }
            manifest = out
            return out
        }
    }

    /** Manifest entry for [key] when it exists AND its place matches. */
    fun entry(context: Context?, key: String?, place: String): Entry? {
        if (context == null || key.isNullOrBlank()) return null
        val e = loadManifest(context)[key] ?: return null
        return if (e.place == place) e else null
    }

    /** Decoded (cached) bitmap for [key] at [place], or null. */
    fun bitmap(context: Context?, key: String?, place: String): Bitmap? {
        val e = entry(context, key, place) ?: return null
        synchronized(lock) {
            if (bitmapCache.containsKey(e.file)) return bitmapCache[e.file]
            val bmp = try {
                pngBytes(context!!, e.file)?.let {
                    BitmapFactory.decodeByteArray(it, 0, it.size)
                }
            } catch (ex: Exception) {
                null
            }
            bitmapCache[e.file] = bmp
            return bmp
        }
    }

    /** PNG bytes from assets/diagrams/<file>, or its base64 twin
     *  <file>.b64 (the bundle ships base64 text assets because the
     *  push channel is UTF-8 only; decoded here at runtime). */
    private fun pngBytes(context: Context, file: String): ByteArray? {
        try {
            return context.assets.open("diagrams/$file").use { it.readBytes() }
        } catch (ex: Exception) { /* fall through to base64 twin */ }
        return try {
            val b64 = context.assets.open("diagrams/$file.b64")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        } catch (ex: Exception) {
            null
        }
    }

    /** Raw PNG bytes + pixel size for [key] at [place] (Word embedding),
     *  or null. Returns Triple(bytes, widthPx, heightPx). */
    fun png(context: Context?, key: String?, place: String): Triple<ByteArray, Int, Int>? {
        val e = entry(context, key, place) ?: return null
        val bytes: ByteArray?
        synchronized(lock) {
            if (bytesCache.containsKey(e.file)) {
                bytes = bytesCache[e.file]
            } else {
                bytes = try {
                    pngBytes(context!!, e.file)
                } catch (ex: Exception) {
                    null
                }
                bytesCache[e.file] = bytes
            }
        }
        if (bytes == null || bytes.isEmpty()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        return Triple(bytes, opts.outWidth, opts.outHeight)
    }
}
