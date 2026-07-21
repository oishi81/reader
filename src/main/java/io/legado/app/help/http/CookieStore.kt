@file:Suppress("unused")

package io.legado.app.help.http

import io.legado.app.utils.TextUtils
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.GSON
import io.legado.app.help.http.api.CookieManager
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Cookie 持久化存储
 * 将 Cookie 以 JSON 格式存储到 storage/cookies.json 文件中
 */
object CookieStore : CookieManager {

    private val cookies = ConcurrentHashMap<String, String>()
    private var loaded = false
    private val lock = Any()

    private fun getCookieFile(): File {
        val workDir = System.getProperty("user.dir") ?: "."
        return File(workDir, "storage/cookies.json")
    }

    private fun loadFromFile() {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val file = getCookieFile()
            if (file.exists()) {
                try {
                    val text = file.readText().trim()
                    if (text.isNotEmpty()) {
                        val map = GSON.fromJson(text, Map::class.java)
                        if (map != null) {
                            @Suppress("UNCHECKED_CAST")
                            cookies.putAll(map as Map<String, String>)
                        }
                    }
                } catch (e: Exception) {
                    cookies.clear()
                }
            }
            loaded = true
        }
    }

    private fun saveToFile() {
        synchronized(lock) {
            val file = getCookieFile()
            file.parentFile?.mkdirs()
            file.writeText(GSON.toJson(cookies))
        }
    }

    override fun setCookie(url: String, cookie: String?) {
        loadFromFile()
        val domain = NetworkUtils.getSubDomain(url)
        if (cookie == null) {
            cookies.remove(domain)
        } else {
            cookies[domain] = cookie
        }
        saveToFile()
    }

    override fun replaceCookie(url: String, cookie: String) {
        if (TextUtils.isEmpty(url) || TextUtils.isEmpty(cookie)) {
            return
        }
        val oldCookie = getCookie(url)
        if (TextUtils.isEmpty(oldCookie)) {
            setCookie(url, cookie)
        } else {
            val cookieMap = cookieToMap(oldCookie)
            cookieMap.putAll(cookieToMap(cookie))
            val newCookie = mapToCookie(cookieMap)
            newCookie?.let {
                setCookie(url, it)
            }
        }
    }

    override fun getCookie(url: String): String {
        loadFromFile()
        val domain = NetworkUtils.getSubDomain(url)
        return cookies[domain] ?: ""
    }

    override fun removeCookie(url: String) {
        loadFromFile()
        val domain = NetworkUtils.getSubDomain(url)
        cookies.remove(domain)
        saveToFile()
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
        return if (builder.isNotEmpty()) {
            builder.deleteCharAt(builder.lastIndexOf(";")).toString()
        } else null
    }

    fun clear() {
        synchronized(lock) {
            cookies.clear()
            loaded = true
            saveToFile()
        }
    }
}
