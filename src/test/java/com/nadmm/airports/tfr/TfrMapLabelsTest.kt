package com.nadmm.airports.tfr

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.tfr.TfrList.Altitude
import com.nadmm.airports.tfr.TfrList.AltitudeType.AGL
import com.nadmm.airports.tfr.TfrList.AltitudeType.MSL
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.ui.map.mapViewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class TfrMapLabelsTest {
    private val lat0 = 38.85
    private val lon0 = -77.04

    // Measured at the default landscape zoom with 115% text.
    private val landscape = Rect(31.5f, 31.5f, 2250.5f, 491.5f)
    private val title = Rect(31.5f, 31.5f, 747.5f, 234.5f)

    private fun area(x: Int, y: Int, width: Int, height: Int = 101) =
        Rect(Offset(x - width / 2f, y - height / 2f), Size(width.toFloat(), height.toFloat()))

    @Test
    fun enlargedLabelsAtTheMapEdgeClearTheScaleAndZoomControls() {
        val map = WindowInsets(bottom = 63).mapViewport(
            IntSize(1080, 2114), Density(2.625f, fontScale = 2f), LayoutDirection.Ltr, popup = false,
        )
        val desired = area(940, 1970, 440, 180)
        val halo = 3 * map.pixelsPerDp
        val margin = 12 * map.pixelsPerDp
        val available = Rect(margin, margin, map.safe.right - margin, map.labels.bottom - halo)
        val placed = TfrMapLabels.layout(
            listOf(desired), map.safe, available, null, map.buttons.inflate(halo), halo, margin,
        ).single()
        assertEquals(desired.size, placed.size)
        assertEquals(placed, placed.intersect(available))
        assertFalse(placed.overlaps(map.buttons))
        assertTrue(placed.bottom < map.scale.top)
    }

    @Test
    fun mayportLandscapeKeepsBothSidesInGeographicOrder() {
        val areas = listOf(
            area(1185, 246, 332), area(1117, 294, 289),
            area(1072, 353, 312), area(1087, 319, 312),
        )
        val boxes = requireNotNull(TfrMapLabels.sideLabels(areas, title.copy(right = 572.5f), landscape, 31.5f))
        val [b, a, c, d] = boxes
        assertTrue(b.bottom < a.top && d.bottom < c.top)
        for (i in areas.indices) {
            val route = TfrMapLabels.leaderBounds(areas[i].center, boxes[i], 8f)
            assertTrue(boxes.indices.none { it != i && boxes[it].overlaps(route) })
        }
        val longerTitle = requireNotNull(TfrMapLabels.sideLabels(areas, title, landscape, 31.5f))
        assertTrue(longerTitle.all { !it.overlaps(title) })
    }

    @Test
    fun clearLandscapeFitsSharedScheduleAndKeepsAnchorsBetweenColumns() {
        val areas = listOf(
            area(1150, 274, 222), area(1112, 226, 320),
            area(1168, 213, 716, 305), area(1118, 381, 320),
        )
        val boxes = requireNotNull(TfrMapLabels.sideLabels(areas, title, landscape, 31.5f))
        for ([i, box] in boxes.withIndex()) {
            assertEquals(areas[i].size, box.size)
            assertTrue(box.intersect(landscape) == box)
            assertFalse(box.overlaps(title))
            assertTrue(boxes.indices.none { it != i && boxes[it].overlaps(box) })
            assertTrue(box.right < 1112 || box.left > 1168)
        }
        assertNull(TfrMapLabels.sideLabels(areas, title, landscape.copy(bottom = 350f), 31.5f))
    }

    @Test
    fun landscapeColumnsFitAboveTheButtonRowOrFallBackToIndividualPlacement() {
        val available = Rect(12f, 12f, 788f, 262f)
        val buttons = Rect(588f, 214f, 788f, 262f)
        val areas = listOf(area(415, 208, 180, 66), area(458, 199, 190, 80))
        val boxes = requireNotNull(TfrMapLabels.sideLabels(areas, null, available, 12f, buttons))
        assertTrue(boxes[1].bottom <= buttons.top - 12f)
        for ([index, box] in boxes.withIndex()) {
            assertFalse(box.overlaps(buttons))
            assertFalse(TfrMapLabels.leaderBounds(areas[index].center, box, 3f).overlaps(buttons))
        }
        val tall = buttons.copy(top = 75f)
        assertNull(TfrMapLabels.sideLabels(areas, null, available, 12f, tall))
        val desired = area(550, 199, 190, 80)
        assertTrue(desired.overlaps(tall))
        val placed = TfrMapLabels.placeLabel(desired, listOf(tall), available, 3f)
        assertFalse(placed.overlaps(tall))
        assertFalse(TfrMapLabels.leaderBounds(desired.center, placed, 3f).overlaps(tall))
    }

    @Test
    fun shortLandscapeKeepsAStackedScheduleAboveTheScaleWithLargeText() {
        val viewport = Rect(141f, 0f, 2424f, 464f)
        val available = Rect(173f, 32f, 2392f, 362f)
        val title = Rect(165f, 24f, 804f, 277f)
        val buttons = Rect(1859f, 232f, 2400f, 374f)
        val labels = listOf(area(1160, 231, 368, 118), area(1212, 262, 310, 118), area(1260, 303, 680, 291))
        val boxes = TfrMapLabels.layout(labels, viewport, available, title, buttons, 8f, 32f)
        for ([i, box] in boxes.withIndex()) {
            assertEquals(labels[i].size, box.size)
            assertEquals(box, box.intersect(available))
            assertFalse(box.overlaps(title) || box.overlaps(buttons))
            assertTrue(boxes.indices.none { j -> i != j && box.overlaps(boxes[j]) })
        }
    }

    @Test
    fun columnsMoveInwardWhenTheirFullHeightIsNeededBesideTheTitleAndControls() {
        val viewport = Rect(141f, 0f, 2424f, 464f)
        val available = Rect(173f, 32f, 2392f, 362f)
        val title = Rect(165f, 24f, 804f, 277f)
        val buttons = Rect(1859f, 232f, 2400f, 374f)
        val labels = listOf(area(1167, 226, 361, 116), area(1212, 262, 334, 116), area(1260, 303, 625, 287))
        val boxes = TfrMapLabels.layout(labels, viewport, available, title, buttons, 8f, 32f)
        val [outer, inner, shared] = boxes
        assertTrue(outer.bottom + 32f <= inner.top)
        assertTrue(inner.right + 32f <= shared.left)
        for ([i, box] in boxes.withIndex()) {
            assertEquals(box, box.intersect(available))
            val route = TfrMapLabels.leaderBounds(labels[i].center, box, 8f)
            assertFalse(box.overlaps(title) || box.overlaps(buttons))
            assertTrue(boxes.indices.none { j -> i != j && route.overlaps(boxes[j]) })
        }
    }

    @Test
    fun skipColumnsForSeparatedOrPannedAreas() {
        val left = area(200, 300, 100)
        val right = area(900, 300, 100)
        val outside = area(-10, 300, 400)
        assertNull(TfrMapLabels.sideLabels(listOf(left, right), title, landscape, 31.5f))
        assertNull(TfrMapLabels.sideLabels(listOf(left, outside), title, landscape, 31.5f))
    }

    @Test
    fun mayportAtDefaultZoomKeepsAreaDLeaderClearOfAreaC() {
        // Pixel 10, measured relative to the top of the map. A and C crowd D from both sides.
        val a = Rect(327f, 884f, 625f, 986f)
        val b = Rect(485f, 760f, 823f, 862f)
        val c = Rect(200f, 1044f, 516f, 1146f)
        val d = Rect(236f, 949f, 552f, 1051f)
        val occupied = listOf(b, a, c)
        val placed = TfrMapLabels.placeLabel(d, occupied, Rect(0f, 0f, 1080f, 1860f), 8f)
        val leader = TfrMapLabels.leaderBounds(d.center, placed, 8f)
        assertTrue(placed.left >= 0 && placed.right <= 1080 && placed.top >= 0 && placed.bottom <= 1860)
        assertTrue(occupied.none { it.overlaps(placed) || it.overlaps(leader) })
        assertTrue(placed.right < a.left)
    }

    @Test
    fun narrowMarginsAllowMovingToTheOppositeSide() {
        val above = Rect(240f, 120f, 520f, 220f)
        val below = Rect(160f, 270f, 450f, 370f)
        val desired = Rect(200f, 195f, 480f, 295f)
        val occupied = listOf(above, below)
        val placed = TfrMapLabels.placeLabel(desired, occupied, Rect(0f, 0f, 900f, 600f), 8f)
        val line = TfrMapLabels.leaderBounds(desired.center, placed, 8f)
        assertTrue(placed.left > desired.center.x && placed.right <= 900)
        assertTrue(occupied.none { it.overlaps(placed) || it.overlaps(line) })
    }

    @Test
    fun laterLabelsStayClearOfExistingLeaderLines() {
        val line = Rect(340f, 237f, 470f, 253f)
        val later = Rect(360f, 220f, 430f, 300f)
        val shifted = TfrMapLabels.placeLabel(later, listOf(line), Rect(0f, 0f, 900f, 600f), 8f)
        assertFalse(shifted.overlaps(line))
    }

    @Test
    fun unobstructedLabelStaysOnItsArea() {
        val desired = Rect(70f, 60f, 190f, 100f)
        val title = Rect(0f, 0f, 260f, 40f)
        assertEquals(desired, TfrMapLabels.placeLabel(desired, listOf(title), Rect(0f, 0f, 260f, 400f), 4f))
    }

    @Test
    fun labelsAvoidSideCutoutsAndTheBottomBarWithoutDraggingRemoteLabelsIntoView() {
        val safe = Rect(100f, 8f, 850f, 525f)
        val nearEdge = Rect(60f, 455f, 220f, 555f)
        val placed = TfrMapLabels.placeLabel(nearEdge, emptyList(), safe, 8f)
        assertEquals(Rect(100f, 425f, 260f, 525f), placed)
        val viewport = Rect(88f, 0f, 862f, 564f)
        val nearScale = Rect(600f, 516f, 760f, 588f)
        val aboveScale = TfrMapLabels.placeLabel(nearScale, emptyList(), safe, 8f, viewport)
        assertEquals(Rect(600f, 453f, 760f, 525f), aboveScale)
        val away = Rect(-200f, 10f, -40f, 110f)
        assertEquals(away, TfrMapLabels.placeLabel(away, emptyList(), safe, 8f))
    }

    /** A circle in degrees of latitude, like the FAA's 72-point circles. */
    private fun circle(
        radius: Double, min: Altitude? = null, max: Altitude? = null,
        lat: Double = lat0, lon: Double = lon0
    ): TfrShape {
        val scale = cos(lat * PI / 180)
        val angles = (0 until 72).map { it * 2 * PI / 72 }
        return TfrShape(
            angles.map { lat + radius * sin(it) }.toDoubleArray(),
            angles.map { lon + radius * cos(it) / scale }.toDoubleArray(),
            min, max
        )
    }

    /** Distance from the circles' center in degrees of latitude. */
    private fun radiusOf(label: TfrMapLabels.Label) = hypot(
        label.latitude - lat0, (label.longitude - lon0) * cos(lat0 * PI / 180)
    )

    @Test
    fun labelsConcentricCirclesInTheirOwnRing() {
        val inner = circle(0.25, Altitude(0, AGL), Altitude(17999, MSL))
        val outer = circle(0.5, Altitude(2400, MSL), Altitude(18000, MSL))
        val labels = TfrMapLabels.place(listOf(inner, outer))
        assertEquals(2, labels.size)

        val outerLabel = labels.single { it.shapes.single() === outer }
        val innerLabel = labels.single { it.shapes.single() === inner }
        // Midway across the ring, not over the inner circle
        assertEquals(0.375, radiusOf(outerLabel), 0.03)
        assertEquals(0.0, radiusOf(innerLabel), 0.03)
    }

    @Test
    fun areasWithTheSameOutlineShareALabel() {
        val low = circle(0.3, Altitude(0, AGL), Altitude(2400, MSL))
        val high = circle(0.3, Altitude(2400, MSL), Altitude(18000, MSL))
        val label = TfrMapLabels.place(listOf(low, high)).single()
        assertEquals(setOf(low, high), label.shapes.toSet())
        assertEquals(0.0, radiusOf(label), 0.03)
    }

    @Test
    fun sharedOutlineKeepsEachAreaWithItsOwnTimesEvenAtTheSameAltitude() {
        val outline = circle(0.1)
        fun area(name: String, start: Long) = TfrShape(
            outline.latitudes, outline.longitudes, Altitude(0, AGL), Altitude(4999, AGL),
            activeTime = start, area = TfrArea(name, null, null, start, null, null, null, arrayListOf()),
        )
        val first = area("Area A", 1000)
        val last = area("Area C", 3000)
        val label = TfrMapLabels.place(listOf(last, first)).single()
        val sections = label.sections(label.shapes.associateWith { TfrStatus.UPCOMING }) {
            listOf(if (it === first) "First window" else "Last window")
        }
        assertEquals(listOf(
            TfrMapLabels.Section("Area A", listOf("SFC–4,999 ft AGL", "First window")),
            TfrMapLabels.Section("Area C", listOf("SFC–4,999 ft AGL", "Last window")),
        ), sections)
    }

    @Test
    fun sharedOutlineKeepsMixedStatusesAndHighestLimitsFirst() {
        val low = circle(0.3, Altitude(0, AGL), Altitude(2400, MSL))
        val high = circle(0.3, Altitude(2400, MSL), Altitude(18000, MSL))
        val label = TfrMapLabels.place(listOf(low, high)).single()
        val sections = label.sections(mapOf(low to TfrStatus.ACTIVE, high to TfrStatus.EXPIRED)) { emptyList() }
        assertEquals(listOf("Expired · 2,400 ft MSL–FL180", "Active · SFC–2,400 ft MSL"),
            sections.map { it.lines.single() })
    }

    @Test
    fun separateAreasGetSeparateLabels() {
        val labels = TfrMapLabels.place(
            listOf(circle(0.1), circle(0.2, lon = lon0 + 2))
        )
        assertEquals(2, labels.size)
        assertEquals(1, labels.count { it.longitude > lon0 + 1 })
    }

    @Test
    fun formatsAltitudeRanges() {
        fun range(min: Altitude?, max: Altitude?) =
            TfrMapLabels.formatAltitudeRange(TfrShape(DoubleArray(0), DoubleArray(0), min, max))

        assertEquals("SFC–17,999 ft MSL", range(Altitude(0, AGL), Altitude(17999, MSL)))
        assertEquals("2,100–2,600 ft MSL", range(Altitude(2100, MSL), Altitude(2600, MSL)))
        assertEquals("1,500 ft AGL–FL430", range(Altitude(1500, AGL), Altitude(43000, MSL)))
        assertEquals("FL320–UNL", range(Altitude(32000, MSL), Altitude(99999, MSL)))
        assertEquals("Up to 4,999 ft AGL", range(null, Altitude(4999, AGL)))
        assertNull(range(null, null))
    }

    @Test
    fun enclosesOnlySmallerAreasInside() {
        val inner = circle(0.25)
        val outer = circle(0.5)
        val apart = circle(0.1, lon = lon0 + 2)
        assertTrue(TfrMapLabels.encloses(outer, inner))
        assertFalse(TfrMapLabels.encloses(inner, outer))
        assertFalse(TfrMapLabels.encloses(outer, apart))
        assertFalse(TfrMapLabels.encloses(outer, outer))
    }

    @Test
    fun areaHasOwnDatesOnlyWhenTheyDifferFromTheTfr() {
        val tfr = TfrList.Tfr().apply {
            activeTime = 1000
            expireTime = 5000
        }
        fun shape(active: Long?, expire: Long?, dailyStart: Long? = null, dailyEnd: Long? = null) =
            TfrShape(DoubleArray(0), DoubleArray(0), null, null, active, expire, dailyStart, dailyEnd)
        assertFalse(TfrMapLabels.hasOwnDates(shape(null, null), tfr))
        assertFalse(TfrMapLabels.hasOwnDates(shape(1000, 5000), tfr))
        assertTrue(TfrMapLabels.hasOwnDates(shape(1000, 2000), tfr))
        // A daily window alone does not make the dates differ
        assertFalse(TfrMapLabels.hasOwnDates(shape(1000, 5000, 1000, 2000), tfr))
    }
}
