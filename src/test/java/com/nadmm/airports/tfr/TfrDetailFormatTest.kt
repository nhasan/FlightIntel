package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrAreaPart
import com.nadmm.airports.tfr.TfrList.TfrVertex
import com.nadmm.airports.tfr.TfrList.TfrVertexType
import java.time.Instant
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test fun activeCountdownOnlyAppearsForKnownEndsUnderTenDaysAway() {
        val notice = Tfr()
        assertNull(notice.countdown(0))
        notice.expireTime = 10.days.inWholeMilliseconds
        assertNull(notice.countdown(0))
        assertEquals("Ends in 9 d", notice.countdown(1))
        assertEquals("Ends in 3 d", notice.countdown(7.days.inWholeMilliseconds))
        assertEquals("Ends in 2 d 23 h", notice.countdown(7.days.inWholeMilliseconds + 1))
        assertEquals("Ends in 1 h 15 min", notice.countdown(notice.expireTime - 75.minutes.inWholeMilliseconds))
    }

    @Test fun upcomingCountdownUsesTheSameCutoffsAsExpiration() {
        val notice = Tfr().apply { activeTime = 10.days.inWholeMilliseconds }
        assertEquals(TfrStatus.UPCOMING, notice.statusAt(0))
        assertNull(notice.countdown(0))
        assertEquals("Starts in 9 d", notice.countdown(1))
        assertEquals("Starts in 3 d", notice.countdown(7.days.inWholeMilliseconds))
        assertEquals("Starts in 2 d 23 h", notice.countdown(7.days.inWholeMilliseconds + 1))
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

    @Test fun anchorageRestrictionsStartAtTheReliefInstructionAndKeepTheCoordinationContact() {
        val tfr = Tfr().apply {
            notamId = "6/4971"
            activeTime = Instant.parse("2026-12-23T16:00:00Z").toEpochMilli()
            expireTime = Instant.parse("2026-12-23T19:00:00Z").toEpochMilli()
            val points = arrayListOf(
                TfrVertex(TfrVertexType.POINT, 60.95722, -149.11917),
                TfrVertex(TfrVertexType.POINT, 60.97833, -149.08222),
                TfrVertex(TfrVertexType.POINT, 60.96111, -149.04694),
                TfrVertex(TfrVertexType.POINT, 60.94278, -149.09472),
            )
            areas += TfrList.TfrArea(null, null, null, activeTime, expireTime, null, null,
                arrayListOf(TfrAreaPart(false, points)))
            restriction = "No pilots may operate an aircraft in the areas covered by this NOTAM (except as described)."
            instructions += "ONLY RELIEF ACFT OPS ARE AUTH IN THE AIRSPACE"
            text = "!FDC 6/4971 ZAN AK..AIRSPACE ANCHORAGE, AK..TEMPORARY FLIGHT RESTRICTIONS " +
                "PURSUANT TO 14 CFR SECTION 91.137(A)(1), AVALANCHE CONTROL, WI AN AREA DEFINED AS " +
                "605726N1490709W (TED099028) TO 605842N1490456W (TED096028) TO 605740N1490249W (TED097029) " +
                "TO 605634N1490541W (TED100029) TO POINT OF ORIGIN SFC-6000FT. " +
                "ONLY RELIEF ACFT OPS ARE AUTH IN THE AIRSPACE. ALYESKA RESORT AVALANCHE CONTROL IS IN " +
                "CHARGE OF ON SCENE EMERG RESPONSE ACTIVITY. ANCHORAGE /ZAN/ ARTCC TEL 907-269-1103 " +
                "IS THE FAA CDN FAC. 2612231600-2612231900"
            prepareText()
        }
        (val restrictions, val original, val decoded) = TfrDetailText(tfr)
        assertEquals(tfr.text, original)
        assertEquals(listOf(tfr.restriction), restrictions)
        assertEquals(
            "ONLY RELIEF AIRCRAFT OPERATIONS ARE AUTHORIZED IN THE AIRSPACE. ALYESKA RESORT AVALANCHE CONTROL " +
                "IS IN CHARGE OF ON SCENE EMERGENCY RESPONSE ACTIVITY. ANCHORAGE /ZAN/ ARTCC TELEPHONE 907-269-1103 " +
                "IS THE FAA COORDINATION FACILITY.",
            decoded,
        )
        assertTrue("within an area defined as 605726n1490709w" in tfr.searchText)
        assertTrue("operations are authorized" in tfr.searchText)
        assertTrue("emergency response" in tfr.searchText)
        assertTrue("telephone 907-269-1103" in tfr.searchText)
        assertTrue("tel 907-269-1103" in tfr.searchText)
        assertTrue("faa coordination facility" in tfr.searchText)
        assertTrue("faa cdn fac" in tfr.searchText)
        assertTrue("2612231600-2612231900" in tfr.searchText)
    }

    @Test fun onlyTheTrailingRangeAlreadyShownInEffectiveIsRemoved() {
        val range = "2612231600-2612231900"
        val tfr = Tfr().apply {
            activeTime = Instant.parse("2026-12-23T16:00:00Z").toEpochMilli()
            expireTime = Instant.parse("2026-12-23T19:00:00Z").toEpochMilli()
            text = "SEE $range FOR DETAILS.\n$range"
            prepareText()
        }
        assertEquals("SEE $range FOR DETAILS.", TfrDetailText(tfr).decoded)
        tfr.expireTime += 1.minutes.inWholeMilliseconds
        assertEquals(tfr.text, TfrDetailText(tfr).decoded)
        tfr.expireTime = Long.MAX_VALUE
        assertEquals(tfr.text, TfrDetailText(tfr).decoded)
        tfr.text = "REMAIN CLEAR. 2612231600-PERM"
        tfr.prepareText()
        assertEquals("REMAIN CLEAR.", TfrDetailText(tfr).decoded)
        tfr.activeTime = Long.MAX_VALUE
        assertEquals("REMAIN CLEAR. 2612231600-PERMANENT", TfrDetailText(tfr).decoded)
    }

    @Test fun additionalInstructionsStayInOrderAlongsideTheDecodedNotice() {
        val tfr = Tfr().apply {
            restriction = "Restriction"
            instructions.addAll(listOf("First\\nline", " ", "ACFT\\n WI 5NM", "Second", "ACFT WI 5"))
            text = "ACFT WI 5NM"
            prepareText()
        }
        (val restrictions, val original, val decoded) = TfrDetailText(tfr)
        assertEquals(listOf("Restriction", "First\nline", "Second", "ACFT WI 5"), restrictions)
        assertEquals("AIRCRAFT WITHIN 5NM", tfr.decodedText)
        assertEquals(tfr.decodedText, decoded)
        assertEquals("ACFT WI 5NM", original)
    }

    @Test fun instructionsRemainWhenTheNoticeHasNoBody() {
        val tfr = Tfr().apply {
            notamId = "6/3083"
            instructions += "ACFT MUST REMAIN CLEAR"
        }
        for (notice in listOf(null, " ", "!FDC 6/3083 FDC AIRSPACE NOTICE...")) {
            tfr.text = notice
            tfr.prepareText()
            (val restrictions, val decoded) = TfrDetailText(tfr)
            assertEquals(tfr.instructions, restrictions)
            assertNull(decoded)
        }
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
