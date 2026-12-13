package com.lblovewyj.checkdorm.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object CloudSync {
    private const val BASE = "https://msytkmxcphxdlqdlydkh.supabase.co/rest/v1/backups"
    private const val KEY = "sb_publishable_yBSmoHxxRnNFAdHdRDZaJQ_z0xLZDyv"

    fun upload(data: String) {
        val conn = URL(BASE).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("apikey", KEY)
        conn.setRequestProperty("Authorization", "Bearer $KEY")
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Prefer", "resolution=merge-duplicates")
        conn.doOutput = true
        val body = JSONObject().put("id", "main").put("data", data).toString()
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        check(conn.responseCode in 200..299) { "上传失败 ${conn.responseCode}" }
    }

    fun download(): String {
        val conn = URL("$BASE?id=eq.main&select=data").openConnection() as HttpURLConnection
        conn.setRequestProperty("apikey", KEY)
        conn.setRequestProperty("Authorization", "Bearer $KEY")
        check(conn.responseCode in 200..299) { "下载失败 ${conn.responseCode}" }
        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        val arr = JSONArray(text)
        check(arr.length() > 0) { "云端还没有备份" }
        return arr.getJSONObject(0).getString("data")
    }
}
