/*
 * FlightIntel for Pilots
 *
 * Copyright 2026 Nadeem Hasan <nhasan@nadmm.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.nadmm.airports.wx.pirep

import com.nadmm.airports.wx.WxSymbol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PirepHazardsTest {
    private fun report(raw: String, populate: PirepEntry.() -> Unit = {}) =
        PirepDetails(PirepEntry(rawText = raw, reportType = "PIREP").apply(populate), null, 0f)

    @Test fun oneChipPerHazardAcrossLayersAndRemarksWithoutChangingUrgency() {
        val item = report("SAW UUA /OV SAW/TB LGT-MOD CHOP/IC LGT RIME/RM LLWS +/-12KTS ON FINAL RWY 19") {
            turbulenceConditions += PirepTurbulenceCondition("CHOP", "LGT-MOD")
            turbulenceConditions += PirepTurbulenceCondition("CAT", "MOD")
            icingConditions += PirepIcingCondition("RIME", "LGT")
            icingConditions += PirepIcingCondition("MIXED", "TRC")
        }
        assertTrue(item.urgent)
        assertEquals(listOf("Turbulence", "Wind shear", "Icing"), item.hazards.map { it.label })
        assertEquals("LLWS +/-12KTS ON FINAL RWY 19", item.remarks)
        val routine = report("SAN UA /OV SAN/RM LLWS +10/-5 FINAL RUNWAY 27") {
            turbulenceConditions += PirepTurbulenceCondition(type = "LLWS")
        }
        assertFalse(routine.urgent)
        assertEquals(listOf(PirepHazard.WIND_SHEAR), routine.hazards)
    }

    @Test fun negativeAndSmoothReadingsRemainInTheCardWithoutChips() {
        val item = report("ORD UA /TB NEG/IC NEG/RM NO LLWS. NEG ICE AND TURB") {
            turbulenceConditions += PirepTurbulenceCondition("CHOP", "NEG")
            turbulenceConditions += PirepTurbulenceCondition(intensity = "SMTH")
            icingConditions += PirepIcingCondition("RIME", "NEG")
            icingConditions += PirepIcingCondition(intensity = "NEGclr")
        }
        assertTrue(item.hazards.isEmpty())
        assertEquals(4, item.layers.size)
        assertTrue(report("ABC UA /TB SMOOTH/IC NIL/RM LLWS NOT OBSERVED").hazards.isEmpty())
        assertTrue(report("ABC UA /RM POSSIBLE WIND SHEAR").hazards.isEmpty())
    }

    @Test fun positiveLayersStillCountWhenAnotherAltitudeIsClear() {
        val item = report("AAA UA /TB SMTH-LGT/IC TRC") {
            turbulenceConditions += PirepTurbulenceCondition(intensity = "NEG")
            turbulenceConditions += PirepTurbulenceCondition(intensity = "SMTH-LGT")
            icingConditions += PirepIcingCondition(intensity = "TRC")
            icingConditions += PirepIcingCondition(intensity = "NEGclr")
        }
        assertEquals(listOf(PirepHazard.TURBULENCE, PirepHazard.ICING), item.hazards)
    }

    @Test fun explicitOriginalGroupsFillGapsInTheFeed() {
        val raw = "PDX UA /OV PDX /TB MOD-OCNL /IC MOD-RIME /RM LGT CHOP. MTN WAVE"
        val item = report(raw)
        assertEquals(listOf(PirepHazard.TURBULENCE, PirepHazard.ICING, PirepHazard.MOUNTAIN_WAVE), item.hazards)
        assertEquals(raw, item.raw)
        assertEquals(listOf(PirepHazard.MOUNTAIN_WAVE), report("LSB UA /TB MTN WAVE /RM MTN WAVE") {
            turbulenceConditions += PirepTurbulenceCondition(type = "MWAVE")
        }.hazards)
    }

    @Test fun combinedWeatherCodesShowEachPhenomenonOnce() {
        val item = report("AAA UA /WX +TSGR GR FZRA") {
            WxSymbol.parseWxSymbols(wxList, "+TSGR GR FZRA")
        }
        assertEquals(listOf(PirepHazard.THUNDERSTORM, PirepHazard.HAIL, PirepHazard.FREEZING_RAIN), item.hazards)
        assertEquals(listOf(PirepHazard.VOLCANIC_ASH), report("AAA UA /WX VA/RM VOLCANIC ASH").hazards)
    }

    @Test fun multipleReportsOfTheSameHazardAndExplicitRemarksStayDistinct() {
        val item = report("AAA UA /TB LLWS AND LGT CHOP/RM THUNDERSTORM WITH HAIL. NEG ICING") {
            turbulenceConditions += PirepTurbulenceCondition(type = "LLWS")
        }
        assertEquals(listOf("Turbulence", "Wind shear", "Thunderstorm", "Hail"), item.hazards.map { it.label })
        assertTrue(report("ABC UA /RM NO HAIL. POSSIBLY LLWS. FORECAST TURB").hazards.isEmpty())
    }

    @Test fun locationAircraftRemarksAndUrgencyAloneDoNotCreateHazards() {
        val item = report("CAT UUA /OV TS/TM 0444/TP VA/RM +/- 15 KTS 100 FT AGL SHORT FINAL FOR RWY 3")
        assertTrue(item.urgent)
        assertTrue(item.hazards.isEmpty())
        assertTrue(report("ABC UA /SK OVC020 /WX FV5SM -RA /RM DURD") {
            windSpeedKnots = 45
            tempCelsius = -5f
            WxSymbol.parseWxSymbols(wxList, "-RA")
        }.hazards.isEmpty())
        for (source in listOf("AIREP", "AMDAR")) {
            val other = report("ARP EXAMPLE") {
                reportType = source
                turbulenceConditions += PirepTurbulenceCondition(intensity = "MOD")
            }
            assertEquals(source, other.type)
            assertTrue(other.hazards.isEmpty())
        }
    }
}
