package com.watchoffice.suite.store

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * 本地文件存取：三件套工程文件保存在应用私有目录 suite/<kind>/ 下。
 * kind: doc（文字）、sheet（表格 CSV）、slide（演示）。
 */
object Store {

    private fun root(ctx: Context, kind: String): File =
        File(ctx.filesDir, "suite/$kind").apply { if (!exists()) mkdirs() }

    fun list(ctx: Context, kind: String): List<File> =
        root(ctx, kind).listFiles()?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun file(ctx: Context, kind: String, name: String): File =
        File(root(ctx, kind), sanitize(name))

    fun saveJson(ctx: Context, kind: String, name: String, obj: JSONObject) {
        file(ctx, kind, name).writeText(obj.toString(), Charsets.UTF_8)
    }

    fun loadJson(ctx: Context, kind: String, name: String): JSONObject? =
        runCatching { JSONObject(file(ctx, kind, name).readText(Charsets.UTF_8)) }.getOrNull()

    fun saveCsv(ctx: Context, kind: String, name: String, csv: String) {
        file(ctx, kind, name).writeText(csv, Charsets.UTF_8)
    }

    fun loadCsv(ctx: Context, kind: String, name: String): String? =
        runCatching { file(ctx, kind, name).readText(Charsets.UTF_8) }.getOrNull()

    fun delete(ctx: Context, kind: String, name: String) {
        runCatching { file(ctx, kind, name).delete() }
    }

    private fun sanitize(name: String): String {
        val cleaned = name.trim().replace(Regex("[^\\w\\u4e00-\\u9fa5.-]"), "_")
            .replace(Regex("\\.+$"), "")
        return if (cleaned.isEmpty()) "未命名" else cleaned
    }
}
