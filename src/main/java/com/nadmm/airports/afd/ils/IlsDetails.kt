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

package com.nadmm.airports.afd.ils

import com.nadmm.airports.afd.AirportOverview
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

internal class IlsDetails(
    val overview: AirportOverview,
    val identifier: String?,
    category: String?,
    val course: String?,
    val localizer: Localizer?,
    val glideSlope: GlideSlope?,
    val dme: Dme?,
    val markers: List<Marker>,
    remarks: List<String>,
) : IlsState {
    // A facility class can add information to the category. Keep both when the two differ,
    // for example KJFK 04R lists CAT IIIB and facility class IIIE.
    val classification = remarks.mapNotNull(::classificationCode).distinct().singleOrNull()
    val category = category?.takeUnless { it.equals(classification?.takeWhile { c -> c == 'I' }, ignoreCase = true) }
    val remarks = if (classification == null) remarks else remarks.filterNot { classificationCode(it) == classification }
    val warnings = (listOfNotNull(localizer, glideSlope, dme) + markers).filter { it.status.alert != null }
}

// FAA Order 6750.24E, Appendix B. Only a complete classification line can move to the
// summary. FADDS also uses "CLASSIFICATON", a numeric 1 for I and optional separators.
private val classificationLine = Regex(
    """(?:ILS\s+(?:CLASSIFICATI?ON(?:\s+CODE)?|PERFORMANCE\s+CLASS)|CLASSIFICATION\s+CODE)""" +
        """(?:\s+OF)?(?:\s*:\s*|\s+)(['"]?)(I{1,3}|1)\s*/?\s*([ABCTDE])(?:\s*/?\s*([1-4]))?\1\.?""",
    RegexOption.IGNORE_CASE,
)

private fun classificationCode(remark: String): String? {
    val [_, category, point, continuity] = classificationLine.matchEntire(remark.trim())?.destructured ?: return null
    return category.uppercase().replace('1', 'I') + point.uppercase() + continuity
}

internal sealed class IlsComponent(val name: String, val status: EquipmentStatus)

internal class Localizer(
    status: EquipmentStatus, val frequency: String?, val width: String?, val backCourse: String?,
) : IlsComponent("Localizer", status)

internal class GlideSlope(
    status: EquipmentStatus, val angle: String?, val frequency: String?, val type: String?,
) : IlsComponent("Glide slope", status)

internal class Dme(status: EquipmentStatus, val channel: String?) : IlsComponent("DME", status)

internal class Marker(
    name: String, status: EquipmentStatus, val identifier: String?, val beacon: String?,
    val frequency: String?, val distance: String?,
) : IlsComponent(name, status)

internal enum class EquipmentAlert(val label: String) {
    RESTRICTED("Restricted"), VFR_ONLY("VFR only"), SHUTDOWN("Shutdown"),
}

internal class EquipmentStatus(val text: String?, date: String?) {
    val alert = when (text?.uppercase()) {
        "OPERATIONAL RESTRICTED" -> EquipmentAlert.RESTRICTED
        "OPERATIONAL VFR ONLY" -> EquipmentAlert.VFR_ONLY
        "SHUTDOWN" -> EquipmentAlert.SHUTDOWN
        else -> null
    }

    // These are calendar dates for individual components, independent of the airport data cycle.
    val effective = if (date == null || date == "01/01/1901") null else try {
        LocalDate.parse(date, sourceDate).format(displayDate)
    } catch (_: DateTimeParseException) {
        null
    }

    private companion object {
        val sourceDate: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd/uuuu", Locale.US)
            .withResolverStyle(ResolverStyle.STRICT)
        val displayDate: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.US)
    }
}

/** Preserve the ILS record's magnetic approach bearing, even for an offset localizer. */
internal fun magneticCourse(bearing: String?): String? {
    val degrees = bearing?.toDoubleOrNull()?.takeIf { it in 0.0..360.0 } ?: return null
    return "%06.2f".format(Locale.US, degrees).removeSuffix(".00") + "°\u00a0M"
}
