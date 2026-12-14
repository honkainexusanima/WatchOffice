package com.watchoffice.suite.slide

import android.app.Activity
import android.app.AlertDialog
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
import org.json.JSONArray
import org.json.JSONObject

/**
 * 演示（PPT）编辑：多幻灯片管理，标题 / 正文录入，正文加粗 / 斜体 / 下划线 / 字号 / 对齐、
 * 背景颜色，新增 / 复制 / 删除 / 前后排序，翻页浏览，本地保存打开。
 */
class SlideActivity : Activity() {

    private data class Slide(
        var title: String,
        var body: String,
        var b: Boolean = false,
        var i: Boolean = false,
        var u: Boolean = false,
        var strike: Boolean = false,
        var size: Int = 13,
        var align: Int = 0,
        var bg: String = "#1C2128",
        var layout: Int = 0,
        var notes: String = "",
        var textColor: String = "#FFFFFF",
        var titleColor: String = "#FFFFFF",
        var bullet: Boolean = false,
        var number: Boolean = false,
        var titleB: Boolean = false,
        var titleSize: Int = 15,
        var bodyLine: Float = 1.0f,
        var titleI: Boolean = false,
        var titleU: Boolean = false,
        var script: Int = 0,
        var hidden: Boolean = false,
        var shadow: Boolean = false
    )

    private lateinit var editTitle: EditText
    private lateinit var editBody: EditText
    private lateinit var editNotes: EditText
    private lateinit var counter: TextView

    private val deck = mutableListOf<Slide>()
    private var current = 0
    private var fileName: String? = null

    private val bgColors = listOf("#1C2128", "#262C35", "#2D7DDD", "#2EAD6B", "#F2A21B", "#E5534B")
    private val textColors = listOf("#FFFFFF", "#E5534B", "#2D7DDD", "#2EAD6B", "#F2C94C", "#9AA1A9")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_slide)

        editTitle = findViewById(R.id.editTitle)
        editBody = findViewById(R.id.editBody)
        editNotes = findViewById(R.id.editNotes)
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
        findViewById<Button>(R.id.btnBold).setOnClickListener { deck[current].b = !deck[current].b; applyStyle() }
        findViewById<Button>(R.id.btnItalic).setOnClickListener { deck[current].i = !deck[current].i; applyStyle() }
        findViewById<Button>(R.id.btnUnderline).setOnClickListener { deck[current].u = !deck[current].u; applyStyle() }
        findViewById<Button>(R.id.btnSizeDec).setOnClickListener { deck[current].size = (deck[current].size - 1).coerceIn(10, 22); applyStyle() }
        findViewById<Button>(R.id.btnSizeInc).setOnClickListener { deck[current].size = (deck[current].size + 1).coerceIn(10, 22); applyStyle() }
        findViewById<Button>(R.id.btnAlign).setOnClickListener { deck[current].align = (deck[current].align + 1) % 3; applyStyle() }
        findViewById<Button>(R.id.btnStrike).setOnClickListener { deck[current].strike = !deck[current].strike; applyStyle() }
        findViewById<Button>(R.id.btnColor).setOnClickListener { pickColor() }
        findViewById<Button>(R.id.btnTitleColor).setOnClickListener { pickTitleColor() }
        findViewById<Button>(R.id.btnTitleBold).setOnClickListener { deck[current].titleB = !deck[current].titleB; applyStyle() }
        findViewById<Button>(R.id.btnTitleSizeDec).setOnClickListener { deck[current].titleSize = (deck[current].titleSize - 1).coerceIn(12, 22); applyStyle() }
        findViewById<Button>(R.id.btnTitleSizeInc).setOnClickListener { deck[current].titleSize = (deck[current].titleSize + 1).coerceIn(12, 22); applyStyle() }
        findViewById<Button>(R.id.btnBodyLine).setOnClickListener { cycleBodyLine() }
        findViewById<Button>(R.id.btnTitleItalic).setOnClickListener { deck[current].titleI = !deck[current].titleI; applyStyle() }
        findViewById<Button>(R.id.btnTitleUnderline).setOnClickListener {
            deck[current].titleU = !deck[current].titleU
            applyStyle()
        }
        findViewById<Button>(R.id.btnScript).setOnClickListener { cycleScript() }
        findViewById<Button>(R.id.btnBullet).setOnClickListener { toggleBullet() }
        findViewById<Button>(R.id.btnNumber).setOnClickListener { toggleNumber() }
        findViewById<Button>(R.id.btnBg).setOnClickListener { pickBg() }
        findViewById<Button>(R.id.btnLayout).setOnClickListener { cycleLayout() }
        findViewById<Button>(R.id.btnHide).setOnClickListener { toggleHide() }
        findViewById<Button>(R.id.btnBgAll).setOnClickListener { applyBgAll() }
        findViewById<Button>(R.id.btnShadow).setOnClickListener {
            deck[current].shadow = !deck[current].shadow
            Toast.makeText(this, if (deck[current].shadow) R.string.shadow_on else R.string.shadow_off, Toast.LENGTH_SHORT).show()
            applyStyle()
        }

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (deck.isEmpty()) return
                deck[current].title = editTitle.text.toString()
                deck[current].body = editBody.text.toString()
                deck[current].notes = editNotes.text.toString()
            }
        }
        editTitle.addTextChangedListener(watcher)
        editBody.addTextChangedListener(watcher)
        editNotes.addTextChangedListener(watcher)

        render()
    }

    private fun render() {
        if (deck.isEmpty()) return
        val slide = deck[current]
        editTitle.setText(slide.title)
        editBody.setText(slide.body)
        editNotes.setText(slide.notes)
        counter.text = "${current + 1}/${deck.size}" + if (deck[current].hidden) "（隐藏）" else ""
        applyLayout()
        applyStyle()
    }

    private fun applyLayout() {
        when (deck[current].layout) {
            1 -> { editTitle.visibility = android.view.View.VISIBLE; editBody.visibility = android.view.View.GONE }
            2 -> { editTitle.visibility = android.view.View.GONE; editBody.visibility = android.view.View.VISIBLE }
            else -> { editTitle.visibility = android.view.View.VISIBLE; editBody.visibility = android.view.View.VISIBLE }
        }
    }

    private fun cycleLayout() {
        deck[current].layout = (deck[current].layout + 1) % 3
        val label = when (deck[current].layout) {
            1 -> R.string.layout_title_only
            2 -> R.string.layout_body_only
            else -> R.string.layout_title_body
        }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        applyLayout()
    }

    private fun toggleHide() {
        val s = deck[current]
        s.hidden = !s.hidden
        Toast.makeText(this, if (s.hidden) R.string.slide_hidden_on else R.string.slide_hidden_off, Toast.LENGTH_SHORT).show()
        render()
    }

    private fun applyBgAll() {
        val bg = deck[current].bg
        deck.forEach { it.bg = bg }
        applyStyle()
        Toast.makeText(this, R.string.bg_all_done, Toast.LENGTH_SHORT).show()
    }

    private fun cycleBodyLine() {
        val s = deck[current]
        s.bodyLine = when (s.bodyLine) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        val label = when (s.bodyLine) { 1.5f -> R.string.line_one_half; 2.0f -> R.string.line_two; else -> R.string.line_one }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        applyStyle()
    }

    private fun cycleScript() {
        val s = deck[current]
        s.script = (s.script + 1) % 3
        val label = when (s.script) { 1 -> R.string.script_super; 2 -> R.string.script_sub; else -> R.string.script_normal }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        applyStyle()
    }

    private fun applyStyle() {
        val s = deck[current]
        val style = when {
            s.b && s.i -> Typeface.BOLD_ITALIC
            s.b -> Typeface.BOLD
            s.i -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        editBody.typeface = Typeface.create("sans-serif", style)
        editBody.paint.isUnderlineText = s.u
        editBody.paint.isStrikeThruText = s.strike
        editBody.setTextSize(s.size.toFloat())
        editBody.setLineSpacing(0f, s.bodyLine)
        if (s.shadow) editBody.paint.setShadowLayer(4f, 1f, 1f, Color.parseColor("#80000000")) else editBody.paint.clearShadowLayer()
        val shift = (s.size * resources.displayMetrics.density / 2).toInt()
        editBody.paint.baselineShift = when (s.script) { 1 -> -shift; 2 -> shift; else -> 0 }
        editBody.setTextColor(try { Color.parseColor(s.textColor) } catch (e: Exception) { Color.WHITE })
        val g = when (s.align) {
            1 -> Gravity.CENTER_HORIZONTAL or Gravity.TOP
            2 -> Gravity.END or Gravity.TOP
            else -> Gravity.START or Gravity.TOP
        }
        editBody.gravity = g
        editTitle.gravity = g
        val tStyle = when {
            s.titleB && s.titleI -> Typeface.BOLD_ITALIC
            s.titleB -> Typeface.BOLD
            s.titleI -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        editTitle.typeface = Typeface.create("sans-serif", tStyle)
        editTitle.setTextSize(s.titleSize.toFloat())
        editTitle.paint.isUnderlineText = s.titleU
        editTitle.setTextColor(try { Color.parseColor(s.titleColor) } catch (e: Exception) { Color.WHITE })
        val bgc = try { Color.parseColor(s.bg) } catch (e: Exception) { Color.parseColor("#1C2128") }
        editBody.setBackgroundColor(bgc)
        editTitle.setBackgroundColor(bgc)
    }

    private fun prev() {
        var i = current
        do { i-- } while (i >= 0 && deck[i].hidden)
        if (i >= 0) { current = i; render() }
    }

    private fun next() {
        var i = current
        do { i++ } while (i < deck.size && deck[i].hidden)
        if (i < deck.size) { current = i; render() }
    }

    private fun add() {
        deck.add(Slide("", ""))
        current = deck.size - 1
        render()
    }

    private fun copy() {
        val src = deck[current]
        deck.add(current + 1, Slide(src.title, src.body, src.b, src.i, src.u, src.strike, src.size, src.align, src.bg, src.layout, src.notes, src.textColor, src.titleColor, src.bullet, src.number, src.titleB, src.titleSize, src.bodyLine, src.titleI, src.titleU, src.script, src.hidden, src.shadow))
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

    private fun pickBg() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(16, 16, 16, 16) }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.slide_bg).setView(row)
            .setNegativeButton(android.R.string.cancel, null).create()
        val density = resources.displayMetrics.density
        bgColors.forEach { hex ->
            val btn = Button(this).apply {
                text = ""
                setBackgroundColor(Color.parseColor(hex))
                val lp = LinearLayout.LayoutParams((44 * density).toInt(), (44 * density).toInt())
                lp.rightMargin = (10 * density).toInt()
                layoutParams = lp
                setOnClickListener { deck[current].bg = hex; dialog.dismiss(); applyStyle() }
            }
            row.addView(btn)
        }
        dialog.show()
    }

    private fun pickColor() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 16, 16, 16)
        }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.text_color).setView(row)
            .setNegativeButton(android.R.string.cancel, null).create()
        val density = resources.displayMetrics.density
        textColors.forEach { hex ->
            val btn = Button(this).apply {
                text = ""
                setBackgroundColor(Color.parseColor(hex))
                val lp = LinearLayout.LayoutParams((44 * density).toInt(), (44 * density).toInt())
                lp.rightMargin = (10 * density).toInt()
                layoutParams = lp
                setOnClickListener { deck[current].textColor = hex; dialog.dismiss(); applyStyle() }
            }
            row.addView(btn)
        }
        dialog.show()
    }

    private fun pickTitleColor() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 16, 16, 16)
        }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.title_color).setView(row)
            .setNegativeButton(android.R.string.cancel, null).create()
        val density = resources.displayMetrics.density
        textColors.forEach { hex ->
            val btn = Button(this).apply {
                text = ""
                setBackgroundColor(Color.parseColor(hex))
                val lp = LinearLayout.LayoutParams((44 * density).toInt(), (44 * density).toInt())
                lp.rightMargin = (10 * density).toInt()
                layoutParams = lp
                setOnClickListener { deck[current].titleColor = hex; dialog.dismiss(); applyStyle() }
            }
            row.addView(btn)
        }
        dialog.show()
    }

    private fun stripListPrefix(line: String): String {
        var l = line
        if (l.startsWith("• ")) l = l.removePrefix("• ")
        Regex("^\\d+\\. ").find(l)?.let { l = l.removeRange(it.range) }
        return l
    }

    private fun toggleBullet() {
        val s = deck[current]
        s.bullet = !s.bullet
        if (s.bullet) s.number = false
        val lines = s.body.split("\n").map { stripListPrefix(it) }
        s.body = if (s.bullet)
            lines.joinToString("\n") { if (it.isEmpty()) it else "• $it" }
        else lines.joinToString("\n")
        editBody.setText(s.body)
    }

    private fun toggleNumber() {
        val s = deck[current]
        s.number = !s.number
        if (s.number) s.bullet = false
        val lines = s.body.split("\n").map { stripListPrefix(it) }
        s.body = if (s.number)
            lines.mapIndexed { i, l -> if (l.isEmpty()) l else "${i + 1}. $l" }.joinToString("\n")
        else lines.joinToString("\n")
        editBody.setText(s.body)
    }

    private fun save() {
        val existing = fileName
        if (existing != null) { writeDeck(existing); return }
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
        deck.forEach { s ->
            arr.put(JSONObject().apply {
                put("title", s.title)
                put("body", s.body)
                put("b", s.b)
                put("i", s.i)
                put("u", s.u)
                put("strike", s.strike)
                put("size", s.size)
                put("align", s.align)
                put("bg", s.bg)
                put("layout", s.layout)
                put("notes", s.notes)
                put("textColor", s.textColor)
                put("titleColor", s.titleColor)
                put("bullet", s.bullet)
                put("number", s.number)
                put("titleB", s.titleB)
                put("titleSize", s.titleSize)
                put("bodyLine", s.bodyLine.toDouble())
                put("titleI", s.titleI)
                put("titleU", s.titleU)
                put("script", s.script)
                put("hidden", s.hidden)
                put("shadow", s.shadow)
            })
        }
        val json = JSONObject().put("slides", arr)
        Store.saveJson(this, "slide", name, json)
        Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
    }

    private fun open() {
        val files = Store.list(this, "slide")
        if (files.isEmpty()) { Toast.makeText(this, R.string.no_file, Toast.LENGTH_SHORT).show(); return }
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
                    deck.add(Slide(
                        o.optString("title", ""),
                        o.optString("body", ""),
                        o.optBoolean("b", false),
                        o.optBoolean("i", false),
                        o.optBoolean("u", false),
                        o.optBoolean("strike", false),
                        o.optInt("size", 13),
                        o.optInt("align", 0),
                        o.optString("bg", "#1C2128"),
                        o.optInt("layout", 0),
                        o.optString("notes", ""),
                        o.optString("textColor", "#FFFFFF"),
                        o.optString("titleColor", "#FFFFFF"),
                        o.optBoolean("bullet", false),
                        o.optBoolean("number", false),
                        o.optBoolean("titleB", false),
                        o.optInt("titleSize", 15),
                        o.optDouble("bodyLine", 1.0).toFloat(),
                        o.optBoolean("titleI", false),
                        o.optBoolean("titleU", false),
                        o.optInt("script", 0),
                        o.optBoolean("hidden", false),
                        o.optBoolean("shadow", false)
                    ))
                }
                if (deck.isEmpty()) deck.add(Slide("", ""))
                current = 0
                render()
            }
            .show()
    }
}
