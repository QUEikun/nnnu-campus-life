package com.qzc.campuslife.data

import android.content.Context
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class CampusQuote(val text: String, val author: String? = null, val source: String? = null)

/** Hitokoto quote cache with a 24 hour automatic refresh window. */
object QuoteStore {
    private const val TTL_MS = 24L * 60 * 60 * 1000
    private const val KEY_TEXT = "quote_text"
    private const val KEY_AUTHOR = "quote_author"
    private const val KEY_SOURCE = "quote_source"
    private const val KEY_CACHED_AT = "quote_cached_at"

    fun cached(ctx: Context): CampusQuote? {
        val prefs = IcsStore.prefs(ctx)
        val text = prefs.getString(KEY_TEXT, null)?.takeIf { it.isNotBlank() } ?: return null
        return CampusQuote(text, prefs.getString(KEY_AUTHOR, null), prefs.getString(KEY_SOURCE, null))
    }

    fun needsRefresh(ctx: Context, now: Long = System.currentTimeMillis()): Boolean {
        val prefs = IcsStore.prefs(ctx)
        return cached(ctx) == null || now - prefs.getLong(KEY_CACHED_AT, 0L) >= TTL_MS
    }

    fun save(ctx: Context, quote: CampusQuote, now: Long = System.currentTimeMillis()) {
        IcsStore.prefs(ctx).edit()
            .putString(KEY_TEXT, quote.text)
            .putString(KEY_AUTHOR, quote.author)
            .putString(KEY_SOURCE, quote.source)
            .putLong(KEY_CACHED_AT, now)
            .apply()
    }

    fun fetch(): CampusQuote? {
        var connection: HttpsURLConnection? = null
        return try {
            connection = URL("https://v1.hitokoto.cn/?c=e&c=d&c=i&c=k&encode=json")
                .openConnection() as HttpsURLConnection
            connection.connectTimeout = 4500
            connection.readTimeout = 4500
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val text = json.optString("hitokoto").trim().takeIf { it.isNotEmpty() } ?: return null
            CampusQuote(
                text = text,
                author = json.optString("from_who").trim().takeIf { it.isNotEmpty() && it != "null" },
                source = json.optString("from").trim().takeIf { it.isNotEmpty() && it != "null" }
            )
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
