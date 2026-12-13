package com.watchoffice.suite

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import android.app.Activity
import com.watchoffice.suite.doc.DocActivity
import com.watchoffice.suite.slide.SlideActivity
import com.watchoffice.suite.sheet.SheetActivity
import com.watchoffice.suite.update.UpdateChecker
import java.util.Locale

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.btnWord).setOnClickListener {
            startActivity(Intent(this, DocActivity::class.java))
        }
        findViewById<Button>(R.id.btnSheet).setOnClickListener {
            startActivity(Intent(this, SheetActivity::class.java))
        }
        findViewById<Button>(R.id.btnSlide).setOnClickListener {
            startActivity(Intent(this, SlideActivity::class.java))
        }
        findViewById<Button>(R.id.btnUpdate).setOnClickListener { checkUpdate() }

        findViewById<TextView>(R.id.txtVersion).text =
            String.format(Locale.US, "v%s (%d)", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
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
