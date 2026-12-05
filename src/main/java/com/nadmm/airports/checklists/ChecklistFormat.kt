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

package com.nadmm.airports.checklists

/** A pilot's checklist for an aircraft, as written in the [ChecklistFormat]. */
data class Checklist(
    val name: String,
    val note: String,
    val sections: List<ChecklistSection>,
)

/** Which tab a section is on. [code] is how it's stored. */
enum class SectionKind(val code: String, val title: String) {
    NORMAL("N", "Normal"),
    EMERGENCY("E", "Emergency");

    companion object {
        fun fromCode(code: String?): SectionKind = entries.firstOrNull { it.code == code } ?: NORMAL
    }
}

data class ChecklistSection(
    val kind: SectionKind,
    val name: String,
    val items: List<ChecklistItem>,
)

/**
 * One line of a checklist: what to check, and what it should be, such as
 * "Fuel selector" and "BOTH". A memory item is one to do without reading.
 */
data class ChecklistItem(
    val challenge: String,
    val response: String,
    val memory: Boolean,
)

/** A line the [ChecklistFormat] can't make sense of, numbered from 1. */
data class ChecklistError(val line: Int, val message: String) {
    override fun toString() = "Line $line: $message"
}

/** A checklist read from text, or why it couldn't be. */
data class ChecklistParseResult(val checklist: Checklist?, val errors: List<ChecklistError>)

/**
 * The plain-text form of a checklist, which pilots edit, import and export:
 *
 * ```
 * # N12345 Cessna 172S
 * > From the 1998 POH, revision 3
 *
 * == Normal
 * ## Before Start
 * Seat belts -- SECURE
 * Fuel selector -- BOTH
 *
 * == Emergency
 * ## Engine Failure After Takeoff
 * ! Airspeed -- 68 KIAS
 * ```
 *
 * `#` names the checklist and `>` adds a note. `== Normal` and
 * `== Emergency` choose the tab for the sections after them; sections before
 * either are Normal. `##` starts a section, and every other line is an item:
 * what to check, then what it should be, split by `--` or a run of dots, as
 * POHs write them. An item can have no response. `!` in front marks a memory
 * item. Blank lines and lines starting with `//` are skipped.
 */
object ChecklistFormat {
    private val ITEM = Regex("""^(.*?)\s*(?:-{2,}|\.{3,}|…+)\s*(.*)$""")

    fun parse(text: String): ChecklistParseResult {
        val errors = ArrayList<ChecklistError>()
        var name: String? = null
        val note = ArrayList<String>()
        val sections = ArrayList<ChecklistSection>()
        var kind = SectionKind.NORMAL
        var sectionName: String? = null
        var items = ArrayList<ChecklistItem>()

        fun endSection() {
            sectionName?.let { sections.add(ChecklistSection(kind, it, items)) }
            sectionName = null
            items = ArrayList()
        }

        text.lines().forEachIndexed { index, raw ->
            val number = index + 1
            val line = raw.trim()
            when {
                line.isEmpty() || line.startsWith("//") -> {}
                line.startsWith("##") -> {
                    endSection()
                    val title = line.removePrefix("##").trim()
                    if (title.isEmpty()) {
                        errors.add(ChecklistError(number, "A section needs a name after ##"))
                    } else {
                        sectionName = title
                    }
                }
                line.startsWith("#") -> {
                    val title = line.removePrefix("#").trim()
                    when {
                        title.isEmpty() -> errors.add(ChecklistError(number, "The checklist needs a name after #"))
                        name != null -> errors.add(ChecklistError(number, "The checklist already has a name"))
                        else -> name = title
                    }
                }
                line.startsWith(">") -> note.add(line.removePrefix(">").trim())
                line.startsWith("==") -> {
                    endSection()
                    val title = line.removePrefix("==").trim()
                    val found = SectionKind.entries.firstOrNull { it.title.equals(title, ignoreCase = true) }
                    if (found == null) {
                        errors.add(ChecklistError(number, "Use == Normal or == Emergency"))
                    } else {
                        kind = found
                    }
                }
                sectionName == null ->
                    errors.add(ChecklistError(number, "An item has to be in a section; start one with ##"))
                else -> {
                    val memory = line.startsWith("!")
                    val body = line.removePrefix("!").trim()
                    val match = ITEM.matchEntire(body)
                    val challenge = (match?.groupValues?.get(1) ?: body).trim()
                    val response = match?.groupValues?.get(2)?.trim() ?: ""
                    if (challenge.isEmpty()) {
                        errors.add(ChecklistError(number, "An item needs something to check before the --"))
                    } else {
                        items.add(ChecklistItem(challenge, response, memory))
                    }
                }
            }
        }
        endSection()

        val lineCount = text.lines().size
        if (name == null) {
            errors.add(0, ChecklistError(1, "Start with the checklist's name, such as # N12345 Cessna 172S"))
        }
        if (sections.isEmpty() && errors.isEmpty()) {
            errors.add(ChecklistError(lineCount, "Add a section, starting with ##"))
        }
        return if (errors.isEmpty()) {
            ChecklistParseResult(Checklist(name!!, note.joinToString("\n"), sections), errors)
        } else {
            ChecklistParseResult(null, errors.sortedBy { it.line })
        }
    }

    /** The checklist as text, which [parse] reads back as the same checklist. */
    fun write(checklist: Checklist): String = buildString {
        append("# ").append(checklist.name).append('\n')
        checklist.note.lines().filter { it.isNotBlank() }.forEach { append("> ").append(it).append('\n') }
        var kind: SectionKind? = null
        for (section in checklist.sections) {
            if (section.kind != kind) {
                kind = section.kind
                append("\n== ").append(kind.title).append('\n')
            }
            append("## ").append(section.name).append('\n')
            for (item in section.items) {
                if (item.memory) append("! ")
                append(item.challenge)
                if (item.response.isNotEmpty()) append(" -- ").append(item.response)
                append('\n')
            }
        }
    }
}
