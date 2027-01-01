package com.nadmm.airports.tfr

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class TfrParserTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val points = """"points":[[38.1,-77.1],[38.2,-77.0],[38.0,-76.9]]"""
    private val circle = """"parts":[{"op":"BASE","vertices":[{"kind":"CIRCLE","lat":38.1,"lon":-77.1,"radiusNm":1}]}]"""
    private val times = """
        "active":"2026-11-01T11:00:00Z","expires":"2027-03-14T13:00:00Z",
        "dailyStart":"2026-11-01T11:00:00Z","dailyEnd":"2027-03-14T13:00:00Z"
    """.trimIndent()

    private fun utc(iso: String) = Instant.parse(iso).toEpochMilli()

    private fun parse(fields: String): TfrList {
        val file = folder.newFile()
        file.writeText("""
            {"loaded":"2026-11-27T02:25:03.120Z","count":1,"tfrs":[
              {"notamId":"6/9862","name":"Test",$fields}
            ]}
        """.trimIndent())
        return TfrParser.parse(file)
    }

    @Test fun fingerprintIncludesPublishedAreasAndScheduleExtensions() {
        val fields = """
            "shapes":[{$points}],"areas":[{$circle}],
            "schedules":[{"areaIndex":0,"shapeIndices":[0],"dayCodes":["MON","FRI"],
              "windows":[{$times}]},{"windows":[{"active":"2027-05-10T15:00:00Z"}]}]
        """.trimIndent()
        fun fingerprint(json: String) = parse(json).entries.single().fingerprint()
        val initial = fingerprint(fields)
        assertEquals(initial, fingerprint(fields.replace("\"MON\",\"FRI\"", "\"FRI\",\"MON\"")))
        for ([from, to] in listOf(
            "MON" to "TUE", "BASE" to "SUBTR", "13:00:00" to "14:00:00",
            "15:00:00" to "16:00:00", "-77.1" to "-77.2", "radiusNm\":1" to "radiusNm\":2",
        )) {
            assertNotEquals(from, initial, fingerprint(fields.replace(from, to)))
        }
    }

    @Test fun originalResponseResolvesTheSameWeekdaysForAreaAndShape() {
        val list = parse("""
            "shapes":[{$times,$points}],
            "areas":[{"name":"Area E",$times,$circle}],
            "text":"(0400 LOCAL 03/14/27) TUE, THU, SAT 1100-1300 (0200-0400 LOCAL).",
            "futureField":true
        """)
        assertEquals(utc("2026-11-27T02:25:03.120Z"), list.fetchTime)
        val tfr = list.entries.single()
        val now = utc("2026-12-20T12:00:00Z")
        assertEquals(tfr.schedules(tfr.areas.single()), tfr.schedules(tfr.shapes.single()))
        assertEquals(TfrStatus.UPCOMING, tfr.statusAt(now))
        assertEquals(utc("2026-12-22T11:00:00Z"), tfr.timingAt(now).start)
    }

    @Test fun movingLinksBetweenAreasResetsTheSelectionWithoutChangingVisitHistory() {
        fun linked(first: Int) = parse("""
            "shapes":[{$points},{$points}],"areas":[{$circle},{$circle}],
            "schedules":[{"areaIndex":0,"shapeIndices":[$first],"windows":[{$times}]},
                {"areaIndex":1,"shapeIndices":[${1 - first}],"windows":[{$times}]}]
        """).entries.single()
        val initial = linked(0)
        val updated = linked(1)
        assertEquals(initial.publishedVersion, updated.publishedVersion)
        assertNotEquals(initial.selectionVersion, updated.selectionVersion)
        val pick = TfrPick(listOf(TfrHit(TfrRow(initial), initial.shapes))).save()
        assertNull(pick.resolve(listOf(TfrRow(updated)), utc("2026-12-22T11:00:00Z")))
    }

    @Test fun structuredDaysOverrideTextAndUseOriginalGeometryIndexes() {
        val tfr = parse("""
            "shapes":[{"points":[]},{$times,$points},{$times,$points}],
            "areas":[{},{"name":"Area E",$times,$circle}],
            "text":"DLY 1100-1300",
            "schedules":[{"areaIndex":1,"shapeIndices":[1,2],"scheduled":true,
              "dayCodes":["Tuesday","Thursday","Saturday"],"windows":[{"separate":true,$times}]}]
        """).entries.single()
        val expected = tfr.schedules(tfr.areas.single())
        assertEquals(2, tfr.shapes.size)
        assertEquals(listOf("Area B", "Area B"), tfr.shapes.map { it.areaLabel })
        assertEquals(tfr.shapes, tfr.shapesFor(tfr.areas.single()))
        assertEquals(tfr.areas, tfr.shapes.linkedAreas())
        assertTrue(tfr.shapes.all { tfr.schedules(it) == expected })
        assertEquals(expected, tfr.schedules())
        assertEquals(TfrStatus.UPCOMING, tfr.statusAt(utc("2026-12-20T12:00:00Z")))
        assertEquals(TfrStatus.ACTIVE, tfr.statusAt(utc("2026-12-22T11:00:00Z")))
    }

    @Test fun unknownOrAbsentStructuredDaysDoNotSilentlyBecomeDaily() {
        for (days in listOf("""["Holiday"]""", """["Tue","unknown"]""", "[]")) {
            val tfr = parse("""
                "shapes":[{$times,$points}],"text":"DLY 1100-1300",
                "schedules":[{"shapeIndices":[0],"dayCodes":$days,"windows":[{$times}]}]
            """).entries.single()
            assertEquals(TfrStatus.CHECK, tfr.statusAt(utc("2026-12-20T12:00:00Z")))
        }
    }

    @Test fun mayportUsesFormattedNoticeLabelsWithoutChangingPublishedNamesOrLimits() {
        val notice = parse("""
            "shapes":[{$points},{$points},{$points},{$points}],
            "areas":[{"name":"Area A",$circle},{"name":"Area B",$circle},
                {"name":"Area D","maxAltitude":{"feet":8500,"reference":"MSL"},$circle},
                {"name":"Area E","maxAltitude":{"feet":3000,"reference":"MSL"},$circle}]
        """).entries.single()
        assertEquals(listOf("Area A", "Area B", "Area C", "Area D"), notice.areas.map { it.label })
        assertEquals(notice.areas.map { it.label }, notice.shapes.map { it.areaLabel })
        assertEquals(listOf("Area A", "Area B", "Area D", "Area E"), notice.areas.map { it.name })
        assertEquals(8500, notice.areas[2].maxAltitude?.feet)
        assertEquals(3000, notice.areas[3].maxAltitude?.feet)
    }

    @Test fun mapLabelsFollowScheduleLinksEvenWhenOrderDiffersOrAnAreaIsMissing() {
        val notice = parse("""
            "areas":[{$circle},{},{$circle}],
            "shapes":[{$points},{$points},{$points}],
            "schedules":[{"areaIndex":2,"shapeIndices":[0]},
                {"areaIndex":1,"shapeIndices":[1]},{"areaIndex":0,"shapeIndices":[2]}]
        """).entries.single()
        assertEquals(listOf("Area C", null, "Area A"), notice.shapes.map { it.areaLabel })
        assertEquals(listOf(notice.shapes[2]), notice.shapesFor(notice.areas.first()))
        assertEquals(listOf(notice.shapes[0]), notice.shapesFor(notice.areas.last()))
        assertNull(notice.shapes[1].area)
    }

    @Test fun mapOmitsAmbiguousLabelsButKeepsTheOutlines() {
        val notice = parse("""
            "areas":[{$circle},{$circle}],"shapes":[{$points}]
        """).entries.single()
        assertNull(notice.shapes.single().areaLabel)
        assertTrue(TfrDetailContent(notice).mappedAreas.isEmpty())
    }

    @Test fun areaLabelsUseOriginalPositionsEvenWithMissingNamesAndInvalidGeometry() {
        val notice = parse("""
            "areas":[{$circle},{},{"name":"C5",$circle}],
            "schedules":[{"areaIndex":2,"windows":[{"active":"2026-12-22T13:00:00Z"}]}]
        """).entries.single()
        assertEquals(listOf("Area A", "Area C"), notice.areas.map { it.label })
        assertEquals(utc("2026-12-22T13:00:00Z"), notice.areas.last().windows.single().activeTime)
    }

    @Test fun singleAreaKeepsItsNameOrNumericFallback() {
        val named = parse(""""areas":[{"name":"Hazard Area1",$circle}]""").entries.single()
        assertEquals("Hazard Area1", named.areas.single().label)
        val unnamed = parse(""""areas":[{$circle}]""").entries.single()
        assertEquals("Area 1", unnamed.areas.single().label)
    }

    @Test fun affectedAreasCountDownTheirOwnWindowsEvenWhenSchedulesAreShared() {
        val first = """"active":"2026-12-23T16:00:00Z","expires":"2026-12-23T19:00:00Z""""
        val later = """"active":"2026-12-23T18:00:00Z","expires":"2026-12-23T20:00:00Z""""
        val now = utc("2026-12-23T17:00:00Z")
        val shared = parse(""""areas":[{$first,$circle},{$first,$circle}]""").entries.single()
        assertEquals(1, shared.schedules().size)
        for (area in shared.areas) {
            val schedules = shared.schedules(area)
            val before = utc("2026-12-23T15:00:00Z")
            assertEquals("Starts in 1 h", schedules.timingAt(before).countdown(before))
            assertEquals("Ends in 2 h", schedules.timingAt(now).countdown(now))
        }

        val mixed = parse(""""areas":[{$first,$circle},{$later,$circle}]""").entries.single()
        assertEquals("Ends in 3 h", mixed.countdown(now))
        assertEquals(listOf("Ends in 2 h", "Starts in 1 h"),
            mixed.areas.map { mixed.schedules(it).timingAt(now).countdown(now) })
    }

    @Test fun aLaterOvernightWindowSurvivesTheFirstExpirationEverywhere() {
        val first = """"active":"2026-12-20T10:00:00Z","expires":"2026-12-20T12:00:00Z""""
        val tfr = parse("""
            "shapes":[{$first,$points}],"areas":[{$first,$circle}],
            "schedules":[{"areaIndex":0,"shapeIndices":[0],"scheduled":true,"dayCodes":["Daily"],
              "windows":[{"separate":false,$first},
                {"dayCodes":["Monday","Friday"],"separate":true,
                 "active":"2026-12-21T20:30:00Z","expires":"2026-12-26T02:00:00Z",
                 "dailyStart":"2026-12-21T20:30:00Z","dailyEnd":"2026-12-26T02:00:00Z"}]}]
        """).entries.single()
        val shape = tfr.shapes.single()
        assertEquals(2, tfr.schedules().size)
        assertEquals(tfr.schedules(), tfr.schedules(shape))
        assertEquals(tfr.schedules(), tfr.schedules(tfr.areas.single()))
        assertEquals(TfrStatus.ACTIVE, tfr.statusAt(utc("2026-12-20T11:00:00Z")))
        val gap = utc("2026-12-20T12:00:00Z")
        assertEquals(TfrStatus.UPCOMING, tfr.statusAt(gap))
        assertEquals(utc("2026-12-21T20:30:00Z"), tfr.timingAt(gap).start)
        val row = TfrRow(tfr)
        assertTrue(TfrFootprint(row, shape).isVisibleAt(gap))
        val overnight = utc("2026-12-22T01:59:00Z")
        assertEquals(TfrStatus.ACTIVE, TfrHit(row, listOf(shape)).timingAt(overnight).status)
        assertEquals(utc("2026-12-22T02:00:00Z"), row.timingAt(overnight).end)
        assertEquals(utc("2026-12-25T20:30:00Z"), row.timingAt(utc("2026-12-22T02:00:00Z")).start)
        assertEquals(TfrStatus.EXPIRED, tfr.statusAt(utc("2026-12-26T02:00:00Z")))
    }

    @Test fun scheduleWithoutGeometryContributesToNoticeOnly() {
        val tfr = parse("""
            "shapes":[{"expires":"2026-12-20T12:00:00Z",$points}],
            "schedules":[{"windows":[{"active":"2026-12-21T00:00:00Z"}]}]
        """).entries.single()
        val now = utc("2026-12-20T13:00:00Z")
        assertEquals(TfrStatus.UPCOMING, tfr.statusAt(now))
        assertEquals(TfrStatus.EXPIRED, tfr.schedules(tfr.shapes.single()).timingAt(now).status)
    }

    @Test fun scheduleSurvivesWhenAllItsGeometryIsUnusable() {
        val tfr = parse("""
            "areas":[{}],"shapes":[{"points":[[91,0]]}],
            "schedules":[{"areaIndex":0,"shapeIndices":[0],"windows":[{"active":"2026-12-21T00:00:00Z"}]}]
        """).entries.single()
        assertTrue(tfr.shapes.isEmpty() && tfr.areas.isEmpty())
        assertEquals(1, tfr.unmappedWindows.size)
        assertEquals(TfrStatus.UPCOMING, tfr.statusAt(utc("2026-12-20T13:00:00Z")))
    }

    @Test fun aMissingDailyClockDoesNotBecomeAContinuousWindow() {
        val tfr = parse("""
            "schedules":[{"scheduled":true,"dayCodes":["Daily"],
              "windows":[{"separate":true,"active":"2026-12-01T00:00:00Z"}]}]
        """).entries.single()
        val now = utc("2026-12-20T13:00:00Z")
        assertEquals(TfrStatus.CHECK, tfr.statusAt(now))
        assertNull(tfr.countdown(now))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsScheduleThatPointsOutsideTheFeed() {
        parse(""""shapes":[{$points}],"schedules":[{"shapeIndices":[1]}]""")
    }

    @Test fun invalidNoticeTimestampIsDifferentFromAMissingStart() {
        val notice = parse(""""active":"2026-12-19T25:00:00Z"""").entries.single()
        assertEquals(TfrStatus.CHECK, notice.statusAt(0))
        assertNull(notice.countdown(0))
    }

    @Test fun invalidAreaTimestampDoesNotRollIntoTheNextMonthOrAppearActive() {
        val tfr = parse(""""shapes":[{"active":"2026-11-31T11:00:00Z",$points}]""").entries.single()
        assertNull(tfr.shapes.single().activeTime)
        assertEquals(TfrStatus.CHECK, tfr.statusAt(0))
    }

    @Test fun parsesEachShapeAsAPolygon() {
        val list = parse("""
            "shapes":[{"points":[[28.85444,-80.70528],[29.125,-80.5],[29.09912,-80.4551],[28.85444,-80.70528]]},
              {$points}]
        """)
        val shapes = list.entries.single().shapes
        assertEquals(2, shapes.size)
        assertArrayEquals(doubleArrayOf(28.85444, 29.125, 29.09912, 28.85444), shapes[0].latitudes, 0.0)
        assertArrayEquals(doubleArrayOf(-80.70528, -80.5, -80.4551, -80.70528), shapes[0].longitudes, 0.0)
        assertEquals(3, shapes[1].latitudes.size)
    }

    @Test fun skipsMalformedPointsAndShapesWithTooFewPoints() {
        val list = parse("""
            "shapes":[{"points":[[38.1,-77.1],[],[38.2],[95.0,-77.0],[38.2,-77.0],[38.0,-76.9]]},
              {"points":[[38.1,-77.1],[38.2,-77.0]]}]
        """)
        val shapes = list.entries.single().shapes
        assertEquals(1, shapes.size)
        assertArrayEquals(doubleArrayOf(38.1, 38.2, 38.0), shapes[0].latitudes, 0.0)
    }

    @Test fun tfrWithoutShapesHasNone() {
        assertTrue(parse(""""city":"Carmel"""").entries.single().shapes.isEmpty())
    }

    @Test fun parsesShapeAltitudes() {
        val shapes = parse("""
            "shapes":[{"minAltitude":{"feet":0,"reference":"AGL"},
              "maxAltitude":{"feet":18000,"reference":"MSL"},$points},
              {"minAltitude":{"feet":12,"reference":"unknown"},$points}]
        """).entries.single().shapes
        assertEquals(0, shapes[0].minAltitude!!.feet)
        assertEquals(TfrList.AltitudeType.AGL, shapes[0].minAltitude!!.type)
        assertEquals(18000, shapes[0].maxAltitude!!.feet)
        assertEquals(TfrList.AltitudeType.MSL, shapes[0].maxAltitude!!.type)
        assertNull(shapes[1].minAltitude)
        assertNull(shapes[1].maxAltitude)
    }

    @Test fun parsesShapeTimes() {
        val shape = parse("""
            "shapes":[{"active":"2026-11-24T21:45:00Z","expires":"2026-11-24T23:15:00Z",
              "dailyStart":"bad",$points}]
        """).entries.single().shapes.single()
        assertEquals(1795556700000L, shape.activeTime)
        assertEquals(1795562100000L, shape.expireTime)
        assertNull(shape.dailyStart)
        assertNull(shape.dailyEnd)
        assertTrue(shape.invalidTimes)
    }

    @Test fun parsesAreaDefinitions() {
        val tfr = parse("""
            "areas":[{"name":"Area A","minAltitude":{"feet":0,"reference":"AGL"},
              "maxAltitude":{"feet":4999,"reference":"AGL"},"active":"2026-11-24T21:45:00Z","parts":[
                {"op":"BASE","vertices":[
                  {"kind":"CIRCLE","lat":39.04861,"lon":-84.66778,"radiusNm":5,"navaid":"Falmouth",
                   "navaidType":"VOR/DME","ident":"FLM","bearing":329,"distanceNm":29.2}]},
                {"op":"SUBTR","vertices":[
                  {"kind":"POINT","lat":64.23611,"lon":-149.23361},
                  {"kind":"ARC","direction":"CCW","lat":64.28194,"lon":-149.27806,"radiusNm":3},
                  {"kind":"POINT","lat":92,"lon":-149.3}]}]},
              {"name":"Empty","parts":[{"op":"BASE","vertices":[]}]}],
            "reason":"Temporary flight restrictions for VIP Movement",
            "authority":"Title 14 CFR section 91.141",
            "facilityName":"Indianapolis Center",
            "replaced":{"notamId":"6/9446","reason":"Due to change in times"},
            "restriction":"No pilots may operate an aircraft",
            "instructions":["EXC THE FLT OPS LISTED BLW:","1. ACFT MAY NOT LOITER."]
        """).entries.single()
        assertEquals("Temporary flight restrictions for VIP Movement", tfr.reason)
        assertEquals("Title 14 CFR section 91.141", tfr.authority)
        assertEquals("Indianapolis Center", tfr.facilityName)
        assertEquals("6/9446", tfr.replacedNotamId)
        assertEquals("Due to change in times", tfr.replacedReason)
        assertEquals("No pilots may operate an aircraft", tfr.restriction)
        assertEquals(listOf("EXC THE FLT OPS LISTED BLW:", "1. ACFT MAY NOT LOITER."), tfr.instructions)

        // An area with nothing to define it is dropped
        val area = tfr.areas.single()
        assertEquals("Area A", area.name)
        assertEquals(4999, area.maxAltitude?.feet)
        assertEquals(1795556700000L, area.activeTime)
        assertNull(area.expireTime)
        assertEquals(2, area.parts.size)

        val circle = area.parts[0].vertices.single()
        assertEquals(false, area.parts[0].excluded)
        assertEquals(TfrList.TfrVertexType.CIRCLE, circle.type)
        assertEquals(5.0, circle.radius!!, 0.0)
        val fix = circle.fix!!
        assertEquals("Falmouth", fix.navaid)
        assertEquals("VOR/DME", fix.navaidType)
        assertEquals("FLM", fix.ident)
        assertEquals(329, fix.bearing)
        assertEquals(29.2, fix.distance, 0.0)

        // Cut out of the area, and the bad point is skipped
        val excluded = area.parts[1]
        assertTrue(excluded.excluded)
        assertEquals(
            listOf(TfrList.TfrVertexType.POINT, TfrList.TfrVertexType.ARC_CCW),
            excluded.vertices.map { it.type }
        )
        assertNull(excluded.vertices[0].fix)
    }
}
