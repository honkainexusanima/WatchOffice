package com.watchoffice.suite.sheet

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import com.watchoffice.suite.R
import com.watchoffice.suite.store.Store
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 表格（Excel）编辑：网格录入、插入/删除行列、合并/拆分、区域公式（SUM/AVERAGE/MAX/MIN/COUNT/COUNTA/PRODUCT）
 * 与单值函数（ABS/INT/SQRT/SIGN/LEN/ROUND/EVEN/ODD/ISODD/SIN/COS/TAN/NOT/RAND/PI/MOD/TRUE/FALSE/NOW/TODAY/ROWS）、升序降序、筛选 / 清除、数字格式、填充颜色、单元格剪贴板、CSV 本地保存打开。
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
    /** 数字格式：key "r,c" -> 0 常规 1 百分比 2 货币 3 千位分隔。 */
    private val cellFmt = HashMap<String, Int>()
    /** 填充颜色：key "r,c" -> 颜色 hex。 */
    private val cellColor = HashMap<String, String>()
    /** 被筛选隐藏的行号。 */
    private val hiddenRows = HashSet<Int>()
    /** 冻结首行 / 首列（锁定显示）。 */
    private var freezeRow = false
    private var freezeCol = false
    /** 单元格垂直对齐：0 顶部 1 居中 2 底部。 */
    private var vAlign = 0
    /** 单元格水平对齐：0 左 1 居中 2 右。 */
    private var hAlign = 0
    /** 被筛选 / 隐藏的列号。 */
    private val hiddenCols = HashSet<Int>()
    /** 单元格内部剪贴板。 */
    private var copiedCell: String? = null
    private var cutMode = false
    /** 是否显示网格线。 */
    private var gridOn = true
    private var fileName: String? = null

    private val fillColors = listOf("#262C35", "#2D7DDD", "#2EAD6B", "#F2A21B", "#E5534B", "#F2C94C")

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
        findViewById<Button>(R.id.btnCellCopy).setOnClickListener { copyCell() }
        findViewById<Button>(R.id.btnCellCut).setOnClickListener { cutCell() }
        findViewById<Button>(R.id.btnCellPaste).setOnClickListener { pasteCell() }
        findViewById<Button>(R.id.btnFilter).setOnClickListener { filter() }
        findViewById<Button>(R.id.btnFilterClear).setOnClickListener { clearFilter() }
        findViewById<Button>(R.id.btnCellFmt).setOnClickListener { cycleFmt() }
        findViewById<Button>(R.id.btnCellFill).setOnClickListener { pickFill() }
        findViewById<Button>(R.id.btnFreezeRow).setOnClickListener { freezeRow = !freezeRow; toastFreeze(getString(R.string.freeze_row), freezeRow) }
        findViewById<Button>(R.id.btnFreezeCol).setOnClickListener { freezeCol = !freezeCol; toastFreeze(getString(R.string.freeze_col), freezeCol) }
        findViewById<Button>(R.id.btnCellClear).setOnClickListener { clearCell() }
        findViewById<Button>(R.id.btnVAlign).setOnClickListener { cycleVAlign() }
        findViewById<Button>(R.id.btnHAlign).setOnClickListener { cycleHAlign() }
        findViewById<Button>(R.id.btnFind).setOnClickListener { findReplace() }
        findViewById<Button>(R.id.btnHideRow).setOnClickListener {
            hiddenRows.add(selR); refresh(); Toast.makeText(this, R.string.hide_row, Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnHideCol).setOnClickListener {
            hiddenCols.add(selC); refresh(); Toast.makeText(this, R.string.hide_col, Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnShowAll).setOnClickListener {
            hiddenRows.clear(); hiddenCols.clear(); refresh(); Toast.makeText(this, R.string.show_all, Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnRecalc).setOnClickListener { refresh(); Toast.makeText(this, R.string.recalc_done, Toast.LENGTH_SHORT).show() }
        findViewById<Button>(R.id.btnDedup).setOnClickListener { dedup() }
        findViewById<Button>(R.id.btnGrid).setOnClickListener { toggleGrid() }
        findViewById<Button>(R.id.btnTranspose).setOnClickListener { transpose() }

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
    private fun key(r: Int, c: Int) = "$r,$c"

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

    private fun rawAt(r: Int, c: Int): String {
        val anchor = anchorOf(r, c)
        return cells[anchor?.first ?: r][anchor?.second ?: c]
    }

    private fun evalCell(r: Int, c: Int): String {
        val raw = rawAt(r, c).trim()
        if (!raw.startsWith("=")) return raw
        return evalFormula(raw)
    }

    private fun refDouble(r: Int, c: Int): Double? {
        if (r !in 0 until rows || c !in 0 until cols) return null
        return rawAt(r, c).trim().toDoubleOrNull()
    }

    private fun evalFormula(raw: String): String {
        val body = raw.removePrefix("=").trim()

        // 常量 PI()、RAND()
        if (body.equals("PI()", ignoreCase = true)) return kotlin.math.PI.toString()
        if (body.equals("RAND()", ignoreCase = true)) return formatNum(kotlin.random.Random.Default.nextDouble())

        // 逻辑常量 TRUE()/FALSE()、系统日期 NOW()/TODAY()
        if (body.equals("TRUE()", ignoreCase = true)) return "TRUE"
        if (body.equals("FALSE()", ignoreCase = true)) return "FALSE"
        if (body.equals("NOW()", ignoreCase = true))
            return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        if (body.equals("TODAY()", ignoreCase = true))
            return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        // 区域行数 ROWS(A1:B3)
        val rowsF = Regex("(?i)ROWS\\(([A-Z]+)(\\d+):([A-Z]+)(\\d+)\\)").matchEntire(body)
        if (rowsF != null) {
            val r1 = rowsF.groupValues[2].toInt() - 1
            val r2 = rowsF.groupValues[4].toInt() - 1
            return (r2 - r1 + 1).coerceAtLeast(0).toString()
        }

        // 两参数：MOD(a,b)
        val mod = Regex("(?i)MOD\\(([A-Z]+)(\\d+),([A-Z]+)(\\d+)\\)").matchEntire(body)
        if (mod != null) {
            val ar = mod.groupValues[2].toInt() - 1
            val ac = colToIndex(mod.groupValues[1])
            val br = mod.groupValues[5].toInt() - 1
            val bc = colToIndex(mod.groupValues[4])
            val a = refDouble(ar, ac) ?: return "ERR"
            val b = refDouble(br, bc) ?: return "ERR"
            if (b == 0.0) return "ERR"
            return formatNum(a - b * kotlin.math.floor(a / b))
        }

        // 单值函数：引用单个单元格，如 ABS(A1)、ROUND(B2)、SIN(A1)、NOT(B2)
        val u = Regex("(?i)(ABS|INT|SQRT|SIGN|LEN|ROUND|EVEN|ODD|ISODD|SIN|COS|TAN|NOT|EXP|LN|FACT|ACOS|ASIN|ATAN|SINH|COSH|TANH|LOWER|UPPER|PROPER|TRIM|ISERR|ISNA|VALUE)\\(([A-Z]+)(\\d+)\\)").matchEntire(body)
        if (u != null) {
            val f = u.groupValues[1].uppercase()
            val rr = u.groupValues[3].toInt() - 1
            val cc = colToIndex(u.groupValues[2])
            if (rr !in 0 until rows || cc !in 0 until cols) return "ERR"
            val refRaw = rawAt(rr, cc)
            if (f == "LEN") return refRaw.length.toString()
            if (f == "NOT") {
                when (refRaw.trim().uppercase()) {
                    "TRUE" -> return "FALSE"
                    "FALSE" -> return "TRUE"
                    else -> return "ERR"
                }
            }
            if (f == "ISODD") {
                val d = refRaw.trim().toDoubleOrNull() ?: return "ERR"
                return if (kotlin.math.abs(d).toLong() % 2 != 0L) "TRUE" else "FALSE"
            }
            // 文本变换与信息判断
            when (f) {
                "LOWER" -> return refRaw.trim().lowercase()
                "UPPER" -> return refRaw.trim().uppercase()
                "PROPER" -> return refRaw.trim().split(" ").joinToString(" ") { w ->
                    w.lowercase().replaceFirstChar { c -> c.uppercase() }
                }
                "TRIM" -> return refRaw.trim()
                "ISERR", "ISNA" -> return if (evalCell(rr, cc) == "ERR") "TRUE" else "FALSE"
                "VALUE" -> {
                    val v = refRaw.trim().toDoubleOrNull() ?: return "ERR"
                    return formatNum(v)
                }
            }
            val d = refRaw.trim().toDoubleOrNull() ?: return "ERR"
            return when (f) {
                "ABS" -> formatNum(kotlin.math.abs(d))
                "INT" -> d.toInt().toString()
                "SQRT" -> if (d < 0) "ERR" else formatNum(kotlin.math.sqrt(d))
                "SIGN" -> when { d > 0 -> "1"; d < 0 -> "-1"; else -> "0" }
                "ROUND" -> kotlin.math.round(d).toLong().toString()
                "SIN" -> formatNum(kotlin.math.sin(d))
                "COS" -> formatNum(kotlin.math.cos(d))
                "TAN" -> formatNum(kotlin.math.tan(d))
                "EXP" -> formatNum(kotlin.math.exp(d))
                "LN" -> if (d <= 0) "ERR" else formatNum(kotlin.math.ln(d))
                "FACT" -> {
                    if (d < 0 || d != d.toLong().toDouble()) return "ERR"
                    val n = d.toLong()
                    if (n > 20) return "ERR"
                    var f = 1L
                    for (k in 2..n) f *= k
                    f.toString()
                }
                "ACOS" -> if (d < -1 || d > 1) "ERR" else formatNum(kotlin.math.acos(d))
                "ASIN" -> if (d < -1 || d > 1) "ERR" else formatNum(kotlin.math.asin(d))
                "ATAN" -> formatNum(kotlin.math.atan(d))
                "SINH" -> formatNum(kotlin.math.sinh(d))
                "COSH" -> formatNum(kotlin.math.cosh(d))
                "TANH" -> formatNum(kotlin.math.tanh(d))
                "EVEN" -> {
                    val n = kotlin.math.abs(d)
                    val e = if (n % 2 == 0.0) n.toLong() else n.toLong() + 1
                    (if (d < 0) -e else e).toString()
                }
                "ODD" -> {
                    val n = kotlin.math.abs(d)
                    val o = if (n % 2 == 1.0) n.toLong() else n.toLong() + 1
                    (if (d < 0) -o else o).toString()
                }
                else -> "ERR"
            }
        }

        // 区域公式：SUM(A1:B2) 等
        val m = Regex("(?i)(SUM|AVERAGE|MAX|MIN|COUNT|PRODUCT|COUNTA)\\(([A-Z]+)(\\d+):([A-Z]+)(\\d+)\\)").matchEntire(body)
            ?: return "ERR"
        val func = m.groupValues[1].uppercase()
        val c1 = colToIndex(m.groupValues[2])
        val r1 = m.groupValues[3].toInt() - 1
        val c2 = colToIndex(m.groupValues[4])
        val r2 = m.groupValues[5].toInt() - 1
        val values = ArrayList<Double>()
        var nonEmpty = 0
        for (r in r1..r2) for (c in c1..c2) {
            if (r in 0 until rows && c in 0 until cols) {
                val cell = cells[r][c].trim()
                if (cell.isNotEmpty()) nonEmpty++
                cell.toDoubleOrNull()?.let { values.add(it) }
            }
        }
        return when (func) {
            "COUNT" -> values.size.toString()
            "COUNTA" -> nonEmpty.toString()
            "PRODUCT" -> if (values.isEmpty()) "0" else formatNum(values.reduce { a, b -> a * b })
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

    /** 按数字格式把单元格原始值渲染为显示文本。 */
    private fun displayCell(r: Int, c: Int): String {
        val raw = evalCell(r, c)
        if (raw.startsWith("=") || raw == "ERR") return raw
        val fmt = cellFmt[key(r, c)] ?: 0
        val v = raw.trim().toDoubleOrNull() ?: return raw
        return when (fmt) {
            1 -> "${Math.round(v * 100)}%"
            2 -> "¥${formatNum(v)}"
            3 -> if (v % 1.0 == 0.0) String.format("%,d", v.toLong()) else String.format("%,.2f", v)
            else -> raw
        }
    }

    private fun refresh() {
        grid.removeAllViews()
        val header = TableRow(this)
        header.addView(headerCell(""))
        for (c in 0 until cols) {
            if (!hiddenCols.contains(c)) header.addView(headerCell(colLetter(c)))
        }
        grid.addView(header)

        for (r in 0 until rows) {
            if (hiddenRows.contains(r)) continue
            val row = TableRow(this)
            row.addView(headerCell((r + 1).toString()))
            val vG = when (vAlign) { 1 -> Gravity.CENTER; 2 -> Gravity.BOTTOM; else -> Gravity.TOP }
            val hG = when (hAlign) { 1 -> Gravity.CENTER; 2 -> Gravity.END; else -> Gravity.START }
            for (c in 0 until cols) {
                if (hiddenCols.contains(c)) continue
                val btn = Button(this)
                btn.text = displayCell(r, c)
                btn.textSize = 11f
                btn.minHeight = 0
                btn.minWidth = 0
                btn.setPadding(6, 4, 6, 4)
                btn.gravity = vG or hG
                val bg = cellColor[key(r, c)]
                val locked = (freezeRow && r == 0) || (freezeCol && c == 0)
                when {
                    !gridOn -> btn.setBackgroundColor(Color.TRANSPARENT)
                    bg != null -> btn.setBackgroundColor(Color.parseColor(bg))
                    r == selR && c == selC -> btn.setBackgroundResource(R.drawable.bg_sheet)
                    locked -> btn.setBackgroundResource(R.drawable.bg_doc)
                    else -> btn.setBackgroundResource(R.drawable.bg_panel)
                }
                btn.setTypeface(if (locked) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT)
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
        hiddenRows.clear()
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
        hiddenRows.clear()
        refresh()
    }

    private fun dedup() {
        val seen = HashSet<String>()
        val kept = cells.filter { row ->
            val k = row[selC]
            if (seen.contains(k)) false else { seen.add(k); true }
        }
        val removed = rows - kept.size
        cells = kept.toMutableList()
        rows = cells.size
        if (rows == 0) { cells.add(MutableList(cols) { "" }); rows = 1 }
        merged.clear(); hiddenRows.clear(); hiddenCols.clear()
        selR = selR.coerceAtMost(rows - 1)
        refresh()
        Toast.makeText(this, getString(R.string.dedup_done, removed), Toast.LENGTH_SHORT).show()
    }

    private fun toggleGrid() {
        gridOn = !gridOn
        Toast.makeText(this, getString(if (gridOn) R.string.grid_on else R.string.grid_off), Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun transpose() {
        val newRows = cols
        val newCols = rows
        if (newRows > 30 || newCols > 26) {
            Toast.makeText(this, R.string.split_none, Toast.LENGTH_SHORT).show()
            return
        }
        val newCells = MutableList(newRows) { MutableList(newCols) { "" } }
        for (r in 0 until rows) for (c in 0 until cols) newCells[c][r] = cells[r][c]
        cells = newCells
        rows = newRows
        cols = newCols
        merged.clear(); hiddenRows.clear(); hiddenCols.clear(); cellFmt.clear(); cellColor.clear()
        selR = 0; selC = 0
        refresh()
        Toast.makeText(this, R.string.transpose_done, Toast.LENGTH_SHORT).show()
    }

    private fun copyCell() {
        copiedCell = rawAt(selR, selC)
        cutMode = false
        Toast.makeText(this, R.string.cell_copy, Toast.LENGTH_SHORT).show()
    }

    private fun cutCell() {
        copiedCell = rawAt(selR, selC)
        cutMode = true
        if (!isCovered(selR, selC)) cells[selR][selC] = ""
        refresh()
        Toast.makeText(this, R.string.cell_cut, Toast.LENGTH_SHORT).show()
    }

    private fun pasteCell() {
        val v = copiedCell
        if (v == null) { Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_SHORT).show(); return }
        if (!isCovered(selR, selC)) cells[selR][selC] = v
        if (cutMode) { copiedCell = null; cutMode = false }
        refresh()
        Toast.makeText(this, R.string.cell_paste, Toast.LENGTH_SHORT).show()
    }

    private fun filter() {
        val input = EditText(this).apply {
            hint = getString(R.string.filter_hint)
            setTextColor(resources.getColor(R.color.text_light))
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.filter)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val kw = input.text.toString().trim().lowercase()
                hiddenRows.clear()
                if (kw.isEmpty()) { refresh(); return@setPositiveButton }
                for (r in 0 until rows) {
                    if (!cells[r][selC].lowercase().contains(kw)) hiddenRows.add(r)
                }
                Toast.makeText(this, getString(R.string.filter_done, hiddenRows.size), Toast.LENGTH_SHORT).show()
                refresh()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun clearFilter() {
        hiddenRows.clear()
        Toast.makeText(this, R.string.filter_clear, Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun cycleFmt() {
        val k = key(selR, selC)
        val next = ((cellFmt[k] ?: 0) + 1) % 4
        cellFmt[k] = next
        val label = when (next) {
            1 -> R.string.fmt_percent
            2 -> R.string.fmt_currency
            3 -> R.string.fmt_thousands
            else -> R.string.fmt_normal
        }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun pickFill() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(16, 16, 16, 16) }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.cell_fill).setView(row)
            .setNegativeButton(android.R.string.cancel, null).create()
        val density = resources.displayMetrics.density
        fillColors.forEach { hex ->
            val btn = Button(this).apply {
                text = ""
                setBackgroundColor(Color.parseColor(hex))
                val lp = LinearLayout.LayoutParams((44 * density).toInt(), (44 * density).toInt())
                lp.rightMargin = (10 * density).toInt()
                layoutParams = lp
                setOnClickListener { cellColor[key(selR, selC)] = hex; dialog.dismiss(); refresh() }
            }
            row.addView(btn)
        }
        dialog.show()
    }

    private fun toastFreeze(label: String, on: Boolean) {
        Toast.makeText(this, "$label：" + if (on) "已锁定" else "已解锁", Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun cycleVAlign() {
        vAlign = (vAlign + 1) % 3
        val label = when (vAlign) { 1 -> R.string.valign_middle; 2 -> R.string.valign_bottom; else -> R.string.valign_top }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun cycleHAlign() {
        hAlign = (hAlign + 1) % 3
        val label = when (hAlign) { 1 -> R.string.halign_center; 2 -> R.string.halign_right; else -> R.string.halign_left }
        Toast.makeText(this, getString(label), Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun findReplace() {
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
            .setTitle(R.string.sheet_find)
            .setView(col)
            .setPositiveButton(R.string.sheet_find) { _, _ -> locate(qIn.text.toString()) }
            .setNeutralButton(R.string.btn_replace_all) { _, _ -> replaceAll(qIn.text.toString(), rIn.text.toString()) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun locate(q: String) {
        if (q.isEmpty()) return
        for (r in 0 until rows) {
            if (hiddenRows.contains(r)) continue
            for (c in 0 until cols) {
                if (hiddenCols.contains(c)) continue
                if (rawAt(r, c).contains(q)) {
                    select(r, c)
                    Toast.makeText(this, getString(R.string.cell_find_hit, ref(r, c)), Toast.LENGTH_SHORT).show()
                    return
                }
            }
        }
        Toast.makeText(this, R.string.find_miss, Toast.LENGTH_SHORT).show()
    }

    private fun replaceAll(q: String, rep: String) {
        if (q.isEmpty()) return
        var n = 0
        for (r in 0 until rows) for (c in 0 until cols) {
            if (!isCovered(r, c) && cells[r][c].contains(q)) {
                cells[r][c] = cells[r][c].replace(q, rep)
                n++
            }
        }
        refresh()
        Toast.makeText(this, getString(R.string.sheet_replace_done, n), Toast.LENGTH_SHORT).show()
    }

    private fun clearCell() {
        if (!isCovered(selR, selC)) cells[selR][selC] = ""
        editCell.setText("")
        refresh()
        Toast.makeText(this, R.string.cell_cleared, Toast.LENGTH_SHORT).show()
    }

    private fun save() {
        val existing = fileName
        if (existing != null) { writeSheet(existing); return }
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
                if (v.contains(",") || v.contains("\"")) || v.contains("\n")
                    "\"" + v.replace("\"", "\"\"") + "\"" else v
            }
        }
        val fmtObj = JSONObject()
        cellFmt.forEach { (k, v) -> fmtObj.put(k, v) }
        val colorObj = JSONObject()
        cellColor.forEach { (k, v) -> colorObj.put(k, v) }
        val hiddenArr = JSONArray()
        hiddenRows.forEach { hiddenArr.put(it) }
        val hiddenColArr = JSONArray()
        hiddenCols.forEach { hiddenColArr.put(it) }
        val json = JSONObject().apply {
            put("cols", cols)
            put("rows", rows)
            put("csv", csv)
            put("formats", fmtObj)
            put("colors", colorObj)
            put("hidden", hiddenArr)
            put("hiddenCols", hiddenColArr)
            put("freezeRow", freezeRow)
            put("freezeCol", freezeCol)
            put("vAlign", vAlign)
            put("hAlign", hAlign)
            put("gridOn", gridOn)
        }
        Store.saveJson(this, "sheet", name, json)
        Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
    }

    private fun open() {
        val files = Store.list(this, "sheet")
        if (files.isEmpty()) { Toast.makeText(this, R.string.no_file, Toast.LENGTH_SHORT).show(); return }
        val names = files.map { it.nameWithoutExtension }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.open)
            .setItems(names) { _, which ->
                val file = files[which]
                val json = Store.loadJson(this, "sheet", file.name) ?: return@setItems
                fileName = file.nameWithoutExtension
                cols = json.optInt("cols", 6)
                rows = json.optInt("rows", 10)
                loadedCsv(json.optString("csv", ""))
                cellFmt.clear(); cellColor.clear(); hiddenRows.clear(); hiddenCols.clear()
                json.optJSONObject("formats")?.let { o ->
                    o.keys().forEach { k -> cellFmt[k] = o.optInt(k, 0) }
                }
                json.optJSONObject("colors")?.let { o ->
                    o.keys().forEach { k -> cellColor[k] = o.optString(k, "#262C35") }
                }
                json.optJSONArray("hidden")?.let { arr ->
                    for (i in 0 until arr.length()) hiddenRows.add(arr.optInt(i))
                }
                json.optJSONArray("hiddenCols")?.let { arr ->
                    for (i in 0 until arr.length()) hiddenCols.add(arr.optInt(i))
                }
                merged.clear()
                freezeRow = json.optBoolean("freezeRow", false)
                freezeCol = json.optBoolean("freezeCol", false)
                vAlign = json.optInt("vAlign", 0)
                hAlign = json.optInt("hAlign", 0)
                gridOn = json.optBoolean("gridOn", true)
                copiedCell = null; cutMode = false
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
