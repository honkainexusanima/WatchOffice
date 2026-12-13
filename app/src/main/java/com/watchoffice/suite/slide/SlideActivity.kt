package com.watchoffice.suite.slide

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.watchoffice.suite.R
import com.watchoffice.suite.store.Store
import org.json.JSONArray
import org.json.JSONObject

/**
 * 演示（PPT）编辑：多幻灯片管理，标题 / 正文录入，新增 / 复制 / 删除 / 前后排序，翻页浏览，本地保存打开。
 */
class SlideActivity : Activity() {

    private data class Slide(var title: String, var body: String)

    private lateinit var editTitle: EditText
    private lateinit var editBody: EditText
    private lateinit var counter: TextView

    private val deck = mutableListOf<Slide>()
    private var current = 0
    private var fileName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_slide)

        editTitle = findViewById(R.id.editTitle)
        editBody = findViewById(R.id.editBody)
        counter = findViewById(R.id.txtCounter)

        deck.add(Slide("", ""))

        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnSave).setOnClickListener { save() }
        findViewById<Button>(R.id.btnOpen).setOnClickListener { open() }
        findViewById<Button>(R.id.btnPrev).setOnClickListener { prev() }
        findViewById<Button>(R.id.btnNext).setOnClickListener { next() }
        findViewById<Button>(R.id.btnAdd).setOnClickListener { add() }
        findViewById<Button>(R.id.btnCopy).setOnClickListener { copy() }
        findViewById<Button>(R.id.btnDel).setOnClickListener { delete() }
        findViewById<Button>(R.id.btnUp).setOnClickListener { move(-1) }
        findViewById<Button>(R.id.btnDown).setOnClickListener { move(1) }

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (deck.isEmpty()) return
                deck[current].title = editTitle.text.toString()
                deck[current].body = editBody.text.toString()
            }
        }
        editTitle.addTextChangedListener(watcher)
        editBody.addTextChangedListener(watcher)

        render()
    }

    private fun render() {
        if (deck.isEmpty()) return
        val slide = deck[current]
        editTitle.setText(slide.title)
        editBody.setText(slide.body)
        counter.text = "${current + 1}/${deck.size}"
    }

    private fun prev() {
        if (current > 0) { current--; render() }
    }

    private fun next() {
        if (current < deck.size - 1) { current++; render() }
    }

    private fun add() {
        deck.add(Slide("", ""))
        current = deck.size - 1
        render()
    }

    private fun copy() {
        val src = deck[current]
        deck.add(current + 1, Slide(src.title, src.body))
        current++
        render()
    }

    private fun delete() {
        if (deck.size <= 1) {
            Toast.makeText(this, R.string.slide_del_last, Toast.LENGTH_SHORT).show()
            return
        }
        deck.removeAt(current)
        current = current.coerceAtMost(deck.size - 1)
        render()
    }

    private fun move(dir: Int) {
        val target = current + dir
        if (target < 0 || target >= deck.size) return
        val tmp = deck[current]
        deck[current] = deck[target]
        deck[target] = tmp
        current = target
        render()
    }

    private fun save() {
        val existing = fileName
        if (existing != null) {
            writeDeck(existing)
            return
        }
        val input = EditText(this).apply {
            hint = getString(R.string.file_name_hint)
            setText("未命名演示")
            setTextColor(resources.getColor(R.color.text_light))
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.save)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = input.text.toString().ifEmpty { "未命名演示" }
                writeDeck(name)
                fileName = name
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun writeDeck(name: String) {
        val arr = JSONArray()
        deck.forEach {
            arr.put(JSONObject().apply {
                put("title", it.title)
                put("body", it.body)
            })
        }
        val json = JSONObject().put("slides", arr)
        Store.saveJson(this, "slide", name, json)
        Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
    }

    private fun open() {
        val files = Store.list(this, "slide")
        if (files.isEmpty()) {
            Toast.makeText(this, R.string.no_file, Toast.LENGTH_SHORT).show()
            return
        }
        val names = files.map { it.nameWithoutExtension }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.open)
            .setItems(names) { _, which ->
                val file = files[which]
                val json = Store.loadJson(this, "slide", file.name) ?: return@setItems
                fileName = file.nameWithoutExtension
                deck.clear()
                val arr = json.optJSONArray("slides") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    deck.add(Slide(o.optString("title", ""), o.optString("body", "")))
                }
                if (deck.isEmpty()) deck.add(Slide("", ""))
                current = 0
                render()
            }
            .show()
    }
}
