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

import com.nadmm.airports.notams.NotamPlainLanguage
import com.nadmm.airports.tfr.TfrList.Tfr

internal fun String?.noticeText(): String? = this?.replace("\\n", "\n")?.takeIf { it.isNotBlank() }

// Only the opening heading can end in "...". Keep later sentences and multipart references.
private val fdcHeading = Regex(
    """^\s*!FDC\s+(\d+/\d+)(?=\s|$)(?:[^.!?\r\n]*\.{3,})?\s*""",
    RegexOption.IGNORE_CASE,
)

private val tfrIdentifiers = Regex(
    """\([A-Z]{2,}\)|(?:https?://|www\.)\S+""" + // Acronyms in definitions and web addresses
        """|\b[A-Z]{2}(?:,\s*[A-Z]{2})*(?=\.\.)""" + // State codes such as AZ,NM,TX.. in a heading
        """|(?<!\d )\bPCT\b""", // Potomac TRACON, unless this is a percentage such as 50 PCT
    RegexOption.IGNORE_CASE,
)

internal fun String.noticeBody(notamId: String?): String? {
    val notice = joinTfrParts(notamId)
    // A remaining footer means the transmission could not be joined. Keep its first part label too.
    val heading = fdcHeading.find(notice)?.takeIf { it.groupValues[1] == notamId && "END PART" !in notice }
    val body = if (heading == null) notice else notice.drop(heading.value.length)
    return body.takeIf { it.isNotBlank() }
}

internal fun String.decodeNotice() = NotamPlainLanguage.decode(this, tfrIdentifiers)

// A single space already has the desired form. Skip it when normalizing long notices.
private val whitespace = Regex("""\s{2,}|[^\S ]""")

internal fun String.normalizedSearchText(): String = trim().replace(whitespace, " ").lowercase()

// An FAA instruction can be just one sentence of the notice. Compare before expanding
// contractions, after joining parts, and keep any separate wording in published order.
internal fun Tfr.findAdditionalInstructions(body: String?): List<String> {
    val lines = instructions.mapNotNull { it.noticeText() }
    if (lines.isEmpty() || body == null) return lines
    val notice = body.normalizedSearchText()
    return lines.filterNot { instruction ->
        val line = instruction.normalizedSearchText()
        // Some instructions repeat the entire transmission with FDC instead of !FDC.
        if (line.startsWith("fdc ") || line.startsWith("!fdc ")) {
            val original = text.noticeText()?.normalizedSearchText()
            if (line == original || line == original?.replace("!fdc ", "fdc ")) return@filterNot true
        }
        notice.containsInstruction(line)
    }
}

private fun String.containsInstruction(line: String): Boolean {
    var start = indexOf(line)
    while (start >= 0) {
        if (getOrNull(start - 1)?.isLetterOrDigit() != true &&
            getOrNull(start + line.length)?.isLetterOrDigit() != true
        ) return true
        start = indexOf(line, start + 1)
    }
    return false
}

/** Keep fields separate so phrases can span lines in a notice without joining unrelated text.
 * The standard general restriction is shared by most notices and would swamp specific matches. */
internal fun Tfr.buildSearchText(): String = buildList {
    val original = text.noticeText()
    val decoded = decodedText
    addAll(listOfNotNull(notamId, name, city, state, type, reason, original, decoded.takeUnless { it == original }))
    // Most instructions already appear in the full notice.
    for (instruction in instructions) {
        val line = instruction.noticeText() ?: continue
        if (original == null || line !in original) add(line)
        val expanded = line.decodeNotice()
        if (expanded != line && (decoded == null || expanded !in decoded)) add(expanded)
    }
}.joinToString("\n") { it.normalizedSearchText() }

private val partHeader = Regex("""(?<!\S)!FDC\s+(\d+/\d+)\s+([A-Z0-9]{3,4})\s+PART\s+(\d+)\s+OF\s+(\d+)\s+""")
private val partFooter = Regex("""\s+(\d{10}-(?:\d{10}|PERM))\s+END\s+PART\s+(\d+)\s+OF\s+(\d+)\s*$""")
// Match the entire shared fragment. A common prefix can also contain repeated instructions.
private val repeatedSubject = Regex(
    """(?:SECURITY[. ]+|AIRSPACE NOTICE\.{3})?(?:SPECIAL )?SECURITY INSTRUCTIONS(?: \(SSI\))?""" +
        """(?: FOR(?: UNMANNED)?|, [A-Z -]+(?:\.|,(?: [A-Z]{2}\. THIS NOTAM)?))? """ +
        """|[A-Z]{2}\.\.AIRSPACE [A-Z0-9 ,'-]+\.\.TEMPORARY(?: FLIGHT)? """,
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
    val subject = bodies.reduce { a, b -> a.commonPrefixWith(b) }.takeIf {
        // Recognize wrapped headings, but remove only the exact shared prefix.
        repeatedSubject.matches(it.replace(whitespace, " "))
    }.orEmpty()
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
