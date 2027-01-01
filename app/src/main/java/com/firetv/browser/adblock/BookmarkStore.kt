package com.firetv.browser.adblock

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class BookmarkItem(
    val title: String,
    val url: String
)

class BookmarkStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("firetv_bookmarks_prefs", Context.MODE_PRIVATE)

    private val defaultBookmarks = listOf(
        BookmarkItem("Google", "https://www.google.com"),
        BookmarkItem("Naver", "https://www.naver.com"),
        BookmarkItem("Daum", "https://www.daum.net"),
        BookmarkItem("YouTube", "https://www.youtube.com"),
        BookmarkItem("Wikipedia", "https://ko.wikipedia.org"),
        BookmarkItem("DuckDuckGo", "https://duckduckgo.com")
    )

    fun getBookmarks(): List<BookmarkItem> {
        val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return defaultBookmarks
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<BookmarkItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val url = obj.optString("url").trim()
                if (title.isNotEmpty() && url.isNotEmpty()) {
                    list.add(BookmarkItem(title, url))
                }
            }
            if (list.isEmpty()) defaultBookmarks else list
        } catch (_: Exception) {
            defaultBookmarks
        }
    }

    fun addBookmark(title: String, url: String) {
        val current = getBookmarks().toMutableList()
        if (current.none { it.url == url }) {
            current.add(0, BookmarkItem(title.ifBlank { url }, url))
            saveBookmarks(current)
        }
    }

    fun removeBookmark(url: String) {
        val current = getBookmarks().filterNot { it.url == url }
        saveBookmarks(current)
    }

    fun replaceBookmarks(items: List<BookmarkItem>) {
        val cleaned = normalizeBookmarks(items)
        if (cleaned.isNotEmpty()) {
            saveBookmarks(cleaned)
        }
    }

    fun mergeBookmarks(incoming: List<BookmarkItem>): List<BookmarkItem> {
        val merged = normalizeBookmarks(getBookmarks() + incoming)
        if (merged.isNotEmpty()) {
            saveBookmarks(merged)
        }
        return merged
    }

    private fun normalizeBookmarks(items: List<BookmarkItem>): List<BookmarkItem> {
        val seenUrls = LinkedHashSet<String>()
        val out = mutableListOf<BookmarkItem>()
        items.forEach { item ->
            val url = item.url.trim()
            if (url.isNotEmpty() && seenUrls.add(url)) {
                val title = item.title.trim().ifEmpty { url }
                out.add(BookmarkItem(title = title, url = url))
            }
        }
        return out
    }

    private fun saveBookmarks(list: List<BookmarkItem>) {
        val arr = JSONArray()
        list.forEach { item ->
            val obj = JSONObject()
            obj.put("title", item.title)
            obj.put("url", item.url)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
    }

    companion object {
        private const val KEY_BOOKMARKS = "bookmarks_json"
    }
}
