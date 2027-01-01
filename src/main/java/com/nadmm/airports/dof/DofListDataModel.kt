package com.nadmm.airports.dof

import android.location.Location
import com.nadmm.airports.utils.GeoUtils
import java.util.Locale

internal enum class ObstacleLighting { LIGHTED, UNLIT, UNKNOWN }

internal data class DofListDataModel(
    val obstacleType: String,
    val mslHeight: Int,
    val aglHeight: Int,
    val markingType: String,
    val lightingType: String,
    val location: String,
    val lighting: ObstacleLighting,
    val accuracy: String,
) {
    companion object {
        /**
         * An entry for [row], with how far it is and its magnetic bearing from
         * [reference], the position searched around.
         */
        fun fromRow(row: ObstacleRow, reference: Location, declination: Float): DofListDataModel {
            val results = FloatArray(2)
            Location.distanceBetween(reference.latitude, reference.longitude,
                row.latitude, row.longitude, results)
            val distance = results[0] / GeoUtils.METERS_PER_NAUTICAL_MILE
            val bearing = (results[1] + declination + 360) % 360
            return DofListDataModel(
                obstacleLabel(row.type, row.count),
                row.mslHeight,
                row.aglHeight,
                decodeMarking(row.markingCode),
                decodeLighting(row.lightingCode),
                "%.1f\u00a0NM %s · %03.0f°\u00a0M".format(
                    distance, GeoUtils.getCardinalDirection(bearing), bearing),
                lighting(row.lightingCode),
                decodeAccuracy(row.verification, row.horizontalAccuracy, row.verticalAccuracy)
            )
        }

        /**
         * How far off the position and height may be, from the FAA's accuracy
         * codes, as its Digital Obstacle File README gives them. Unverified
         * obstacles' codes aren't reliable, so they only say so.
         */
        private fun decodeAccuracy(verification: String?, horizontal: String?, vertical: String?): String {
            if (verification == "U") return "Unverified: position and height not checked by the FAA"
            val position = HORIZONTAL_ACCURACY[horizontal?.trim()]
            val height = VERTICAL_ACCURACY[vertical?.trim()]
            return listOfNotNull(
                position?.let { "Position $it" } ?: "Position accuracy unknown",
                height?.let { "Height $it" } ?: "height accuracy unknown",
            ).joinToString(" · ")
        }

        private val HORIZONTAL_ACCURACY = mapOf(
            "1" to "±20 ft", "2" to "±50 ft", "3" to "±100 ft", "4" to "±250 ft",
            "5" to "±500 ft", "6" to "±1,000 ft", "7" to "±½ NM", "8" to "±1 NM",
        )
        private val VERTICAL_ACCURACY = mapOf(
            "A" to "±3 ft", "B" to "±10 ft", "C" to "±20 ft", "D" to "±50 ft",
            "E" to "±125 ft", "F" to "±250 ft", "G" to "±500 ft", "H" to "±1,000 ft",
        )

        /** The type as it shows, such as "Utility Pole", without how many. */
        fun typeName(type: String): String = decodeObstacle(type)

        /**
         * The obstacle type, such as "TOWER", with the number of obstacles
         * when the entry stands for a group of them, such as a tower farm.
         */
        fun obstacleLabel(type: String, count: Int): String {
            val name = decodeObstacle(type)
            return if (count > 1) "$name ($count obstacles)" else name
        }

        /**
         * The obstacle type in title case, such as "Utility Pole", with the
         * FAA's abbreviated and cut-off names written out in full.
         */
        private fun decodeObstacle(type: String): String {
            val name = TYPE_NAMES[type.trim()] ?: type.replace("TWR", "TOWER")
                .replace("BLDG", "BUILDING")
            return titleCase(name)
        }

        // Words capitalized at each space or hyphen, so "T-L TOWER" stays "T-L Tower"
        private fun titleCase(text: String): String =
            text.lowercase(Locale.US).split(Regex("(?<=[ -])")).joinToString("") { word ->
                word.replaceFirstChar { it.titlecase(Locale.US) }
            }

        // Types that are abbreviated, or cut off by the field length
        private val TYPE_NAMES = mapOf(
            "VERTICAL STRUCTUR" to "VERTICAL STRUCTURE",
            "NATURAL GAS SYSTE" to "NATURAL GAS SYSTEM",
            "LGTHOUSE" to "LIGHTHOUSE",
            "GEN UTIL" to "GENERAL UTILITY",
            "ELEC SYS" to "ELECTRICAL SYSTEM",
            "CTRL TWR" to "CONTROL TOWER",
            "COOL TWR" to "COOLING TOWER",
            "AG EQUIP" to "AGRICULTURAL EQUIPMENT",
            "MET" to "METEOROLOGICAL TOWER",
        )

        private fun decodeMarking(code: String?): String {
            return when (code) {
                "P" -> "Orange/white paint marker"
                "W" -> "White paint marker"
                "M" -> "Marked"
                "F" -> "Flag marker"
                "S" -> "Spherical marker"
                "N" -> "Not marked"
                else -> "Unknown marking"
            }
        }

        fun isLighted(code: String?) = lighting(code) == ObstacleLighting.LIGHTED

        fun lighting(code: String?) = when (code) {
            "N" -> ObstacleLighting.UNLIT
            in lightingLabels -> ObstacleLighting.LIGHTED
            else -> ObstacleLighting.UNKNOWN
        }

        private val lightingLabels = mapOf(
            "R" to "Red lighting",
            "D" to "Medium-intensity white strobe and red lighting",
            "H" to "High-intensity white strobe and red lighting",
            "M" to "Medium-intensity white strobe lighting",
            "S" to "High-intensity white strobe lighting",
            "F" to "Flood lighting",
            "C" to "Dual medium catenary lighting",
            "W" to "Synchronized red lighting",
            "L" to "Lighted",
        )

        private fun decodeLighting(type: String?): String {
            return when (type) {
                "N" -> "Not lighted"
                else -> lightingLabels[type] ?: "Unknown lighting"
            }
        }
    }
}
