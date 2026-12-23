package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Altitude
import com.nadmm.airports.tfr.TfrList.AltitudeType
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrAreaPart
import com.nadmm.airports.tfr.TfrList.TfrFix
import com.nadmm.airports.tfr.TfrList.TfrVertex
import com.nadmm.airports.tfr.TfrList.TfrVertexType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TfrNoticeFormatTest {
    private val id = "4/2565"
    private val times = "2406241600-PERM"

    private fun part(n: Int, body: String, count: Int = 2) =
        "!FDC $id ZDC PART $n OF $count $body $times END PART $n OF $count"

    private fun circle(lat: Double = 47.405, lon: Double = -93.10889, fix: TfrFix? = null) = TfrArea(
        null, Altitude(0, AltitudeType.MSL), Altitude(4500, AltitudeType.AGL), null, null, null, null,
        arrayListOf(TfrAreaPart(false, arrayListOf(TfrVertex(TfrVertexType.CIRCLE, lat, lon, 2.0, fix)))),
    )

    @Test fun wrappedCircleBeforeAnInstructionKeepsLaterCoordinatesAndContact() {
        val tfr = Tfr().apply {
            areas += circle()
            text = "ZMP MN..AIRSPACE KEEWATIN, MN..TEMPORARY FLIGHT RESTRICTIONS. " +
                "PURSUANT TO 14 CFR SECTION 91.137(A)(1) MINE BLASTING WI AN AREA DEFINED AS " +
                "2NM RADIUS OF 472418N0930632W (HIB289017.6) SFC-4500FT AGL.\n" +
                "ONLY RELIEF\nACFT OPS. SEE 472419N0930632W. FAA CDN\nFAC."
            instructions += "ONLY RELIEF ACFT OPS"
            prepareText()
        }
        assertEquals(
            "MINE BLASTING\n\nONLY RELIEF\nAIRCRAFT OPERATIONS. SEE 472419N0930632W. FAA COORDINATION FACILITY.",
            TfrDetailText(tfr).decoded,
        )
    }

    @Test fun areaRemovalRequiresAnInstructionImmediatelyAfterTheCoordinates() {
        val area = "WITHIN AN AREA DEFINED AS 2NM RADIUS OF 472418N0930632W SURFACE-4500FT. "
        val notice = "KEEP WARNING. ${area}${area}CONTACT ATC."
        val tfr = Tfr().apply { instructions += "CONTACT ATC" }
        assertEquals(notice, notice.operatingRestrictions(tfr))
        tfr.areas += circle()
        assertEquals(notice, notice.operatingRestrictions(tfr))
        tfr.areas += circle()
        assertEquals("KEEP WARNING.\n\nCONTACT ATC.", notice.operatingRestrictions(tfr))
        val extra = notice.replace("CONTACT ATC.", "REMAIN CLEAR. CONTACT ATC.")
        assertEquals(extra, extra.operatingRestrictions(tfr))
        val attached = notice.replace("4500FT.", "4500FT REMAIN CLEAR.")
        assertEquals(attached, attached.operatingRestrictions(tfr))
    }

    @Test fun circleWithoutSeparateInstructionsKeepsTheRuleAfterTheAltitude() {
        val tfr = Tfr().apply { areas += circle() }
        val area = "WITHIN AN AREA DEFINED AS 2NM RADIUS OF 472418N930632W (HIB289017.6) " +
            "SURFACE-4500FT ABOVE GROUND LEVEL"
        val rule = "ONLY RELIEF AIRCRAFT MAY ENTER. CONTACT ATC."
        for (separator in listOf(" ", ".\n")) {
            assertEquals(rule, "$area$separator$rule".operatingRestrictions(tfr))
        }
        for (other in listOf(area.replace("4500", "4600"), area.replace("2NM", "3NM"),
            area.replace("930632W", "930633W"))) {
            assertEquals("$other $rule", "$other $rule".operatingRestrictions(tfr))
        }
    }

    @Test fun namedFixReplacesOnlyItsMatchingPositionInASpeedRestriction() {
        val tfr = Tfr().apply { areas += circle(38.85944, -77.03639, TfrFix("Washington", "VOR/DME", "DCA", 112, 0.0)) }
        val text = "WITHIN 30NM OF 385134N0770211W OR THE WASHINGTON DCA VOR/DME MAINTAIN 180 KNOTS OR LESS."
        assertEquals(text.replace("385134N0770211W OR ", ""), text.operatingRestrictions(tfr))
        val other = text.replace("DCA", "ABC")
        assertEquals(other, other.operatingRestrictions(tfr))
    }

    @Test fun radialAndDistanceMustMatchBeforeOmittingASlashSeparatedCoordinate() {
        val tfr = Tfr().apply {
            areas += circle(32.88917, -96.80972, TfrFix("Cowboy", "VOR/DME", "CVE", 85, 4.8))
        }
        val text = "WITHIN A 1 NMR OF 325321N/0964835W OR THE CVE085004.8 UP TO 1500 FEET."
        assertEquals("WITHIN A 1 NMR OF THE CVE085004.8 UP TO 1500 FEET.", text.operatingRestrictions(tfr))
        val other = text.replace("004.8", "005.8")
        assertEquals(other, other.operatingRestrictions(tfr))
    }

    @Test fun aPeriodAfterPointOfOriginDoesNotSeparateTheAltitudeFromTheBoundary() {
        val tfr = Tfr().apply {
            val points = arrayListOf(
                TfrVertex(TfrVertexType.POINT, 13.64167, 145.13528),
                TfrVertex(TfrVertexType.POINT, 13.47667, 144.74722),
                TfrVertex(TfrVertexType.POINT, 13.51194, 144.63722),
            )
            areas += TfrArea(null, null, null, null, null, null, null, arrayListOf(TfrAreaPart(false, points)))
            instructions += "EXCEPT AS SPECIFIED BELOW"
        }
        val rule = "EXCEPT AS SPECIFIED BELOW. CONTACT ATC."
        val text = "WITHIN AN AREA DEFINED AS 133830N1450807E TO 132836N1444450E TO 133043N1443814E " +
            "TO THE POINT OF ORIGIN.\n2600FT MEAN SEA LEVEL-FL200 EFFECTIVE IMMEDIATELY UNTIL FURTHER NOTICE. $rule"
        assertEquals(rule, text.operatingRestrictions(tfr))
    }

    @Test fun wrappedMultipartSubjectDoesNotInterruptOrDuplicateInstructions() {
        for (suffix in listOf("", " FLIGHT")) {
            val heading = "TX..AIRSPACE BROWNSVILLE,\n TX..TEMPORARY$suffix\n"
            val tfr = Tfr().apply {
                notamId = id
                text = part(1, heading + "FLIGHT LIMITS. ALL ACFT MUST") + "\n" + part(2, heading + "REMAIN CLEAR.")
                instructions += "ALL ACFT MUST REMAIN CLEAR."
                prepareText()
            }
            (val decoded, val restrictions) = TfrDetailText(tfr)
            assertTrue(restrictions.isEmpty())
            assertTrue(requireNotNull(decoded).contains("ALL AIRCRAFT MUST REMAIN CLEAR."))
        }
    }

    @Test fun joinsMidSentenceBeforeDecodingAndKeepsTheOriginal() {
        val title = "SECURITY INSTRUCTIONS, TEST AREA."
        val first = part(1, "$title ALL ACFT MUST")
        val second = part(2, "$title REMAIN CLEAR. SEE !FDC 4/0123.")
        val tfr = Tfr().apply {
            notamId = id
            text = "$first\\n$second"
            instructions += "ALL ACFT MUST REMAIN CLEAR."
            prepareText()
        }
        (val original, val decoded, val restrictions) = TfrDetailText(tfr)
        assertTrue(restrictions.isEmpty())
        assertEquals("$first\n$second", original)
        assertEquals(
            "ZDC $title ALL AIRCRAFT MUST REMAIN CLEAR. SEE !FDC 4/0123. 2406241600-PERMANENT",
            decoded,
        )
    }

    @Test fun instructionRepeatingTheEntireTransmissionDoesNotDuplicateTheNotice() {
        val first = part(1, "ALL ACFT MUST")
        val second = part(2, "REMAIN CLEAR.")
        val tfr = Tfr().apply {
            notamId = id
            text = "$first\n$second"
            instructions += "$first $second".replace("!FDC", "FDC")
            prepareText()
        }
        (val restrictions, val decoded) = TfrDetailText(tfr)
        assertTrue(restrictions.isEmpty())
        assertEquals("ZDC ALL AIRCRAFT MUST REMAIN CLEAR. 2406241600-PERMANENT", decoded)
    }

    @Test fun aTenPartNoticeKeepsAllWordsAndOneCopyOfTheTimeRange() {
        val range = "2604161700-2804161659"
        val bodies = (1..10).map { "CLAUSE $it." }
        val raw = bodies.mapIndexed { index, body -> part(index + 1, body, 10) }
            .joinToString(" \r\n").replace(times, range)
        assertEquals("!FDC $id ZDC ${bodies.joinToString(" ")} $range", raw.joinTfrParts(id))
    }

    @Test fun repeatedOrdinaryWordsAreNotAHeading() {
        for (prefix in listOf("", "SECURITY INSTRUCTIONS, TEST AREA. ")) {
            val first = "${prefix}DO NOT ENTER THE NORTH AREA."
            val second = "${prefix}DO NOT ENTER THE SOUTH AREA."
            val raw = "${part(1, first)} ${part(2, second)}"
            assertEquals("!FDC $id ZDC $first $second $times", raw.joinTfrParts(id))
        }
    }

    @Test fun incompleteConflictingAndUnrelatedPartsStayIntact() {
        val first = part(1, "FIRST")
        val second = part(2, "SECOND")
        for (raw in listOf(
            first, second, "$first $first", "$second $first", "$first $second EXTRA",
            "$first ${second.replace(id, "4/1111")}", "$first ${second.replace("ZDC", "ZFW")}",
            "$first ${second.replace("2 OF 2", "2 OF 3")}", "$first ${second.replace("END PART 2", "END PART 1")}",
            "$first ${second.replace(times, "2406241601-PERM")}", "$first ${second.substringBefore("END PART")}",
            "${part(1, "FIRST", 3)} ${part(3, "LAST", 3)}",
        )) assertEquals(raw, raw.joinTfrParts(id))
        assertEquals("$first $second", "$first $second".joinTfrParts("4/1111"))
        assertEquals("$first $second", "$first $second".joinTfrParts(null))
    }

    @Test fun incompleteTransmissionKeepsItsOpeningPartLabelInTheDecodedView() {
        val tfr = Tfr().apply {
            notamId = id
            text = part(1, "AIRSPACE NOTICE...ALL ACFT")
            prepareText()
        }
        val decoded = requireNotNull(TfrDetailText(tfr).decoded)
        assertTrue(decoded.contains("PART 1 OF 2 AIRSPACE NOTICE...ALL AIRCRAFT"))
        assertTrue(decoded.endsWith("END PART 1 OF 2"))
    }

    @Test fun separatesHeadingsAndNestedListsKeepingThePublishedLabels() {
        val text = "INTRO. SECTION II. REQUIREMENTS: A. FIRST: (1) NORTH, (2) SOUTH; OR (3) EAST. " +
            "B. SECOND: 1) VFR 2) IFR. C.LAST. SECTION III. RESOURCES: CONTACT ATC."
        val paragraphs = text.tfrParagraphs()
        assertEquals(listOf("SECTION II. REQUIREMENTS:", "SECTION III. RESOURCES:"),
            paragraphs.filter { it.heading }.map { it.text })
        assertEquals(listOf("A.", "(1)", "(2)", "(3)", "B.", "1)", "2)", "C."), paragraphs.mapNotNull { it.marker })
        assertEquals(TfrParagraph("SOUTH; OR", "(2)"), paragraphs[4])
        assertEquals(TfrParagraph("LAST.", "C."), paragraphs[9])
        assertEquals(TfrParagraph("CONTACT ATC."), paragraphs.last())
    }

    @Test fun regulatoryReferencesAndPhoneNumbersAreNotListItems() {
        val text = "A. FOLLOW SECTION V, B. BELOW. B. FOLLOW SECTION 93.339 (C) AND PART 73. " +
            "1. CALL (202) 555-0100. 2. USE 123.45. (A) DAY (B) NIGHT."
        val paragraphs = text.tfrParagraphs()
        assertEquals(listOf("A.", "B.", "1.", "2.", "(A)", "(B)"), paragraphs.mapNotNull { it.marker })
        assertTrue(paragraphs.first().text.contains("SECTION V, B. BELOW."))
        assertTrue(paragraphs[1].text.contains("SECTION 93.339 (C) AND PART 73."))
        assertEquals("CALL (202) 555-0100.", paragraphs[2].text)
        assertEquals("USE 123.45.", paragraphs[3].text)
    }

    @Test fun handlesMissingSpacesWithoutSplittingAbbreviationsOrFrequencies() {
        val text = "A. CONTACT THE U.S. OFFICE AT (202) 555-0123.B. USE 121.1. C.OTHER."
        assertEquals(
            listOf(
                TfrParagraph("CONTACT THE U.S. OFFICE AT (202) 555-0123.", "A."),
                TfrParagraph("USE 121.1.", "B."),
                TfrParagraph("OTHER.", "C."),
            ),
            text.tfrParagraphs(),
        )
    }

    @Test fun longProseBreaksAtSentenceBoundariesAndKeepsReferencesIntact() {
        val first = "REFER TO ".repeat(12) + "THE U.S. BORDER UNDER 14 C.F.R. SECTION 99.7 AND THE WEBSITE HTTPS://EXAMPLE.COM."
        val next = "THE FOLLOWING REQUIREMENTS APPLY TO ALL OPERATORS."
        assertEquals(listOf(TfrParagraph(first), TfrParagraph(next)), "$first $next".tfrParagraphs())
        assertEquals(listOf(TfrParagraph("ONE. TWO.")), "ONE. TWO.".tfrParagraphs())
    }

    @Test fun formattingPreservesEveryCharacterExceptWhitespace() {
        val text = "SECTION I. TEST: 1. (A) FIRST. (B) SECOND. 2. (1) DAY. (2). NIGHT. (3). OTHER."
        val paragraphs = text.tfrParagraphs()
        assertEquals(TfrParagraph("FIRST.", "1. (A)"), paragraphs[1])
        assertTrue(paragraphs.all { it.text.isNotBlank() })
        val result = paragraphs.joinToString("") { it.marker.orEmpty() + it.text }
        assertEquals(text.filterNot(Char::isWhitespace), result.filterNot(Char::isWhitespace))
    }
}
