package com.lblovewyj.checkdorm.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object CloudSync {
    private const val BASE = "https://msytkmxcphxdlqdlydkh.supabase.co/rest/v1/rpc"
    private const val KEY = "sb_publishable_yBSmoHxxRnNFAdHdRDZaJQ_z0xLZDyv"

    private fun call(fn: String, body: JSONObject): String {
        val conn = URL("$BASE/$fn").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("apikey", KEY)
        conn.setRequestProperty("Authorization", "Bearer $KEY")
        conn.setRequestProperty("Content-Type", "application/json")
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        check(conn.responseCode in 200..299) { "云同步失败 ${conn.responseCode}" }
        return conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
    }

    fun upload(code: String, data: String) {
        call("upload_backup", JSONObject().put("p_code", code).put("p_data", data))
    }

    fun download(code: String): String {
        val text = call("download_backup", JSONObject().put("p_code", code))
        val data = org.json.JSONTokener(text).nextValue()
        check(data is String && data.isNotBlank()) { "云端还没有备份" }
        return data
    }
}
