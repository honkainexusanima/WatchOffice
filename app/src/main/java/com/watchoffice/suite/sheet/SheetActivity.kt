package com.watchoffice.suite.sheet

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import com.watchoffice.suite.R
import com.watchoffice.suite.store.Store
import org.json.JSONObject

/**
 * 表格（Excel）编辑：网格录入、插入/删除行列、合并/拆分、常用公式（SUM/AVERAGE/MAX/MIN/COUNT）、
 * 升序降序、CSV 本地保存打开。
 */
class SheetActivity : Activity() {

    private lateinit var grid: TableLayout
    private lateinit var editCell: EditText
    private lateinit var cellRef: TextView

    private var cols = 6
    private var rows = 10
    private lateinit var cells: MutableList<MutableList<String>>
    private var selR = 0
    private var selC = 0

    /** 合并区：key "r,c" -> [spanRows, spanCols]，锚点保存内容。 */
    private val merged = HashMap<String, IntArray>()
    private var fileName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sheet)

        grid = findViewById(R.id.grid)
        editCell = findViewById(R.id.editCell)
        cellRef = findViewById(R.id.txtCellRef)

        cells = MutableList(rows) { MutableList(cols) { "" } }

        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnSave).setOnClickListener { save() }
        findViewById<Button>(R.id.btnOpen).setOnClickListener { open() }
        findViewById<Button>(R.id.btnRowAdd).setOnClickListener { insertRow() }
        findViewById<Button>(R.id.btnRowDel).setOnClickListener { deleteRow() }
        findViewById<Button>(R.id.btnColAdd).setOnClickListener { insertCol() }
        findViewById<Button>(R.id.btnColDel).setOnClickListener { deleteCol() }
        findViewById<Button>(R.id.btnMerge).setOnClickListener { merge() }
        findViewById<Button>(R.id.btnSplit).setOnClickListener { split() }
        findViewById<Button>(R.id.btnSortUp).setOnClickListener { sort(true) }
        findViewById<Button>(R.id.btnSortDown).setOnClickListener { sort(false) }

        editCell.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (::cells.isInitialized && !isCovered(selR, selC)) {
                    cells[selR][selC] = s?.toString() ?: ""
                    refresh()
                }
            }
        })

        select(0, 0)
        refresh()
    }

    private fun colLetter(c: Int): String {
        var n = c
        var s = ""
        do {
            s = ('A' + (n % 26)) + s
            n /= 26
        } while (n > 0)
        return s
    }

    private fun ref(r: Int, c: Int) = "${colLetter(c)}${r + 1}"

    private fun select(r: Int, c: Int) {
        if (r !in 0 until rows || c !in 0 until cols) return
        selR = r
        selC = c
        cellRef.text = ref(r, c)
        editCell.setText(if (isCovered(r, c)) "" else cells[r][c])
        refresh()
    }

    private fun anchorOf(r: Int, c: Int): Pair<Int, Int>? {
        for ((k, span) in merged) {
            val parts = k.split(",")
            val ar = parts[0].toInt()
            val ac = parts[1].toInt()
            if (r in ar until ar + span[0] && c in ac until ac + span[1]) return ar to ac
        }
        return null
    }

    private fun isCovered(r: Int, c: Int): Boolean {
        val a = anchorOf(r, c) ?: return false
        return a.first != r || a.second != c
    }

    private fun evalCell(r: Int, c: Int): String {
        val anchor = anchorOf(r, c)
        val raw = cells[anchor?.first ?: r][anchor?.second ?: c].trim()
        if (!raw.startsWith("=")) return raw
        return evalFormula(raw)
    }

    private fun evalFormula(raw: String): String {
        val body = raw.removePrefix("=").trim()
        val m = Regex("(?i)(SUM|AVERAGE|MAX|MIN|COUNT)\\(([A-Z]+)(\\d+):([A-Z]+)(\\d+)\\)").matchEntire(body)
            ?: return "ERR"
        val func = m.groupValues[1].uppercase()
        val c1 = colToIndex(m.groupValues[2])
        val r1 = m.groupValues[3].toInt() - 1
        val c2 = colToIndex(m.groupValues[4])
        val r2 = m.groupValues[5].toInt() - 1
        val values = ArrayList<Double>()
        for (r in r1..r2) for (c in c1..c2) {
            if (r in 0 until rows && c in 0 until cols) {
                cells[r][c].trim().toDoubleOrNull()?.let { values.add(it) }
            }
        }
        return when (func) {
            "COUNT" -> values.size.toString()
            "SUM" -> formatNum(values.sum())
            "AVERAGE" -> if (values.isEmpty()) "" else formatNum(values.sum() / values.size)
            "MAX" -> if (values.isEmpty()) "" else formatNum(values.maxOrNull()!!)
            "MIN" -> if (values.isEmpty()) "" else formatNum(values.minOrNull()!!)
            else -> "ERR"
        }
    }

    private fun colToIndex(letters: String): Int {
        var n = 0
        for (ch in letters) n = n * 26 + (ch - 'A' + 1)
        return n - 1
    }

    private fun formatNum(v: Double): String {
        if (v % 1.0 == 0.0) return v.toLong().toString()
        return String.format("%.2f", v)
    }

    private fun refresh() {
        grid.removeAllViews()
        val header = TableRow(this)
        header.addView(headerCell(""))
        for (c in 0 until cols) header.addView(headerCell(colLetter(c)))
        grid.addView(header)

        for (r in 0 until rows) {
            val row = TableRow(this)
            row.addView(headerCell((r + 1).toString()))
            for (c in 0 until cols) {
                val btn = Button(this)
                btn.text = evalCell(r, c)
                btn.textSize = 11f
                btn.minHeight = 0
                btn.minWidth = 0
                btn.setPadding(6, 4, 6, 4)
                btn.setBackgroundResource(if (r == selR && c == selC) R.drawable.bg_sheet else R.drawable.bg_panel)
                btn.setTextColor(resources.getColor(R.color.text_light))
                btn.setOnClickListener { select(r, c) }
                row.addView(btn)
            }
            grid.addView(row)
        }
    }

    private fun headerCell(text: String): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 10f
        tv.gravity = android.view.Gravity.CENTER
        tv.setTextColor(resources.getColor(R.color.text_sub))
        tv.minHeight = 0
        tv.minWidth = 44
        return tv
    }

    private fun insertRow() {
        if (rows >= 30) return
        cells.add(selR, MutableList(cols) { "" })
        rows++
        merged.clear()
        refresh()
    }

    private fun deleteRow() {
        if (rows <= 1) return
        cells.removeAt(selR)
        rows--
        selR = selR.coerceAtMost(rows - 1)
        merged.clear()
        select(selR, selC)
    }

    private fun insertCol() {
        if (cols >= 26) return
        cells.forEach { it.add(selC, "") }
        cols++
        merged.clear()
        refresh()
    }

    private fun deleteCol() {
        if (cols <= 1) return
        cells.forEach { it.removeAt(selC) }
        cols--
        selC = selC.coerceAtMost(cols - 1)
        merged.clear()
        select(selR, selC)
    }

    private fun merge() {
        if (selC + 1 >= cols) {
            Toast.makeText(this, R.string.merge_no_right, Toast.LENGTH_SHORT).show()
            return
        }
        merged["$selR,$selC"] = intArrayOf(1, 2)
        Toast.makeText(this, R.string.merge_done, Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun split() {
        val key = "$selR,$selC"
        if (merged.remove(key) == null) {
            Toast.makeText(this, R.string.split_none, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, R.string.split_done, Toast.LENGTH_SHORT).show()
        }
        refresh()
    }

    private fun sort(asc: Boolean) {
        val col = selC
        val rowsData = cells.toMutableList()
        rowsData.sortWith(Comparator { a, b ->
            val x = a[col].trim().toDoubleOrNull()
            val y = b[col].trim().toDoubleOrNull()
            val cmp = when {
                x != null && y != null -> x.compareTo(y)
                else -> a[col].compareTo(b[col])
            }
            if (asc) cmp else -cmp
        })
        cells.clear()
        cells.addAll(rowsData)
        merged.clear()
        refresh()
    }

    private fun save() {
        val existing = fileName
        if (existing != null) {
            writeSheet(existing)
            return
        }
        val input = EditText(this).apply {
            hint = getString(R.string.file_name_hint)
            setText("未命名表格")
            setTextColor(resources.getColor(R.color.text_light))
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.save)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = input.text.toString().ifEmpty { "未命名表格" }
                writeSheet(name)
                fileName = name
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun writeSheet(name: String) {
        val csv = cells.joinToString("\n") { row ->
            row.joinToString(",") { v ->
                if (v.contains(",") || v.contains("\"") || v.contains("\n"))
                    "\"" + v.replace("\"", "\"\"") + "\"" else v
            }
        }
        val json = JSONObject().apply {
            put("cols", cols)
            put("rows", rows)
            put("csv", csv)
        }
        Store.saveJson(this, "sheet", name, json)
        Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
    }

    private fun open() {
        val files = Store.list(this, "sheet")
        if (files.isEmpty()) {
            Toast.makeText(this, R.string.no_file, Toast.LENGTH_SHORT).show()
            return
        }
        val names = files.map { it.nameWithoutExtension }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.open)
            .setItems(names) { _, which ->
                val file = files[which]
                val json = Store.loadJson(this, "sheet", file.name) ?: return@setItems
                fileName = file.nameWithoutExtension
                cols = json.optInt("cols", 6)
                rows = json.optInt("rows", 10)
                val csv = json.optString("csv", "")
                loadedCsv(csv)
                merged.clear()
                select(0, 0)
            }
            .show()
    }

    private fun loadedCsv(csv: String) {
        val lines = csv.split("\n")
        cells = MutableList(rows) { MutableList(cols) { "" } }
        lines.forEachIndexed { r, line ->
            if (r >= rows) return@forEachIndexed
            val colsLine = line.split(",")
            colsLine.forEachIndexed { c, v ->
                if (c < cols) cells[r][c] = v.trim().removeSurrounding("\"").replace("\"\"", "\"")
            }
        }
    }
}
