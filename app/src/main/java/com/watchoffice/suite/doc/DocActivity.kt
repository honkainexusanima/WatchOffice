package com.watchoffice.suite.doc

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.watchoffice.suite.R
import com.watchoffice.suite.store.Store
import org.json.JSONObject
import android.graphics.Typeface

/**
 * 文字（Word）编辑：正文录入、加粗 / 斜体 / 下划线、字号、对齐、撤销重做、查找、字数统计、本地保存打开。
 */
class DocActivity : Activity() {

    private lateinit var body: EditText
    private lateinit var count: TextView

    private var bold = false
    private var italic = false
    private var underline = false
    private var align = 0 // 0 左 1 中 2 右
    private var fontSize = 14
    private var fileName: String? = null

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var previousBody = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_doc)

        body = findViewById(R.id.editBody)
        count = findViewById(R.id.txtCount)

        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnSave).setOnClickListener { save() }
        findViewById<Button>(R.id.btnOpen).setOnClickListener { open() }
        findViewById<Button>(R.id.btnBold).setOnClickListener { bold = !bold; applyStyle() }
        findViewById<Button>(R.id.btnItalic).setOnClickListener { italic = !italic; applyStyle() }
        findViewById<Button>(R.id.btnUnderline).setOnClickListener { underline = !underline; applyStyle() }
        findViewById<Button>(R.id.btnSizeDec).setOnClickListener { fontSize = (fontSize - 1).coerceIn(10, 22); applyStyle() }
        findViewById<Button>(R.id.btnSizeInc).setOnClickListener { fontSize = (fontSize + 1).coerceIn(10, 22); applyStyle() }
        findViewById<Button>(R.id.btnAlign).setOnClickListener { align = (align + 1) % 3; applyStyle() }
        findViewById<Button>(R.id.btnUndo).setOnClickListener { undo() }
        findViewById<Button>(R.id.btnRedo).setOnClickListener { redo() }
        findViewById<Button>(R.id.btnFind).setOnClickListener { find() }

        body.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                previousBody = s?.toString() ?: ""
            }
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val current = s?.toString() ?: ""
                if (current != previousBody) {
                    undoStack.addFirst(previousBody)
                    redoStack.clear()
                }
                updateCount()
            }
        })

        applyStyle()
        updateCount()
    }

    private fun applyStyle() {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        body.typeface = Typeface.create("sans-serif", style)
        body.paint.isUnderlineText = underline
        body.setTextSize(fontSize.toFloat())
        body.gravity = when (align) {
            1 -> Gravity.CENTER_HORIZONTAL or Gravity.TOP
            2 -> Gravity.END or Gravity.TOP
            else -> Gravity.START or Gravity.TOP
        }
    }

    private fun updateCount() {
        val n = body.text.toString().replace(" ", "").length
        count.text = getString(R.string.word_count, n)
    }

    private fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addFirst(body.text.toString())
        body.setText(undoStack.removeFirst())
    }

    private fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addFirst(body.text.toString())
        body.setText(redoStack.removeFirst())
    }

    private fun find() {
        val input = EditText(this).apply {
            hint = getString(R.string.find_hint)
            setTextColor(resources.getColor(R.color.text_light))
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.find)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val q = input.text.toString()
                val text = body.text.toString()
                if (q.isEmpty()) return@setPositiveButton
                val idx = text.indexOf(q)
                if (idx >= 0) {
                    body.setSelection(idx, idx + q.length)
                    val total = text.split(q).size - 1
                    Toast.makeText(this, getString(R.string.find_hit, total), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, R.string.find_miss, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun save() {
        val existing = fileName
        if (existing != null) {
            writeDoc(existing)
            return
        }
        val input = EditText(this).apply {
            hint = getString(R.string.file_name_hint)
            setText("未命名")
            setTextColor(resources.getColor(R.color.text_light))
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.save)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = input.text.toString().ifEmpty { "未命名" }
                writeDoc(name)
                fileName = name
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun writeDoc(name: String) {
        val json = JSONObject().apply {
            put("body", body.text.toString())
            put("bold", bold)
            put("italic", italic)
            put("underline", underline)
            put("align", align)
            put("fontSize", fontSize)
        }
        Store.saveJson(this, "doc", name, json)
        Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
    }

    private fun open() {
        val files = Store.list(this, "doc")
        if (files.isEmpty()) {
            Toast.makeText(this, R.string.no_file, Toast.LENGTH_SHORT).show()
            return
        }
        val names = files.map { it.nameWithoutExtension }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.open)
            .setItems(names) { _, which ->
                val name = files[which].name
                val json = Store.loadJson(this, "doc", name) ?: return@setItems
                fileName = files[which].nameWithoutExtension
                body.setText(json.optString("body", ""))
                bold = json.optBoolean("bold", false)
                italic = json.optBoolean("italic", false)
                underline = json.optBoolean("underline", false)
                align = json.optInt("align", 0)
                fontSize = json.optInt("fontSize", 14)
                undoStack.clear()
                redoStack.clear()
                applyStyle()
            }
            .show()
    }
}
