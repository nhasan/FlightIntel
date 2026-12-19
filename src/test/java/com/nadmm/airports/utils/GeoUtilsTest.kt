package com.nadmm.airports.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoUtilsTest {
    @Test fun fractionalBearingsHaveNoGapsBetweenCompassSectors() {
        val directions = "N NNE NE ENE E ESE SE SSE S SSW SW WSW W WNW NW NNW".split(' ')
        directions.forEachIndexed { index, direction ->
            val boundary = 11.25f + index * 22.5f
            assertEquals(direction, GeoUtils.getCardinalDirection(boundary))
            assertEquals(directions[(index + 1) % directions.size], GeoUtils.getCardinalDirection(boundary + 0.001f))
        }
    }
}
