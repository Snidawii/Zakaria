package com.abood.zakariya

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class DhikrAdapter(
    private val onTap: (Dhikr) -> Unit,
    private val onLong: (Dhikr) -> Unit
) : RecyclerView.Adapter<DhikrAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val text: TextView = v.findViewById(R.id.d_text)
        val meta: TextView = v.findViewById(R.id.d_meta)
        val extra: TextView = v.findViewById(R.id.d_extra)
    }

    private var data: List<Dhikr> = emptyList()

    fun submit(list: List<Dhikr>) {
        data = list
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = data.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_dhikr, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val d = data[position]
        holder.text.text = d.text
        val base = if (d.source.isNotEmpty()) d.category + " · " + d.source else d.category
        holder.meta.text = if (d.custom) base + " · اضغط مطولًا للحذف" else base
        val ex = d.extra()
        holder.extra.text = ex
        holder.extra.visibility = if (ex.isEmpty()) View.GONE else View.VISIBLE
        holder.itemView.setOnClickListener { onTap(d) }
        holder.itemView.setOnLongClickListener {
            onLong(d)
            true
        }
    }
}

class LibraryActivity : AppCompatActivity() {

    private lateinit var adapter: DhikrAdapter
    private lateinit var countText: TextView
    private var items: List<Dhikr> = emptyList()
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        setContentView(R.layout.activity_library)

        countText = findViewById(R.id.lib_count)
        findViewById<View>(R.id.back).setOnClickListener { finish() }

        adapter = DhikrAdapter(
            { d ->
                Store.setShown(d.text)
                Toast.makeText(this, "ظهر الذكر في الشاشة الرئيسية", Toast.LENGTH_SHORT).show()
                finish()
            },
            { d -> confirmDelete(d) }
        )
        val list = findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        findViewById<EditText>(R.id.search).doAfterTextChanged {
            query = it?.toString() ?: ""
            applyFilter()
        }
        reload()
    }

    private fun reload() {
        items = Library.all()
        applyFilter()
    }

    private fun applyFilter() {
        val q = normalizeArabic(query)
        val out = if (q.isEmpty()) {
            items
        } else {
            items.filter {
                normalizeArabic(it.text).contains(q) || normalizeArabic(it.category).contains(q) ||
                    normalizeArabic(it.fadl).contains(q)
            }
        }
        adapter.submit(out)
        countText.text = arabicNum(out.size) + " ذكر"
    }

    private fun confirmDelete(d: Dhikr) {
        if (!d.custom) {
            Toast.makeText(this, "الأذكار الأساسية لا تُحذف", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("حذف الذكر؟")
            .setMessage(d.text)
            .setPositiveButton("حذف") { _, _ ->
                Store.removeCustom(d.text)
                reload()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }
}
