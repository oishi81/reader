@file:Suppress("unused")

package io.legado.app.help.http

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import io.legado.app.data.entities.Cookie
import io.legado.app.help.http.api.CookieManager
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.TextUtils
import java.io.File

/**
 * Cookie 持久化存储。
 * 原版 Android Room 数据库在 Web Reader 中不可用，
 * 改为文件存储 /storage/cookies.json
 */
object CookieStore : CookieManager {

    private const val COOKIE_FILE = "/storage/cookies.json"

    private val gson = Gson()

    private fun loadAll(): MutableMap<String, String> {
        return try {
            val file = File(COOKIE_FILE)
            if (file.exists()) {
                val text = file.readText()
                if (text.isBlank() || text.trim() == "{}") {
                    mutableMapOf()
                } else {
                    val type = object : TypeToken<Map<String, String>>() {}.type
                    val map: Map<String, String>? = gson.fromJson(text, type)
                    map?.toMutableMap() ?: mutableMapOf()
                }
            } else {
                // 创建父目录
                file.parentFile?.mkdirs()
                file.writeText("{}")
                mutableMapOf()
            }
        } catch (e: Exception) {
            mutableMapOf()
        }
    }

    private fun saveAll(cookies: Map<String, String>) {
        try {
            val file = File(COOKIE_FILE)
            file.parentFile?.mkdirs()
            val json = gson.toJson(cookies)
            file.writeText(json)
        } catch (_: Exception) {
        }
    }

    override fun setCookie(url: String, cookie: String?) {
        if (cookie == null) return
        val domain = NetworkUtils.getSubDomain(url)
        val all = loadAll()
        all[domain] = cookie
        saveAll(all)
    }

    override fun replaceCookie(url: String, cookie: String) {
        if (TextUtils.isEmpty(url) || TextUtils.isEmpty(cookie)) return
        val domain = NetworkUtils.getSubDomain(url)
        val all = loadAll()
        val oldCookie = all[domain] ?: ""
        if (oldCookie.isEmpty()) {
            all[domain] = cookie
        } else {
            val cookieMap = cookieToMap(oldCookie)
            cookieMap.putAll(cookieToMap(cookie))
            val newCookie = mapToCookie(cookieMap)
            if (newCookie != null) {
                all[domain] = newCookie
            }
        }
        saveAll(all)
    }

    override fun getCookie(url: String): String {
        val domain = NetworkUtils.getSubDomain(url)
        return loadAll()[domain] ?: ""
    }

    override fun removeCookie(url: String) {
        val domain = NetworkUtils.getSubDomain(url)
        val all = loadAll()
        all.remove(domain)
        saveAll(all)
    }

    override fun cookieToMap(cookie: String): MutableMap<String, String> {
        val cookieMap = mutableMapOf<String, String>()
        if (cookie.isBlank()) {
            return cookieMap
        }
        val pairArray = cookie.split(";".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
        for (pair in pairArray) {
            val pairs = pair.split("=".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
            if (pairs.size == 1) {
                continue
            }
            val key = pairs[0].trim { it <= ' ' }
            val value = pairs[1]
            if (value.isNotBlank() || value.trim { it <= ' ' } == "null") {
                cookieMap[key] = value.trim { it <= ' ' }
            }
        }
        return cookieMap
    }

    override fun mapToCookie(cookieMap: Map<String, String>?): String? {
        if (cookieMap == null || cookieMap.isEmpty()) {
            return null
        }
        val builder = StringBuilder()
        for (key in cookieMap.keys) {
            val value = cookieMap[key]
            if (value?.isNotBlank() == true) {
                builder.append(key)
                    .append("=")
                    .append(value)
                    .append(";")
            }
        }
        return builder.deleteCharAt(builder.lastIndexOf(";")).toString()
    }

    fun clear() {
        saveAll(emptyMap())
    }

}