package com.watchoffice.suite.doc

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.watchoffice.suite.R
import com.watchoffice.suite.store.Store
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 文字（Word）编辑：正文录入、加粗 / 斜体 / 下划线 / 删除线、上下标、字号、对齐（含两端）、
 * 行距、缩进、项目符号 / 编号、插入符号、查找替换、撤销重做、剪贴板、字体颜色 / 高亮、字数统计、本地保存打开。
 */
class DocActivity : Activity() {

    private lateinit var body: EditText
    private lateinit var count: TextView

    private var bold = false
    private var italic = false
    private var underline = false
    private var strike = false
    private var script = 0 // 0 普通 1 上标 2 下标
    private var align = 0 // 0 左 1 中 2 右
    private var fontSize = 14
    private var lineMult = 1.0f
    private var indentDp = 0
    private var bullet = false
    private var number = false
    private var textColor = "#FFFFFF"
    private var highlight = "#00000000"
    private var ulColor = "#FFFFFF"
    private var scaleIdx = 1 // 0 75% 1 100% 2 125%
    private var spacingIdx = 1 // 0 紧凑 1 标准 2 宽松
    private var shadow = false
    private var fileName: String? = null

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var previousBody = ""

    private val findMatches = ArrayList<Int>()
    private var findIdx = -1
    private var findQuery = ""

    private val textColors = listOf("#FFFFFF", "#E5534B", "#2D7DDD", "#2EAD6B", "#F2C94C", "#9AA1A9")
    private val highlightColors = listOf("#00000000", "#F2C94C", "#2EAD6B", "#2D7DDD", "#F2A21B", "#E5534B")
    private val symbols = listOf("•", "§", "¶", "©", "®", "★", "☆", "●", "○", "→", "←", "↑", "↓", "✓", "✗", "≤", "≥", "≠", "±", "×", "÷", "∞", "?", "%", "@", "#")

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
        findViewById<Button>(R.id.btnStrike).setOnClickListener { strike = !strike; applyStyle() }
        findViewById<Button>(R.id.btnScript).setOnClickListener { cycleScript() }
        findViewById<Button>(R.id.btnSizeDec).setOnClickListener { fontSize = (fontSize - 1).coerceIn(10, 22); applyStyle() }
        findViewById<Button>(R.id.btnSizeInc).setOnClickListener { fontSize = (fontSize + 1).coerceIn(10, 22); applyStyle() }
        findViewById<Button>(R.id.btnAlign).setOnClickListener { align = (align + 1) % 3; applyStyle() }
        findViewById<Button>(R.id.btnLineSpace).setOnClickListener { cycleLineSpace() }
        findViewById<Button>(R.id.btnIndentDec).setOnClickListener { indentDp = (indentDp - 2).coerceAtLeast(0); applyStyle() }
        findViewById<Button>(R.id.btnIndentInc).setOnClickListener { indentDp = (indentDp + 2).coerceAtMost(24); applyStyle() }
        findViewById<Button>(R.id.btnBullet).setOnClickListener { bullet = !bullet; number = false; applyList() }
        findViewById<Button>(R.id.btnNumber).setOnClickListener { number = !number; bullet = false; applyList() }
        findViewById<Button>(R.id.btnSymbol).setOnClickListener { pickSymbol() }
        findViewById<Button>(R.id.btnDateTime).setOnClickListener { pickDateTime() }
        findViewById<Button>(R.id.btnStats).setOnClickListener { showStats() }
        findViewById<Button>(R.id.btnUndo).setOnClickListener { undo() }
        findViewById<Button>(R.id.btnRedo).setOnClickListener { redo() }
        findViewById<Button>(R.id.btnFind).setOnClickListener { find() }
        findViewById<Button>(R.id.btnReplace).setOnClickListener { replace() }
        findViewById<Button>(R.id.btnCopy).setOnClickListener { copyAll() }
        findViewById<Button>(R.id.btnCut).setOnClickListener { cutAll() }
        findViewById<Button>(R.id.btnPaste).setOnClickListener { paste() }
        findViewById<Button>(R.id.btnColor).setOnClickListener { pickTextColor() }
        findViewById<Button>(R.id.btnHighlight).setOnClickListener { pickHighlight() }
        findViewById<Button>(R.id.btnULColor).setOnClickListener { pickUlColor() }
        findViewById<Button>(R.id.btnSelectAll).setOnClickListener { body.selectAll() }
        findViewById<Button>(R.id.btnClearFmt).setOnClickListener { clearFormat() }
        findViewById<Button>(R.id.btnScale).setOnClickListener { cycleScale() }
        findViewById<Button>(R.id.btnSpacing).setOnClickListener { cycleSpacing() }
        findViewById<Button>(R.id.btnShadow).setOnClickListener {
            shadow = !shadow
            Toast.makeText(this, if (shadow) R.string.shadow_on else R.string.shadow_off, Toast.LENGTH_SHORT).show()
            applyStyle()
        }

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

    private fun cycleScript() {
        script = (script + 1) % 3
        val label = when (script) { 1 -> R.string.script_super; 2 -> R.string.script_sub; else -> R.string.script_normal }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        applyStyle()
    }

    private fun cycleLineSpace() {
        lineMult = when (lineMult) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        val label = when (lineMult) { 1.5f -> R.string.line_one_half; 2.0f -> R.string.line_two; else -> R.string.line_one }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        applyStyle()
    }

    private fun cycleScale() {
        scaleIdx = (scaleIdx + 1) % 3
        val label = when (scaleIdx) { 0 -> R.string.scale_75; 2 -> R.string.scale_125; else -> R.string.scale_100 }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        applyStyle()
    }

    private fun cycleSpacing() {
        spacingIdx = (spacingIdx + 1) % 3
        val label = when (spacingIdx) { 0 -> R.string.spacing_tight; 2 -> R.string.spacing_loose; else -> R.string.spacing_normal }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        applyStyle()
    }

    private fun applyStyle() {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        body.typeface = Typeface.create("sans-serif", style)
        body.paint.textScaleX = when (scaleIdx) { 0 -> 0.75f; 2 -> 1.25f; else -> 1.0f }
        body.letterSpacing = when (spacingIdx) { 0 -> -0.03f; 2 -> 0.06f; else -> 0.0f }
        body.paint.isUnderlineText = underline
        body.paint.isStrikeThruText = strike
        val tp = body.paint as android.text.TextPaint
        val shift = (fontSize * resources.displayMetrics.density / 2).toInt()
        tp.baselineShift = when (script) { 1 -> -shift; 2 -> shift; else -> 0 }
        tp.underlineColor = try { Color.parseColor(ulColor) } catch (e: Exception) { Color.WHITE }
        body.setTextSize(fontSize.toFloat())

        body.gravity = when (align) {
            1 -> Gravity.CENTER_HORIZONTAL or Gravity.TOP
            2 -> Gravity.END or Gravity.TOP
            else -> Gravity.START or Gravity.TOP
        }
        body.setLineSpacing(0f, lineMult)

        val density = resources.displayMetrics.density
        val pad = (indentDp * density).toInt()
        body.setPadding(pad, (10 * density).toInt(), (10 * density).toInt(), (10 * density).toInt())

        body.setTextColor(Color.parseColor(textColor))
        body.highlightColor = Color.parseColor(highlight)
        if (shadow) tp.setShadowLayer(4f, 1f, 1f, Color.parseColor("#80000000")) else tp.clearShadowLayer()
    }

    private fun stripPrefix(line: String): String {
        var l = line
        if (l.startsWith("• ")) l = l.removePrefix("• ")
        Regex("^\\d+\\. ").find(l)?.let { l = l.removeRange(it.range) }
        return l
    }

    private fun applyList() {
        val lines = body.text.toString().split("\n").map { stripPrefix(it) }
        val rebuilt = lines.mapIndexed { i, l ->
            when {
                bullet -> if (l.isEmpty()) l else "• $l"
                number -> if (l.isEmpty()) l else "${i + 1}. $l"
                else -> l
            }
        }
        body.setText(rebuilt.joinToString("\n"))
    }

    private fun clearFormat() {
        bold = false; italic = false; underline = false; strike = false
        script = 0; align = 0; fontSize = 14; lineMult = 1.0f; indentDp = 0
        bullet = false; number = false
        textColor = "#FFFFFF"; highlight = "#00000000"; ulColor = "#FFFFFF"; scaleIdx = 1; spacingIdx = 1; shadow = false
        applyList()
        applyStyle()
        Toast.makeText(this, R.string.fmt_cleared, Toast.LENGTH_SHORT).show()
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
        val recompute = {
            val q = input.text.toString()
            findQuery = q
            findMatches.clear()
            if (q.isEmpty()) {
                findIdx = -1
            } else {
                val text = body.text.toString()
                var from = 0
                while (true) {
                    val i = text.indexOf(q, from)
                    if (i < 0) break
                    findMatches.add(i)
                    from = i + q.length
                }
                findIdx = if (findMatches.isEmpty()) -1 else 0
                selectMatch()
            }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) { recompute() }
        })
        AlertDialog.Builder(this)
            .setTitle(R.string.find)
            .setView(input)
            .setPositiveButton(R.string.find_next) { _, _ -> stepMatch(1) }
            .setNeutralButton(R.string.find_prev) { _, _ -> stepMatch(-1) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun selectMatch() {
        if (findIdx < 0 || findMatches.isEmpty()) {
            Toast.makeText(this, R.string.find_miss, Toast.LENGTH_SHORT).show()
            return
        }
        val start = findMatches[findIdx]
        body.setSelection(start, start + findQuery.length)
        Toast.makeText(this, getString(R.string.find_index, findIdx + 1, findMatches.size), Toast.LENGTH_SHORT).show()
    }

    private fun stepMatch(dir: Int) {
        if (findMatches.isEmpty()) {
            Toast.makeText(this, R.string.find_miss, Toast.LENGTH_SHORT).show()
            return
        }
        val n = findMatches.size
        findIdx = ((findIdx + dir) % n + n) % n
        selectMatch()
    }

    private fun replace() {
        val qIn = EditText(this).apply {
            hint = getString(R.string.find_hint)
            setTextColor(resources.getColor(R.color.text_light))
        }
        val rIn = EditText(this).apply {
            hint = getString(R.string.replace_hint)
            setTextColor(resources.getColor(R.color.text_light))
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 16)
            addView(qIn)
            addView(rIn)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.replace)
            .setView(col)
            .setPositiveButton(R.string.btn_replace_first) { _, _ ->
                val q = qIn.text.toString(); val r = rIn.text.toString()
                if (q.isEmpty()) return@setPositiveButton
                val ed = body.text
                val idx = ed.indexOf(q)
                if (idx < 0) { Toast.makeText(this, R.string.find_miss, Toast.LENGTH_SHORT).show(); return@setPositiveButton }
                ed.replace(idx, idx + q.length, r)
                body.setSelection(idx, idx + r.length)
                Toast.makeText(this, getString(R.string.replace_done, 1), Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton(R.string.btn_replace_all) { _, _ ->
                val q = qIn.text.toString(); val r = rIn.text.toString()
                if (q.isEmpty()) return@setNeutralButton
                val text = body.text.toString()
                val n = text.split(q).size - 1
                if (n == 0) { Toast.makeText(this, R.string.find_miss, Toast.LENGTH_SHORT).show(); return@setNeutralButton }
                body.setText(text.replace(q, r))
                Toast.makeText(this, getString(R.string.replace_done, n), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun clipManager() = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private fun copyAll() {
        clipManager().setPrimaryClip(ClipData.newPlainText("doc", body.text))
        Toast.makeText(this, R.string.copy, Toast.LENGTH_SHORT).show()
    }

    private fun cutAll() {
        clipManager().setPrimaryClip(ClipData.newPlainText("doc", body.text))
        body.setText("")
        Toast.makeText(this, R.string.cut, Toast.LENGTH_SHORT).show()
    }

    private fun paste() {
        val clip = clipManager().primaryClip
        if (clip == null || clip.itemCount == 0) {
            Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_SHORT).show(); return
        }
        val t = clip.getItemAt(0).text?.toString() ?: ""
        if (t.isEmpty()) { Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_SHORT).show(); return }
        val start = body.selectionStart.coerceAtLeast(0)
        body.text.insert(start, t)
    }

    private fun pickSymbol() {
        AlertDialog.Builder(this)
            .setTitle(R.string.symbol)
            .setItems(symbols.toTypedArray()) { _, which ->
                val start = body.selectionStart.coerceAtLeast(0)
                body.text.insert(start, symbols[which])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun pickDateTime() {
        val now = Date()
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        AlertDialog.Builder(this)
            .setTitle(R.string.date_time)
            .setItems(arrayOf(date, time)) { _, which ->
                val start = body.selectionStart.coerceAtLeast(0)
                body.text.insert(start, if (which == 0) date else time)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showStats() {
        val text = body.text.toString()
        val noSpace = text.replace(Regex("\\s"), "").length
        val withSpace = text.length
        val paras = text.split("\n").count { it.trim().isNotEmpty() }
        val lines = text.split("\n").size
        val msg = listOf(
            getString(R.string.stat_chars_nospace, noSpace),
            getString(R.string.stat_chars_space, withSpace),
            getString(R.string.stat_paragraphs, paras),
            getString(R.string.stat_lines, lines)
        ).joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle(R.string.stats)
            .setMessage(msg)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun swatchButton(hex: String, onClick: () -> Unit): Button {
        val density = resources.displayMetrics.density
        return Button(this).apply {
            text = ""
            val c = try { Color.parseColor(hex) } catch (e: Exception) { Color.TRANSPARENT }
            setBackgroundColor(c)
            val lp = LinearLayout.LayoutParams((44 * density).toInt(), (44 * density).toInt())
            lp.rightMargin = (10 * density).toInt()
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun pickTextColor() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(16, 16, 16, 16) }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.text_color).setView(row)
            .setNegativeButton(android.R.string.cancel, null).create()
        textColors.forEach { hex ->
            row.addView(swatchButton(hex) { textColor = hex; applyStyle(); dialog.dismiss() })
        }
        dialog.show()
    }

    private fun pickHighlight() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(16, 16, 16, 16) }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.highlight).setView(row)
            .setNegativeButton(android.R.string.cancel, null).create()
        highlightColors.forEach { hex ->
            row.addView(swatchButton(hex) { highlight = hex; applyStyle(); dialog.dismiss() })
        }
        dialog.show()
    }

    private fun pickUlColor() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(16, 16, 16, 16) }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.ul_color).setView(row)
            .setNegativeButton(android.R.string.cancel, null).create()
        textColors.forEach { hex ->
            row.addView(swatchButton(hex) { ulColor = hex; applyStyle(); dialog.dismiss() })
        }
        dialog.show()
    }

    private fun save() {
        val existing = fileName
        if (existing != null) { writeDoc(existing); return }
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
            put("strike", strike)
            put("script", script)
            put("align", align)
            put("fontSize", fontSize)
            put("lineMult", lineMult.toDouble())
            put("indentDp", indentDp)
            put("bullet", bullet)
            put("number", number)
            put("textColor", textColor)
            put("highlight", highlight)
            put("ulColor", ulColor)
            put("scaleIdx", scaleIdx)
            put("spacingIdx", spacingIdx)
            put("shadow", shadow)
        }
        Store.saveJson(this, "doc", name, json)
        Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
    }

    private fun open() {
        val files = Store.list(this, "doc")
        if (files.isEmpty()) { Toast.makeText(this, R.string.no_file, Toast.LENGTH_SHORT).show(); return }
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
                strike = json.optBoolean("strike", false)
                script = json.optInt("script", 0)
                align = json.optInt("align", 0)
                fontSize = json.optInt("fontSize", 14)
                lineMult = json.optDouble("lineMult", 1.0).toFloat()
                indentDp = json.optInt("indentDp", 0)
                bullet = json.optBoolean("bullet", false)
                number = json.optBoolean("number", false)
                textColor = json.optString("textColor", "#FFFFFF")
                highlight = json.optString("highlight", "#00000000")
                ulColor = json.optString("ulColor", "#FFFFFF")
                scaleIdx = json.optInt("scaleIdx", 1)
                spacingIdx = json.optInt("spacingIdx", 1)
                shadow = json.optBoolean("shadow", false)
                undoStack.clear()
                redoStack.clear()
                applyStyle()
            }
            .show()
    }
}
