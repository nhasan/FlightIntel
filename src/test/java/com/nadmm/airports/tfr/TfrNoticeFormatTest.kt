package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TfrNoticeFormatTest {
    private val id = "4/2565"
    private val times = "2406241600-PERM"

    private fun part(n: Int, body: String, count: Int = 2) =
        "!FDC $id ZDC PART $n OF $count $body $times END PART $n OF $count"

    @Test fun joinsMidSentenceBeforeDecodingAndKeepsTheOriginal() {
        val title = "SECURITY INSTRUCTIONS, TEST AREA."
        val first = part(1, "$title ALL ACFT MUST")
        val second = part(2, "$title REMAIN CLEAR. SEE !FDC 4/0123.")
        val tfr = Tfr().apply {
            notamId = id
            text = "$first\\n$second"
            prepareText()
        }
        (val original, val decoded) = TfrDetailText(tfr)
        assertEquals("$first\n$second", original)
        assertEquals(
            "ZDC $title ALL AIRCRAFT MUST REMAIN CLEAR. SEE !FDC 4/0123. 2406241600-PERMANENT",
            decoded,
        )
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
