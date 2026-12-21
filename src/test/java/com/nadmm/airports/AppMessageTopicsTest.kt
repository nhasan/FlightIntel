package com.nadmm.airports

import org.junit.Assert.assertEquals
import org.junit.Test

class AppMessageTopicsTest {
    @Test fun subscribesToGeneralMessagesWithOrWithoutAHomeAirport() {
        assertEquals(listOf("all"), appMessageTopics(""))
        assertEquals(listOf("all"), appMessageTopics("KSFO"))
    }

    @Test fun testAirportAddsTheTestTopicAndKeepsGeneralMessages() {
        assertEquals(listOf("all", "test"), appMessageTopics("TEST"))
    }
}
