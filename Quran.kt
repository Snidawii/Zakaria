package com.abood.zakariya

import android.content.Context
import android.graphics.Typeface

/** نص المصحف. يُقرأ من assets/quran.txt (سطر لكل آية: سورة|آية|النص) ويُنزَّل وقت البناء. */
object Quran {

    val NAMES = arrayOf(
        "الفاتحة",
        "البقرة",
        "آل عمران",
        "النساء",
        "المائدة",
        "الأنعام",
        "الأعراف",
        "الأنفال",
        "التوبة",
        "يونس",
        "هود",
        "يوسف",
        "الرعد",
        "إبراهيم",
        "الحجر",
        "النحل",
        "الإسراء",
        "الكهف",
        "مريم",
        "طه",
        "الأنبياء",
        "الحج",
        "المؤمنون",
        "النور",
        "الفرقان",
        "الشعراء",
        "النمل",
        "القصص",
        "العنكبوت",
        "الروم",
        "لقمان",
        "السجدة",
        "الأحزاب",
        "سبأ",
        "فاطر",
        "يس",
        "الصافات",
        "ص",
        "الزمر",
        "غافر",
        "فصلت",
        "الشورى",
        "الزخرف",
        "الدخان",
        "الجاثية",
        "الأحقاف",
        "محمد",
        "الفتح",
        "الحجرات",
        "ق",
        "الذاريات",
        "الطور",
        "النجم",
        "القمر",
        "الرحمن",
        "الواقعة",
        "الحديد",
        "المجادلة",
        "الحشر",
        "الممتحنة",
        "الصف",
        "الجمعة",
        "المنافقون",
        "التغابن",
        "الطلاق",
        "التحريم",
        "الملك",
        "القلم",
        "الحاقة",
        "المعارج",
        "نوح",
        "الجن",
        "المزمل",
        "المدثر",
        "القيامة",
        "الإنسان",
        "المرسلات",
        "النبأ",
        "النازعات",
        "عبس",
        "التكوير",
        "الانفطار",
        "المطففين",
        "الانشقاق",
        "البروج",
        "الطارق",
        "الأعلى",
        "الغاشية",
        "الفجر",
        "البلد",
        "الشمس",
        "الليل",
        "الضحى",
        "الشرح",
        "التين",
        "العلق",
        "القدر",
        "البينة",
        "الزلزلة",
        "العاديات",
        "القارعة",
        "التكاثر",
        "العصر",
        "الهمزة",
        "الفيل",
        "قريش",
        "الماعون",
        "الكوثر",
        "الكافرون",
        "النصر",
        "المسد",
        "الإخلاص",
        "الفلق",
        "الناس"
    )

    /** عدد آيات كل سورة (للتحقق فقط). */
    private val COUNTS = intArrayOf(7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135, 112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85, 54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13, 14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42, 29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11, 11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6)

    private val BISM_NORM = "بسم الله الرحمن الرحيم"

    const val BISM = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

    private val verses = Array(114) { ArrayList<String>() }
    private var norm: Array<Array<String>>? = null

    @Volatile
    var loaded = false
        private set

    @Volatile
    var searchReady = false
        private set

    var credit = ""
        private set

    private var tf: Typeface? = null
    private var tfTried = false

    class Hit(val s: Int, val a: Int, val text: String)

    fun surahName(s: Int): String = NAMES[s - 1]
    fun count(s: Int): Int = verses[s - 1].size
    fun text(s: Int, a: Int): String = verses[s - 1][a - 1]

    @Synchronized
    fun load(ctx: Context): Boolean {
        if (loaded) return true
        for (l in verses) l.clear()
        try {
            ctx.assets.open("quran.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (raw in lines) {
                    val line = raw.trimStart('\uFEFF').trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    val p = line.split('|', limit = 3)
                    if (p.size < 3) continue
                    val s = p[0].trim().toIntOrNull() ?: continue
                    val a = p[1].trim().toIntOrNull() ?: continue
                    if (s !in 1..114) continue
                    val list = verses[s - 1]
                    if (a != list.size + 1) continue
                    list.add(p[2].trim())
                }
            }
        } catch (e: Exception) {
            return false
        }
        // لا نقبل ملفاً ناقصاً
        for (i in 0 until 114) {
            if (verses[i].size != COUNTS[i]) {
                for (l in verses) l.clear()
                return false
            }
        }
        // بعض المصادر تضع البسملة في أول آية من كل سورة: نحذفها لأننا نعرضها بالعنوان
        for (i in 1 until 114) {
            val s = i + 1
            if (s == 9) continue
            val first = verses[i][0]
            val tokens = first.split(' ')
            if (tokens.size > 4 &&
                normalizeArabic(tokens.take(4).joinToString(" ")) == BISM_NORM
            ) {
                verses[i][0] = tokens.drop(4).joinToString(" ").trim()
            }
        }
        try {
            credit = ctx.assets.open("quran_source.txt").bufferedReader(Charsets.UTF_8).readText().trim()
        } catch (e: Exception) {
            credit = ""
        }
        loaded = true
        return true
    }

    @Synchronized
    fun prepareSearch() {
        if (searchReady || !loaded) return
        norm = Array(114) { i -> Array(verses[i].size) { j -> normalizeArabic(verses[i][j]) } }
        searchReady = true
    }

    fun search(query: String, limit: Int = 60): List<Hit> {
        val q = normalizeArabic(query.trim())
        val out = ArrayList<Hit>()
        val n = norm
        if (q.length < 2 || n == null) return out
        for (i in 0 until 114) {
            val arr = n[i]
            for (j in arr.indices) {
                if (arr[j].contains(q)) {
                    out.add(Hit(i + 1, j + 1, verses[i][j]))
                    if (out.size >= limit) return out
                }
            }
        }
        return out
    }

    /** خط المصحف من assets/fonts إن وُجد، وإلا الخط الافتراضي. */
    fun typeface(ctx: Context): Typeface {
        if (!tfTried) {
            tfTried = true
            tf = try {
                Typeface.createFromAsset(ctx.assets, "fonts/AmiriQuran-Regular.ttf")
            } catch (e: Exception) {
                null
            }
        }
        return tf ?: Typeface.SERIF
    }
}
