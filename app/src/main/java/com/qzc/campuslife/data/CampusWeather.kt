package com.qzc.campuslife.data

import android.content.Context
import org.json.JSONObject
import java.net.URL
import java.time.LocalDateTime
import java.time.ZoneId
import javax.net.ssl.HttpsURLConnection

/**
 * Nanning city-level weather using Open-Meteo's free non-commercial Forecast API.
 * Coordinates are fixed to the municipal center (no device location or user data).
 * Current conditions are model estimates; data: Open-Meteo, CC BY 4.0.
 */
internal data class CampusWeather(
    val temperatureC: Double,
    val weatherCode: Int,
    val modelTimeMs: Long,
    val fetchedAtMs: Long
) {
    fun isUsable(now: Long): Boolean =
        modelTimeMs in (now - MAX_CACHE_AGE_MS)..(now + CLOCK_TOLERANCE_MS) &&
            fetchedAtMs in (now - MAX_CACHE_AGE_MS)..(now + CLOCK_TOLERANCE_MS)

    fun isFresh(now: Long): Boolean =
        isUsable(now) &&
            now - fetchedAtMs < FETCH_TTL_MS &&
            now - modelTimeMs < MODEL_TTL_MS
}

internal const val FETCH_TTL_MS = 30L * 60 * 1000
internal const val MODEL_TTL_MS = 60L * 60 * 1000
internal const val MAX_CACHE_AGE_MS = 12L * 60 * 60 * 1000
internal const val CLOCK_TOLERANCE_MS = 30L * 60 * 1000

internal fun weatherDescription(code: Int): String = when (code) {
    0 -> "晴"
    1 -> "少云"
    2 -> "多云"
    3 -> "阴"
    45, 48 -> "雾"
    51, 53, 55 -> "毛毛雨"
    56, 57 -> "冻毛毛雨"
    61 -> "小雨"
    63 -> "中雨"
    65 -> "大雨"
    66, 67 -> "冻雨"
    71 -> "小雪"
    73 -> "中雪"
    75, 77 -> "雪"
    80, 81, 82 -> "阵雨"
    85, 86 -> "阵雪"
    95 -> "雷雨"
    96, 99 -> "雷雨伴冰雹"
    else -> "天气状况未知"
}

/** The API uses ISO local time in the requested Asia/Shanghai timezone. */
internal fun parseCampusWeather(body: String, fetchedAtMs: Long): CampusWeather? = try {
    val root = JSONObject(body)
    require(!root.optBoolean("error"))
    val current = root.getJSONObject("current")
    val temperature = current.getDouble("temperature_2m")
    require(temperature.isFinite() && temperature in -90.0..65.0)
    val codeNumber = current.getDouble("weather_code")
    require(codeNumber.isFinite() && codeNumber in 0.0..99.0 && codeNumber % 1.0 == 0.0)
    val timestamp = LocalDateTime.parse(current.getString("time"))
        .atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
    CampusWeather(temperature, codeNumber.toInt(), timestamp, fetchedAtMs)
        .takeIf { it.isUsable(fetchedAtMs) }
} catch (_: Exception) {
    null
}

internal object CampusWeatherStore {
    const val SOURCE_URL = "https://open-meteo.com/"
    private const val API_URL = "https://api.open-meteo.com/v1/forecast" +
        "?latitude=22.81667&longitude=108.31667&current=temperature_2m,weather_code" +
        "&temperature_unit=celsius&timezone=Asia%2FShanghai&forecast_days=1"
    private const val STORE = "campus_weather_v1"
    private const val K_TEMP = "temperature_c"
    private const val K_CODE = "weather_code"
    private const val K_MODEL = "model_time"
    private const val K_FETCH = "fetched_at"
    private const val K_ATTEMPT = "last_attempt"
    private const val AUTO_RETRY_MS = 5L * 60 * 1000
    private const val MANUAL_RETRY_MS = 60L * 1000

    private fun prefs(context: Context) =
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    fun cached(context: Context, now: Long = System.currentTimeMillis()): CampusWeather? =
        try {
            val p = prefs(context)
            CampusWeather(
                p.getString(K_TEMP, null)?.toDoubleOrNull() ?: Double.NaN,
                p.getInt(K_CODE, -1),
                p.getLong(K_MODEL, 0L),
                p.getLong(K_FETCH, 0L)
            ).takeIf {
                it.temperatureC.isFinite() && it.temperatureC in -90.0..65.0 &&
                    it.weatherCode in 0..99 && it.modelTimeMs > 0L &&
                    it.fetchedAtMs > 0L && it.isUsable(now)
            }
        } catch (_: Exception) {
            null
        }

    /**
     * Call only on a worker thread. Shared preferences throttle repeated requests across
     * recomposition, tab switches and process restarts, including after network failure.
     * A manual retry can run after one minute. Old data is never returned past max age.
     */
    @Synchronized
    fun refresh(context: Context, force: Boolean = false): CampusWeather? {
        val now = System.currentTimeMillis()
        val old = cached(context, now)
        if (!force && old?.isFresh(now) == true) return old
        val p = prefs(context)
        val sinceAttempt = now - p.getLong(K_ATTEMPT, 0L)
        if (sinceAttempt in 0 until (if (force) MANUAL_RETRY_MS else AUTO_RETRY_MS)) return old
        p.edit().putLong(K_ATTEMPT, now).apply()
        val reading = fetch()
        if (reading != null) {
            p.edit()
                .putString(K_TEMP, reading.temperatureC.toString())
                .putInt(K_CODE, reading.weatherCode)
                .putLong(K_MODEL, reading.modelTimeMs)
                .putLong(K_FETCH, reading.fetchedAtMs)
                .apply()
            return reading
        }
        return cached(context)
    }

    private fun fetch(): CampusWeather? {
        var connection: HttpsURLConnection? = null
        return try {
            connection = URL(API_URL).openConnection() as HttpsURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 4500
            connection.readTimeout = 4500
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) return null
            // Forecast payload is very small; bound the response before JSON parsing.
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(1024)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (result.length + count > 32 * 1024) return null
                    result.append(buffer, 0, count)
                }
                result.toString()
            }
            parseCampusWeather(body, System.currentTimeMillis())
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
