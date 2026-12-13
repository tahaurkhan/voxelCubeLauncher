package com.tahaur.cubelauncher.widgets

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherCodeMapperTest {

    @Test
    fun describe_mapsCommonWmoCodes() {
        assertEquals("Clear Sky", WeatherCodeMapper.describe(0))
        assertEquals("Partly Cloudy", WeatherCodeMapper.describe(2))
        assertEquals("Overcast", WeatherCodeMapper.describe(3))
        assertEquals("Foggy", WeatherCodeMapper.describe(45))
        assertEquals("Rain", WeatherCodeMapper.describe(63))
        assertEquals("Snow", WeatherCodeMapper.describe(75))
        assertEquals("Thunderstorm", WeatherCodeMapper.describe(95))
    }
}
