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

package com.nadmm.airports.afd.chart

import android.os.Parcelable
import com.nadmm.airports.afd.AirportListDataModel
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URISyntaxException

/** VFRmap's Sectionals and Hybrid VFR are distinct layers. Its links accept zoom 1 through 12. */
@Serializable
internal enum class ChartLayer(val key: String, val title: String, val maxZoom: Int) {
    SECTIONAL("sectc", "VFR sectional", 11),
    LOW_IFR("ifrlc", "Low IFR", 11),
    HIGH_IFR("ehc", "High IFR", 10),
    HYBRID("vfrc", "Hybrid VFR", 12),
    HELICOPTER("helic", "Helicopter", 12),
    STREET("osm", "OpenStreetMap", 12),
}

internal fun AirportListDataModel.sectionalChart(): AirportChart? {
    val lat = latitude?.takeIf { it in -90.0..90.0 } ?: return null
    val lon = longitude?.takeIf { it in -180.0..180.0 } ?: return null
    return AirportChart(lat, lon)
}

@Parcelize
internal data class AirportChart(
    val latitude: Double, val longitude: Double,
    val layer: ChartLayer = ChartLayer.SECTIONAL, val zoom: Int = 10,
) : Parcelable {
    val url get() = "https://vfrmap.com/?type=${layer.key}&lat=$latitude&lon=$longitude&zoom=$zoom"

    fun withLayer(layer: ChartLayer, zoom: Int) = copy(layer = layer, zoom = zoom.coerceIn(1, layer.maxZoom))

    fun centeredOn(airport: AirportChart) = airport.withLayer(layer, zoom)

    /** The site's layer selector and pan gestures update local storage without changing the URL. */
    fun withViewport(result: String?): AirportChart {
        if (result == null) return this
        val values = try {
            Json.decodeFromString<List<String?>>(result)
        } catch (_: IllegalArgumentException) {
            return this
        }
        if (values.size != 4) return this
        val [key, level, lat, lon] = values
        val selected = ChartLayer.entries.find { it.key == key } ?: return this
        val chart = withLayer(selected, level?.toIntOrNull() ?: zoom)
        val centerLat = lat?.toDoubleOrNull()
        val centerLon = lon?.toDoubleOrNull()
        return if (centerLat != null && centerLat in -90.0..90.0 && centerLon != null && centerLon in -180.0..180.0) {
            chart.copy(latitude = centerLat, longitude = centerLon)
        } else {
            chart
        }
    }
}

internal enum class ChartLink { MAP, PAGE, BROWSER, BLOCKED }

/** Only the HTTPS provider origin may navigate in the scripted viewer. */
internal fun chartLink(url: String?): ChartLink {
    val uri = try {
        URI(url ?: return ChartLink.BLOCKED)
    } catch (_: URISyntaxException) {
        return ChartLink.BLOCKED
    }
    if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) return ChartLink.BLOCKED
    return when {
        uri.scheme.equals("http", ignoreCase = true) -> ChartLink.BROWSER
        !uri.scheme.equals("https", ignoreCase = true) -> ChartLink.BLOCKED
        !uri.host.equals("vfrmap.com", ignoreCase = true) || uri.port !in setOf(-1, 443) -> ChartLink.BROWSER
        uri.rawPath.isNullOrEmpty() || uri.rawPath == "/" -> ChartLink.MAP
        else -> ChartLink.PAGE
    }
}
