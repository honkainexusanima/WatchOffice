package com.watchoffice.suite.update

import com.watchoffice.suite.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 软件更新：拉取 update.json 比对版本号，返回最新版本信息。
 * 离线 / 请求失败时通过 onError 回调，不做后台打扰。
 */
object UpdateChecker {

    private const val UPDATE_URL =
        "https://raw.githubusercontent.com/honkainexusanima/WatchOffice-update/main/update.json"

    data class UpdateInfo(
        val versionCode: Int,
        val versionName: String,
        val size: Long,
        val apkUrl: String,
        val notes: String
    )

    fun interface Callback {
        fun onResult(info: UpdateInfo?, error: String?)
    }

    fun check(cb: Callback) {
        Thread {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(UPDATE_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "WatchOffice/${BuildConfig.VERSION_NAME}")
                }
                val code = conn.responseCode
                if (code != 200) {
                    post(cb, null, "更新服务返回 $code")
                    return@Thread
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
                val json = JSONObject(body)
                val info = UpdateInfo(
                    versionCode = json.optInt("versionCode", 0),
                    versionName = json.optString("versionName", ""),
                    size = json.optLong("size", 0),
                    apkUrl = json.optString("apkUrl", ""),
                    notes = json.optString("notes", "")
                )
                post(cb, info, null)
            } catch (e: Exception) {
                post(cb, null, e.message ?: "网络请求失败")
            } finally {
                conn?.disconnect()
            }
        }.start()
    }

    private fun post(cb: Callback, info: UpdateInfo?, error: String?) {
        cb.onResult(info, error)
    }

    fun isNewer(info: UpdateInfo): Boolean = info.versionCode > BuildConfig.VERSION_CODE
}
