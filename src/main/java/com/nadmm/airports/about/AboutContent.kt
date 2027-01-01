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

package com.nadmm.airports.about

internal data class Paragraph(val title: String?, val text: String)

internal data class DataSource(val name: String, val attribution: String, val url: String)

/** The same notices are available offline at first launch and later from About. */
internal object AboutContent {
    const val AUTHOR = "Nadeem Hasan"
    const val EMAIL = "nhasan@nadmm.com"
    const val GUIDE = "https://nhasan.github.io/FlightIntel/"
    const val SOURCE = "https://github.com/nhasan/FlightIntel"
    const val ISSUES = "$SOURCE/issues"
    const val LICENSE = "https://www.gnu.org/licenses/"
    const val INDEPENDENCE = "FlightIntel is not affiliated with the FAA or any other government agency."
    private const val CC_BY = "CC\u00a0BY\u00a04.0"

    val disclaimer = listOf(
        Paragraph(
            "Preflight information",
            "FlightIntel is an informational aid for pilots and aircrews, for flight planning and familiarization. " +
                "Use it alongside the official sources needed to meet 14 CFR 91.103, never as your only source of " +
                "preflight information.",
        ),
        Paragraph(
            "Data accuracy and availability",
            "The app and its data are provided \"as is\", without warranty of any kind, express or implied. " +
                "Data may be incomplete, out of date or wrong. Make sure the data installed on your device is " +
                "current. Data updates may stop at any time without notice.",
        ),
        Paragraph(
            "TFRs, NOTAMs and weather",
            "TFRs, NOTAMs and weather shown in the app may not be complete or current. Check them with official " +
                "sources, such as Flight Service (1-800-WX-BRIEF or 1800wxbrief.com), before every flight.",
        ),
        Paragraph(
            "Navigation",
            "Do not use the navigation and location information as a primary means of navigation. " +
                "It is provided only to aid situational awareness.",
        ),
        Paragraph(
            "Responsibility",
            "Use the app at your own risk. The author is not responsible for any loss or damage caused by " +
                "using the app or the information it provides.",
        ),
        Paragraph(null, INDEPENDENCE),
    )

    val privacy = listOf(
        Paragraph(
            "Device location",
            "FlightIntel uses your location to find nearby airports, weather stations and obstacles. " +
                "It calculates distances and directions on your device.",
        ),
        Paragraph(
            "Network requests",
            "When you download data or view reports and maps, servers can see your IP address and what you " +
                "request. FlightIntel gets NOTAMs, D-ATIS and TFRs from api.flightintel.com. Requests for " +
                "NOTAMs and D-ATIS include a location identifier.",
        ),
        Paragraph(
            null,
            "For winds aloft, FlightIntel sends the selected weather station’s coordinates to Open-Meteo. " +
                "For online sectional and IFR charts, it sends the selected airport’s coordinates to VFRmap. " +
                "Map requests reveal the area you’re viewing, which may be near your location.",
        ),
        Paragraph(
            "Notifications",
            "FlightIntel uses Google’s Firebase Cloud Messaging for occasional updates about the app and its data. " +
                "Firebase assigns the app a messaging token. You can turn notifications on or off in Android’s " +
                "notification settings for FlightIntel.",
        ),
        Paragraph(
            "Stored on your device",
            "FlightIntel stores your preferences, favorites, checklists and recent searches on your device. " +
                "Android may include them in backups or device transfers.",
        ),
        Paragraph(
            "Personal information",
            "FlightIntel has no accounts, ads or analytics. You can use the app without providing your name " +
                "or email address.",
        ),
    )

    val license = listOf(
        "This program is free software: you can redistribute it and/or modify it under the terms of the GNU " +
            "General Public License as published by the Free Software Foundation, either version 3 of the License, " +
            "or (at your option) any later version.",
        "This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without " +
            "even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU " +
            "General Public License for more details.",
        "You should have received a copy of the GNU General Public License along with this program. " +
            "If not, see $LICENSE.",
    )

    val sources = listOf(
        DataSource(
            "Airports and facilities", "FAA National Flight Data Center (NFDC) · 28-day NASR subscription",
            "https://www.faa.gov/air_traffic/flight_info/aeronav/aero_data/NASR_Subscription/",
        ),
        DataSource(
            "Charts and procedures", "FAA Aeronautical Information Services · Chart Supplement, " +
                "Terminal Procedures (d-TPP) and Digital Obstacle File",
            "https://www.faa.gov/air_traffic/flight_info/aeronav/",
        ),
        DataSource("Weather", "National Weather Service Aviation Weather Center", "https://aviationweather.gov/"),
        DataSource("Winds aloft", "NOAA GFS via Open-Meteo.com · $CC_BY", "https://open-meteo.com"),
        DataSource("NOTAMs", "FAA NOTAM Management Service (NMS)", "https://nms.aim.faa.gov/"),
        DataSource("TFRs", "Federal Aviation Administration", "https://tfr.faa.gov/"),
        DataSource("Maps", "© OpenStreetMap contributors", "https://www.openstreetmap.org/copyright"),
        DataSource("Online sectional and IFR charts", "VFRmap", "https://vfrmap.com/"),
        DataSource("Time zones", "GeoNames", "https://www.geonames.org"),
        DataSource(
            "Weather symbols", "WMO international weather symbols from the OGC MetOcean DWG’s " +
                "WorldWeatherSymbols, adapted for FlightIntel · $CC_BY",
            "https://github.com/OGCMetOceanDWG/WorldWeatherSymbols",
        ),
    )
}
