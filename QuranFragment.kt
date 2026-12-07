package com.abood.zakariya

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/** فهرس السور مع البحث ومتابعة القراءة. */
class QuranFragment : Fragment(R.layout.fragment_quran) {

    class Row(val s: Int, val a: Int, val num: String, val title: String, val sub: String)

    private lateinit var list: RecyclerView
    private lateinit var msg: TextView
    private lateinit var credit: TextView
    private lateinit var cont: TextView
    private lateinit var search: EditText
    private val adapter = RowAdapter { row -> openReader(row.s, if (row.a > 0) row.a else 1) }
    private val handler = Handler(Looper.getMainLooper())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        wireMenu(view)
        list = view.findViewById(R.id.qrList)
        msg = view.findViewById(R.id.qrMsg)
        credit = view.findViewById(R.id.qrCredit)
        cont = view.findViewById(R.id.qrContinue)
        search = view.findViewById(R.id.qrSearch)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                refresh()
            }
        })
        cont.setOnClickListener {
            val s = Store.sp.getInt("q_last_s", 0)
            val a = Store.sp.getInt("q_last_a", 1)
            if (s in 1..114) openReader(s, a)
        }

        val app = requireContext().applicationContext
        Thread {
            val ok = Quran.load(app)
            if (ok) Quran.prepareSearch()
            handler.post { if (isAdded && this@QuranFragment.view != null) onLoaded(ok) }
        }.start()
    }

    override fun onStart() {
        super.onStart()
        updateContinue()
    }

    override fun onDestroyView() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroyView()
    }

    private fun onLoaded(ok: Boolean) {
        if (!ok) {
            msg.text = "نص المصحف غير متوفر في هذا الإصدار من التطبيق. حدّث الـ workflow وأعد بناء التطبيق."
            adapter.submit(emptyList())
            return
        }
        credit.text = if (Quran.credit.isNotEmpty()) "نص المصحف: " + Quran.credit else ""
        refresh()
        updateContinue()
    }

    private fun updateContinue() {
        if (view == null) return
        val s = Store.sp.getInt("q_last_s", 0)
        val a = Store.sp.getInt("q_last_a", 1)
        if (Quran.loaded && s in 1..114) {
            cont.visibility = View.VISIBLE
            cont.text = "متابعة القراءة: سورة " + Quran.surahName(s) + " · الآية " + arabicNum(a)
        } else {
            cont.visibility = View.GONE
        }
    }

    private fun refresh() {
        if (!Quran.loaded) return
        val q = search.text.toString().trim()
        val rows = ArrayList<Row>()
        if (q.isEmpty()) {
            msg.text = ""
            for (s in 1..114) rows.add(surahRow(s))
        } else {
            val w = westernDigits(q)
            val ref = Regex("^(\\d{1,3})\\s*[:/ ]\\s*(\\d{1,3})$").find(w)
            if (ref != null) {
                val s = ref.groupValues[1].toInt()
                val a = ref.groupValues[2].toInt()
                if (s in 1..114 && a in 1..Quran.count(s)) rows.add(verseRow(s, a))
            }
            val nq = normalizeArabic(q)
            for (s in 1..114) {
                if (normalizeArabic(Quran.surahName(s)).contains(nq)) rows.add(surahRow(s))
            }
            if (Quran.searchReady) {
                for (h in Quran.search(q)) rows.add(verseRow(h.s, h.a))
            }
            msg.text = if (rows.isEmpty()) "لا نتائج" else "النتائج: " + arabicNum(rows.size)
        }
        adapter.submit(rows)
    }

    private fun surahRow(s: Int) = Row(
        s, 0, arabicNum(s), "سورة " + Quran.surahName(s),
        arabicNum(Quran.count(s)) + " آية"
    )

    private fun verseRow(s: Int, a: Int): Row {
        var t = Quran.text(s, a)
        if (t.length > 110) t = t.substring(0, 110) + "…"
        return Row(s, a, arabicNum(a), t, "سورة " + Quran.surahName(s) + " · الآية " + arabicNum(a))
    }

    private fun openReader(s: Int, a: Int) {
        val i = Intent(requireContext(), QuranReaderActivity::class.java)
        i.putExtra("s", s)
        i.putExtra("a", a)
        startActivity(i)
    }

    class RowAdapter(private val onClick: (Row) -> Unit) : RecyclerView.Adapter<RowAdapter.VH>() {
        private var rows: List<Row> = emptyList()

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val num: TextView = v.findViewById(R.id.s_num)
            val title: TextView = v.findViewById(R.id.s_title)
            val sub: TextView = v.findViewById(R.id.s_sub)
        }

        fun submit(r: List<Row>) {
            rows = r
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_surah, parent, false))

        override fun onBindViewHolder(h: VH, position: Int) {
            val r = rows[position]
            h.num.text = r.num
            h.title.text = r.title
            h.sub.text = r.sub
            h.itemView.setOnClickListener { onClick(r) }
        }

        override fun getItemCount(): Int = rows.size
    }
}
