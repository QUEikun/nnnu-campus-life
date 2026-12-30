package com.qzc.campuslife.data

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class CampusWeatherTest {
    private val now = Instant.parse("2026-12-30T14:20:00Z").toEpochMilli()
    private val valid =
        """{"current":{"time":"2026-12-30T22:15","interval":900,"temperature_2m":15.3,"weather_code":0}}"""

    @Test fun parseRealResponseShape() {
        val weather = requireNotNull(parseCampusWeather(valid, now))
        assertEquals(15.3, weather.temperatureC, 0.0)
        assertEquals(0, weather.weatherCode)
        assertEquals(Instant.parse("2026-12-30T14:15:00Z").toEpochMilli(), weather.modelTimeMs)
        assertTrue(weather.isFresh(now))
    }

    @Test fun rejectsMissingInvalidAndStaleResponses() {
        assertNull(parseCampusWeather("""{"error":true}""", now))
        assertNull(parseCampusWeather(valid.replace("15.3", "123.0"), now))
        assertNull(parseCampusWeather(valid.replace("22:15", "00:00"), now))
        assertNull(parseCampusWeather(valid.replace("22:15", "23:45"), now))
        assertNull(parseCampusWeather(valid.replace("\"weather_code\":0", "\"weather_code\":null"), now))
    }

    @Test fun expiresCacheAndDistinguishesFreshness() {
        val weather = requireNotNull(parseCampusWeather(valid, now))
        assertFalse(weather.isFresh(now + FETCH_TTL_MS))
        assertTrue(weather.isUsable(now + FETCH_TTL_MS))
        assertFalse(weather.isUsable(now + MAX_CACHE_AGE_MS))
    }

    @Test fun mapsWmoCodesWithoutInventingUnknownWeather() {
        assertEquals("晴", weatherDescription(0))
        assertEquals("中雨", weatherDescription(63))
        assertEquals("雷雨伴冰雹", weatherDescription(99))
        assertEquals("天气状况未知", weatherDescription(10))
    }
}
