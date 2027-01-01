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

package com.nadmm.airports.tfr

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.utils.TimeUtils
import java.util.Locale

private val heading = SpanStyle(fontWeight = FontWeight.Bold)
private val selectedHeading = heading.copy(textDecoration = TextDecoration.Underline)
private val secondary = SpanStyle(fontSize = 0.85.em)

private fun AnnotatedString.Builder.line(text: String, style: SpanStyle) {
    if (length > 0) append('\n')
    withStyle(style) { append(text) }
}

internal fun Tfr.mapTitle(time: String): AnnotatedString = buildAnnotatedString {
    val id = notamId.orEmpty().trim()
    val title = name.orEmpty().trim()
    if (id.isNotEmpty()) line(id, heading)
    if (title.isNotEmpty() && !title.equals(id, ignoreCase = true)) line(title, secondary)
    val kind = type.orEmpty().trim().split(Regex("(?<=[\\s/-])")).joinToString("") { word ->
        when (word.trim(' ', '/', '-').uppercase()) {
            "VIP", "UAS" -> word.uppercase()
            else -> word.lowercase().replaceFirstChar { it.titlecase(Locale.US) }
        }
    }
    if (kind.isNotEmpty() && !kind.equals(title, ignoreCase = true)) line(kind, secondary)
    if (time.isNotEmpty()) line(time, secondary)
}

internal fun List<TfrMapLabels.Section>.mapText(): AnnotatedString = buildAnnotatedString {
    for (section in this@mapText) {
        section.name?.let { line(it, if (section.selected) selectedHeading else heading) }
        for (text in section.lines) line(text, secondary)
    }
}

/** Only repeat the effective dates under an area when they differ from the title. */
internal fun TfrShape.mapTimes(
    activity: ActivityBase, tfr: Tfr, schedules: List<TfrSchedule>, now: Long,
): List<String> {
    if (schedules.size > 1) return schedules.flatMap { it.description(activity, now) }
    val active = activeTime
    val expire = expireTime
    return buildList {
        if (TfrMapLabels.hasOwnDates(this@mapTimes, tfr)) when {
            active != null && expire != null -> add(TimeUtils.formatDateRange(activity, active, expire))
            active != null -> add("From " + TimeUtils.formatDateTimeYear(activity, active))
            expire != null -> add("Until " + TimeUtils.formatDateTimeYear(activity, expire))
        }
        schedules.label(activity, now)?.let(::add)
    }
}
