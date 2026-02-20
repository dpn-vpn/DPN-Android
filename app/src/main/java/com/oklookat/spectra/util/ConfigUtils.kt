package com.oklookat.spectra.util

import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import java.net.URLDecoder

object ConfigUtils {

    fun extractRemark(link: String): String? {
        return try {
            when {
                link.startsWith("vmess://") -> {
                    val base64 = link.substring(8)
                    val jsonStr = String(Base64.decode(base64, Base64.DEFAULT))
                    val json = JSONObject(jsonStr)
                    if (json.has("ps")) json.getString("ps") else null
                }
                link.startsWith("vless://") || link.startsWith("trojan://") || link.startsWith("shadowsocks://") || link.startsWith("ss://") -> {
                    val uri = Uri.parse(link)
                    uri.fragment?.let { URLDecoder.decode(it, "UTF-8") }
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }
}
