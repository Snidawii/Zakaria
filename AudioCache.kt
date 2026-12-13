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
    fun get(ctx: Context, r: Recitation.Reciter, number: Int): File? {
        val folder = File(dir(ctx), r.id)
        folder.mkdirs()
        val f = File(folder, "$number.mp3")
        if (f.exists() && f.length() > 2000) {
            f.setLastModified(System.currentTimeMillis())
            return f
        }
        val rates = listOf(r.kbps, 128, 64).distinct()
        for (kbps in rates) {
            val tmp = File(folder, "$number.tmp")
            try {
                val url = URL("https://cdn.islamic.network/quran/audio/$kbps/${r.id}/$number.mp3")
                val c = url.openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 20000
                c.setRequestProperty("User-Agent", "Zakariya-Android")
                if (c.responseCode != 200) {
                    c.disconnect()
                    continue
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
                // نجرّب الجودة التالية
            } finally {
                if (tmp.exists()) tmp.delete()
            }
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
