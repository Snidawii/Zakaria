package com.abood.zakariya

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** يحمّل ملف تلاوة الآية مرة واحدة ويحفظه مؤقتاً، ويحذف الأقدم عند تجاوز الحد. */
object AudioCache {

    private const val LIMIT = 200L * 1024 * 1024
    private const val TARGET = 150L * 1024 * 1024

    private fun dir(ctx: Context): File {
        val d = File(ctx.cacheDir, "audio")
        d.mkdirs()
        return d
    }

    /** يُستدعى من خيط خلفي فقط. يرجع null عند الفشل. */
    fun get(ctx: Context, r: Recitation.Reciter, surah: Int, ayah: Int): File? {
        val name = String.format(java.util.Locale.US, "%03d%03d", surah, ayah)
        val folder = File(dir(ctx), r.id)
        folder.mkdirs()
        val f = File(folder, "$name.mp3")
        if (f.exists() && f.length() > 2000) {
            f.setLastModified(System.currentTimeMillis())
            return f
        }
        val tmp = File(folder, "$name.tmp")
        try {
            val url = URL("https://everyayah.com/data/" + r.id + "/" + name + ".mp3")
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("User-Agent", "Zakariya-Android")
            if (c.responseCode != 200) {
                c.disconnect()
                return null
            }
            c.inputStream.use { input ->
                FileOutputStream(tmp).use { out -> input.copyTo(out) }
            }
            c.disconnect()
            if (tmp.length() > 2000 && tmp.renameTo(f)) {
                trim(ctx)
                return f
            }
        } catch (e: Exception) {
            // نرجع null
        } finally {
            if (tmp.exists()) tmp.delete()
        }
        return null
    }

    fun size(ctx: Context): Long =
        dir(ctx).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun clear(ctx: Context) {
        dir(ctx).deleteRecursively()
    }

    private fun trim(ctx: Context) {
        val files = dir(ctx).walkTopDown().filter { it.isFile && it.name.endsWith(".mp3") }.toList()
        var total = files.sumOf { it.length() }
        if (total <= LIMIT) return
        for (f in files.sortedBy { it.lastModified() }) {
            if (total <= TARGET) break
            total -= f.length()
            f.delete()
        }
    }
}
