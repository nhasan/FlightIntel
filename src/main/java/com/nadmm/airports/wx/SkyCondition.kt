/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2025 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.wx

import android.os.Parcelable
import com.nadmm.airports.R
import com.nadmm.airports.utils.FormatUtils.formatFeetAgl
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable

@Parcelize
@Serializable
class SkyCondition(
    val skyCover: String,
    val cloudBaseAGL: Int,
    val drawable: Int,
    val description: String,
    val cloudType: String? = null,
) : Parcelable {

    override fun toString() = buildString {
        append(description)
        if (cloudBaseAGL > 0) append(" at ").append(formatFeetAgl(cloudBaseAGL.toFloat()))
        if (!cloudType.isNullOrBlank()) append(" ($cloudType)")
    }

    companion object {

        fun of(skyCover: String, cloudBaseAGL: Int = 0, cloudType: String? = null): SkyCondition {
            return when (skyCover) {
                "CLR" -> SkyCondition(skyCover, 0, R.drawable.clr, "Clear below 12,000 ft AGL")
                "SKC" -> SkyCondition(skyCover, 0, R.drawable.skc, "Sky clear")
                "FEW" -> SkyCondition(skyCover, cloudBaseAGL, R.drawable.few, "Few clouds", cloudType)
                "SCT" -> SkyCondition(skyCover, cloudBaseAGL, R.drawable.sct, "Scattered clouds", cloudType)
                "BKN" -> SkyCondition(skyCover, cloudBaseAGL, R.drawable.bkn, "Broken clouds", cloudType)
                "OVC" -> SkyCondition(skyCover, cloudBaseAGL, R.drawable.ovc, "Overcast clouds", cloudType)
                "OVX" -> SkyCondition(skyCover, 0, R.drawable.ovx, "Indefinite ceiling")
                "NSC" -> SkyCondition(skyCover, cloudBaseAGL, R.drawable.skm, "No significant clouds")
                else -> SkyCondition(skyCover, 0, R.drawable.skm, "Clouds")
            }
        }
    }
}
