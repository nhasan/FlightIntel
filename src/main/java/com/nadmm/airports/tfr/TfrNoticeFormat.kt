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

private val partHeader = Regex("""(?<!\S)!FDC\s+(\d+/\d+)\s+([A-Z0-9]{3,4})\s+PART\s+(\d+)\s+OF\s+(\d+)\s+""")
private val partFooter = Regex("""\s+(\d{10}-(?:\d{10}|PERM))\s+END\s+PART\s+(\d+)\s+OF\s+(\d+)\s*$""")
// Match the entire shared fragment. A common prefix can also contain repeated instructions.
private val repeatedSubject = Regex(
    """(?:SECURITY[. ]+|AIRSPACE NOTICE\.{3})?(?:SPECIAL )?SECURITY INSTRUCTIONS(?: \(SSI\))?""" +
        """(?: FOR(?: UNMANNED)?|, [A-Z -]+(?:\.|,(?: [A-Z]{2}\. THIS NOTAM)?))? """ +
        """|[A-Z]{2}\.\.AIRSPACE [A-Z0-9 ,'-]+\.\.TEMPORARY FLIGHT """,
)

/** Transmission boundaries can fall mid-sentence. Only join a complete, consistent set. */
internal fun String.joinTfrParts(notamId: String?): String {
    if (notamId == null || !startsWith("!FDC") || !contains("END PART")) return this
    val headers = partHeader.findAll(this).toList()
    if (headers.size < 2 || headers.first().range.first != 0) return this
    val center = headers.first().groupValues[2]
    val count = headers.size.toString()
    var validity: String? = null
    val bodies = headers.mapIndexed { index, header ->
        val [id, facility, part, total] = header.destructured
        if (id != notamId || facility != center || part != (index + 1).toString() || total != count) return this
        val end = headers.getOrNull(index + 1)?.range?.first ?: length
        val chunk = substring(header.range.last + 1, end)
        val footer = partFooter.find(chunk) ?: return this
        val [time, footerPart, footerTotal] = footer.destructured
        if (footerPart != part || footerTotal != total || (validity != null && time != validity)) return this
        validity = time
        val body = chunk.take(footer.range.first)
        if (body.isBlank() || "END PART" in body) return this
        body
    }

    // The FAA repeats a fragment of the subject after each part number. Keep the first
    // copy and only remove a recognized heading shared verbatim through a word boundary.
    val subject = bodies.reduce { a, b -> a.commonPrefixWith(b) }.takeIf(repeatedSubject::matches).orEmpty()
    return buildString {
        append("!FDC $notamId $center ")
        append(bodies.first())
        for (body in bodies.drop(1)) append(' ').append(body.removePrefix(subject))
        append(' ').append(validity)
    }
}

internal data class TfrParagraph(val text: String, val marker: String? = null, val heading: Boolean = false)

// Spaces can be missing on either side of a label, e.g. "9522.B. ALL" or "C.ANY".
private val paragraphStart = Regex(
    """(?<!\S)(?:SECTION [IVX]+\. [^.:!?\r\n]+:|\((?:[A-Z]|[1-9]\d?)\)\.?|(?:[A-Z]|[1-9]\d?)[.)])(?=\s+\S|[A-Z]{2})""" +
        """|(?<=[A-Z0-9]{2}\.)[A-Z]\.(?=\s+\S)""",
)
private val reference = Regex("""\b(?:PART|SECTION|PARAGRAPH|APPENDIX|CLASS|CFR)\s+(?:(?:\d+(?:\.\d+)*|[IVX]+),?\s+)?$""")
private val sentenceBreak = Regex("""(?:(?<=[A-Z0-9]{3}\.)|(?<=[)']\.)|(?<=;))\s+(?=[A-Z0-9])""")

/** Keep the published numbering, including nested lists. A lone "73." in "PART 73." is not a list. */
internal fun String.tfrParagraphs(): List<TfrParagraph> = buildList {
    fun addBody(body: String, marker: String?) {
        if (body.isEmpty() && marker == null) return
        var start = 0
        var label = marker
        // Group short sentences together. Keep initials, decimals and references such as U.S.C. intact.
        for (space in sentenceBreak.findAll(body)) {
            if (space.range.first - start < 100 || body.length - space.range.last < 40) continue
            add(TfrParagraph(body.substring(start, space.range.first), label))
            label = null
            start = space.range.last + 1
        }
        add(TfrParagraph(body.substring(start), label))
    }

    val starts = paragraphStart.findAll(this@tfrParagraphs).toList()
    val labels = starts.mapTo(mutableSetOf()) { it.value.replace(").", ")") }
    var offset = 0
    var marker: String? = null
    for (match in starts) {
        val value = match.value
        val section = value.startsWith("SECTION ")
        val before = substring(offset, match.range.first)
        if (!section) {
            val label = value.replace(").", ")")
            val token = label.trim('(', ')', '.')
            val [first, second] = if (token.first().isDigit()) "1" to "2" else "A" to "B"
            if (label.replace(token, first) !in labels || label.replace(token, second) !in labels) continue
            if (reference.containsMatchIn(before)) continue
            if (marker != null && before.isBlank()) {
                marker = "$marker $value"
                offset = match.range.last + 1
                continue
            }
        }
        addBody(before.trim(), marker)
        if (section) add(TfrParagraph(value, heading = true))
        marker = value.takeUnless { section }
        offset = match.range.last + 1
    }
    addBody(substring(offset).trim(), marker)
}
