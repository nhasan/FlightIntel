package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrAreaPart
import com.nadmm.airports.tfr.TfrList.TfrVertex
import com.nadmm.airports.tfr.TfrList.TfrVertexType
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TfrDetailFormatTest {
    @Test fun headerSkipsMissingOrRepeatedNames() {
        val tfr = Tfr().apply { notamId = "6/3909" }
        assertNull(tfr.displayName)
        tfr.name = "  "
        assertNull(tfr.displayName)
        tfr.name = tfr.notamId
        assertNull(tfr.displayName)
        tfr.name = "Palm Beach VIP"
        assertEquals("Palm Beach VIP", tfr.displayName)
    }

    @Test fun distanceLabelsIdentifyTheReferenceWhenInside() {
        val tfr = Tfr()
        fun nearby(distance: Double, origin: TfrOrigin) =
            TfrRow(tfr, NearbyTfr(tfr, emptyList(), distance, 45.0, origin))
        assertNull(TfrRow(tfr).distance)
        assertEquals("Over airport", nearby(0.0, TfrOrigin.AIRPORT).distance)
        assertEquals("Over your location", nearby(0.0, TfrOrigin.DEVICE).distance)
        assertEquals("%.1f NM NE".format(8.2), nearby(8.23, TfrOrigin.DEVICE).distance)
    }

    @Test fun statusChangesAtTheStartAndEnd() {
        val notice = Tfr().apply {
            activeTime = 100
            expireTime = 200
        }
        assertEquals(TfrStatus.UPCOMING, notice.statusAt(99))
        assertEquals(TfrStatus.ACTIVE, notice.statusAt(100))
        assertEquals(TfrStatus.EXPIRED, notice.statusAt(200))
        assertNull(notice.countdown(200))
    }

    @Test fun upcomingCountsDownToStartThenSwitchesToExpiration() {
        val notice = Tfr().apply { activeTime = 75.minutes.inWholeMilliseconds }
        assertEquals("Starts in 1 h 15 min", notice.countdown(0))
        notice.expireTime = notice.activeTime + 2.days.inWholeMilliseconds
        assertEquals("Starts in <1 min", notice.countdown(notice.activeTime - 1))
        assertEquals("Ends in 2 d", notice.countdown(notice.activeTime))
        assertNull(notice.countdown(notice.expireTime))
    }

    @Test fun activeCountdownOnlyAppearsForKnownEndsUnderThirtyDaysAway() {
        val notice = Tfr()
        assertNull(notice.countdown(0))
        notice.expireTime = 30.days.inWholeMilliseconds
        assertNull(notice.countdown(0))
        assertEquals("Ends in 29 d 23 h", notice.countdown(1))
        assertEquals("Ends in 1 h 15 min", notice.countdown(notice.expireTime - 75.minutes.inWholeMilliseconds))
    }

    @Test fun anEndWithoutAStartIsStillShown() {
        fun format(start: Long, end: Long) =
            TfrAreaFormat.period(start, end, { "$it" }, { a, b -> "$a to $b" })
        assertEquals("Until 200", format(Long.MAX_VALUE, 200))
        assertEquals("100 onwards", format(100, Long.MAX_VALUE))
        assertEquals("Until further notice", format(Long.MAX_VALUE, Long.MAX_VALUE))
        assertEquals("100 to 200", format(100, 200))
    }

    @Test fun closesBoundariesOnceAndKeepsArcsInPlace() {
        val start = TfrVertex(TfrVertexType.POINT, 10.0, 20.0)
        val arc = TfrVertex(TfrVertexType.ARC_CCW, 10.5, 20.0, 2.0)
        val end = TfrVertex(TfrVertexType.POINT, 11.0, 20.0)
        val part = TfrAreaPart(false, arrayListOf(start, arc, end))
        assertEquals(listOf(start, arc, end, start), part.closedBoundary())
        part.vertices.add(start)
        assertEquals(4, part.closedBoundary().size)
    }

    @Test fun exclusionCircleKeepsItsCenterAndRadius() {
        val circle = TfrVertex(TfrVertexType.CIRCLE, 27.0, -80.0, 2.0)
        val excluded = TfrAreaPart(true, arrayListOf(circle))
        assertEquals(circle, excluded.circle)
        assertEquals(listOf(circle), excluded.closedBoundary())
    }

    @Test fun originalTextKeepsLineBreaksAndHandlesMissingFields() {
        assertEquals("First\nSecond\nThird", "First\\nSecond\nThird".noticeText())
        assertNull("  ".noticeText())
        assertNull(null.noticeText())
    }

    @Test fun missingInstructionsShowTheFullDecodedNoticeAfterTheGeneralRestriction() {
        val tfr = Tfr().apply {
            notamId = "6/3083"
            restriction = "General restriction"
            text = "!FDC 6/3083 FDC AIRSPACE NOTICE...ALL ACFT BLW\\nWI 5NM OF 123456N0123456W\n2612170001-2812180001"
            prepareText()
        }
        (val original, val restrictions, val decoded) = TfrDetailText(tfr)
        assertEquals(tfr.text?.replace("\\n", "\n"), original)
        assertEquals(listOf("General restriction"), restrictions)
        assertEquals("ALL AIRCRAFT BELOW\nWITHIN 5NM OF 123456N0123456W\n2612170001-2812180001", decoded)
    }

    @Test fun onlyTheOpeningHeadingForThisNoticeIsRemoved() {
        val tfr = Tfr().apply { notamId = "6/3083" }
        fun decoded(text: String): String {
            tfr.text = text
            tfr.prepareText()
            return requireNotNull(TfrDetailText(tfr).decoded)
        }
        val body = "SPECIAL NOTICE...SEE !FDC 6/3083 PART 2"
        assertEquals(body, decoded("!FDC 6/3083 FDC PART 1 OF 2 SECURITY...  $body"))
        assertEquals(body, decoded(body))
        assertEquals("ZHU TX..$body", decoded("!FDC 6/3083 ZHU TX..$body"))
        assertEquals("FIRST.\n$body", decoded("!FDC 6/3083 FIRST.\\n$body"))
        assertEquals("!FDC 6/3084 FDC...$body", decoded("!FDC 6/3084 FDC...$body"))
    }

    @Test fun decodingKeepsDefinedAcronymsFacilityCodesAndWebAddressesReadable() {
        val tfr = Tfr().apply {
            text = "UNMANNED AIRCRAFT SYSTEM (UAS) OPS. POTOMAC TRACON (PCT). CTC PCT. 50 PCT. HTTPS://TEST.COM"
            prepareText()
        }
        assertEquals(
            "UNMANNED AIRCRAFT SYSTEM (UAS) OPERATIONS. POTOMAC TRACON (PCT). CONTACT PCT. 50 PERCENT. HTTPS://TEST.COM",
            TfrDetailText(tfr).decoded,
        )
    }

    @Test fun stateCodesInTheHeadingStayIntactWhileDistancesInTheBodyAreDecoded() {
        val tfr = Tfr().apply {
            notamId = "6/1206"
            text = "!FDC 6/1206 ZAB AZ,NM,TX..AIRSPACE WI 5 NM"
            prepareText()
        }
        assertEquals("ZAB AZ,NM,TX..AIRSPACE WITHIN 5 NAUTICAL MILES", TfrDetailText(tfr).decoded)
    }

    @Test fun structuredInstructionsStayInOrderAndSuppressTheDecodedFallback() {
        val tfr = Tfr().apply {
            restriction = "Restriction"
            instructions.addAll(listOf("First\\nline", " ", "Second"))
            text = "ACFT WI 5NM"
            prepareText()
        }
        (val restrictions, val original, val decoded) = TfrDetailText(tfr)
        assertEquals(listOf("Restriction", "First\nline", "Second"), restrictions)
        assertEquals("AIRCRAFT WITHIN 5NM", tfr.decodedText)
        assertNull(decoded)
        assertEquals("ACFT WI 5NM", original)
    }

    @Test fun blankInstructionsUseTheNoticeEvenWithoutAGeneralRestriction() {
        val tfr = Tfr().apply {
            instructions.addAll(listOf(" ", "\\n", "\n"))
            text = "ACFT WI 5NM"
            prepareText()
        }
        assertEquals("AIRCRAFT WITHIN 5NM", TfrDetailText(tfr).decoded)
    }

    @Test fun missingOrBlankTextAddsNoEmptyParagraphs() {
        val tfr = Tfr()
        assertEquals(emptyList<String>(), TfrDetailText(tfr).restrictions)
        assertNull(TfrDetailText(tfr).decoded)
        tfr.notamId = "6/3083"
        tfr.text = "!FDC 6/3083 FDC AIRSPACE NOTICE..."
        tfr.prepareText()
        assertNull(TfrDetailText(tfr).decoded)
        tfr.restriction = "Restriction only"
        tfr.text = " \\n "
        tfr.prepareText()
        (val original, val restrictions, val decoded) = TfrDetailText(tfr)
        assertNull(original)
        assertNull(decoded)
        assertEquals(listOf("Restriction only"), restrictions)
    }

    @Test fun locationShowsCityThenStateAndSkipsMissingParts() {
        val tfr = Tfr()
        assertEquals("", tfr.formatLocation())
        tfr.state = "Florida"
        assertEquals("Florida", tfr.formatLocation())
        tfr.city = "West Palm Beach"
        assertEquals("West Palm Beach, Florida", tfr.formatLocation())
        tfr.state = " "
        assertEquals("West Palm Beach", tfr.formatLocation())
    }
}
