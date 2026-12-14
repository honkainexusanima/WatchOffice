package com.watchoffice.suite

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.watchoffice.suite.doc.DocActivity
import com.watchoffice.suite.slide.SlideActivity
import com.watchoffice.suite.sheet.SheetActivity
import com.watchoffice.suite.store.Entry
import com.watchoffice.suite.store.Store
import com.watchoffice.suite.update.UpdateChecker
import java.util.Locale

const val EXTRA_NAME = "extra_name"

class MainActivity : Activity() {

    private var currentCat = "all"

    private lateinit var fileList: LinearLayout
    private lateinit var catButtons: List<Button>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        fileList = findViewById(R.id.fileList)

        val btnCatAll = findViewById<Button>(R.id.btnCatAll)
        val btnCatDoc = findViewById<Button>(R.id.btnCatDoc)
        val btnCatSheet = findViewById<Button>(R.id.btnCatSheet)
        val btnCatSlide = findViewById<Button>(R.id.btnCatSlide)
        catButtons = listOf(btnCatAll, btnCatDoc, btnCatSheet, btnCatSlide)

        val cats = listOf("all", "doc", "sheet", "slide")
        catButtons.forEach { btn ->
            btn.setOnClickListener {
                currentCat = cats[catButtons.indexOf(btn)]
                renderList()
            }
        }

        findViewById<Button>(R.id.btnNewDoc).setOnClickListener {
            startActivity(Intent(this, DocActivity::class.java))
        }
        findViewById<Button>(R.id.btnNewSheet).setOnClickListener {
            startActivity(Intent(this, SheetActivity::class.java))
        }
        findViewById<Button>(R.id.btnNewSlide).setOnClickListener {
            startActivity(Intent(this, SlideActivity::class.java))
        }
        findViewById<Button>(R.id.btnUpdate).setOnClickListener { checkUpdate() }

        findViewById<TextView>(R.id.txtVersion).text =
            String.format(Locale.US, "v%s (%d)", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)

        renderList()
    }

    override fun onResume() {
        super.onResume()
        renderList()
    }

    private fun renderList() {
        val active = mapOf("all" to 0, "doc" to 1, "sheet" to 2, "slide" to 3)
        catButtons.forEachIndexed { i, btn ->
            btn.setBackgroundResource(
                if (i == active[currentCat]) R.drawable.bg_cat_active else R.drawable.bg_panel
            )
        }

        fileList.removeAllViews()
        val entries = Store.listAll(this).filter { currentCat == "all" || it.kind == currentCat }

        if (entries.isEmpty()) {
            val empty = TextView(this)
            empty.text = getString(R.string.home_empty)
            empty.setTextColor(resources.getColor(R.color.text_sub))
            empty.textSize = 12f
            empty.gravity = Gravity.CENTER
            empty.setPadding(0, 32, 0, 32)
            fileList.addView(empty)
            return
        }

        for (entry in entries) fileList.addView(buildRow(entry))
    }

    private fun buildRow(entry: Entry): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setBackgroundResource(R.drawable.bg_panel)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.bottomMargin = 6
        row.layoutParams = lp
        row.setPadding(10, 10, 10, 10)

        val tag = TextView(this)
        val (tagRes, bgRes) = when (entry.kind) {
            "doc" -> R.string.tag_doc to R.drawable.bg_doc
            "sheet" -> R.string.tag_sheet to R.drawable.bg_sheet
            else -> R.string.tag_slide to R.drawable.bg_slide
        }
        tag.setText(tagRes)
        tag.setBackgroundResource(bgRes)
        tag.setTextColor(resources.getColor(R.color.text_light))
        tag.textSize = 10f
        tag.gravity = Gravity.CENTER
        val tagLp = LinearLayout.LayoutParams(44, 32)
        tagLp.marginEnd = 10
        tag.layoutParams = tagLp
        row.addView(tag)

        val text = TextView(this)
        text.text = entry.file.nameWithoutExtension
        text.setTextColor(resources.getColor(R.color.text_light))
        text.textSize = 12f
        text.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        row.addView(text)

        row.setOnClickListener {
            openEntry(entry)
        }
        return row
    }

    private fun openEntry(entry: Entry) {
        val intent = when (entry.kind) {
            "doc" -> Intent(this, DocActivity::class.java)
            "sheet" -> Intent(this, SheetActivity::class.java)
            else -> Intent(this, SlideActivity::class.java)
        }
        intent.putExtra(EXTRA_NAME, entry.file.name)
        startActivity(intent)
    }

    private fun checkUpdate() {
        Toast.makeText(this, R.string.update, Toast.LENGTH_SHORT).show()
        UpdateChecker.check { info, error ->
            runOnUiThread {
                when {
                    error != null -> AlertDialog.Builder(this)
                        .setTitle(R.string.update)
                        .setMessage(error)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                    info == null -> AlertDialog.Builder(this)
                        .setTitle(R.string.update)
                        .setMessage(R.string.msg_already_latest)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                    UpdateChecker.isNewer(info) -> showUpdateDialog(info)
                    else -> AlertDialog.Builder(this)
                        .setTitle(R.string.update)
                        .setMessage(R.string.msg_already_latest)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }
        }
    }

    private fun showUpdateDialog(info: UpdateChecker.UpdateInfo) {
        val sizeMb = if (info.size > 0) String.format(Locale.US, "%.2f MB", info.size / 1024.0 / 1024.0) else ""
        val msg = "新版本 ${info.versionName}\n$sizeMb\n\n${info.notes}"
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_new_version)
            .setMessage(msg)
            .setPositiveButton(R.string.btn_download) { _, _ ->
                if (info.apkUrl.isNotEmpty()) {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)))
                }
            }
            .setNegativeButton(R.string.btn_later, null)
            .show()
    }
}