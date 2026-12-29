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

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.core.database.sqlite.transaction

/** A checklist in the list of them, with how far through it the pilot is. */
data class ChecklistSummary(
    val id: Long,
    val name: String,
    val note: String,
    val normalCount: Int,
    val normalChecked: Int,
    val emergencySections: Int,
)

data class StoredItem(val id: Long, val item: ChecklistItem, val checked: Boolean)

data class StoredSection(
    val id: Long,
    val kind: SectionKind,
    val name: String,
    val items: List<StoredItem>,
) {
    val checkedCount get() = items.count { it.checked }
}

/** A saved checklist, with each item's checked state. */
data class StoredChecklist(
    val id: Long,
    val name: String,
    val note: String,
    val sections: List<StoredSection>,
) {
    fun toChecklist() = Checklist(name, note,
        sections.map { s -> ChecklistSection(s.kind, s.name, s.items.map { it.item }) })
}

/**
 * Keeps the pilot's checklists, and which of their items are checked, in
 * the user data database alongside the favorites, so Android's backup
 * covers them.
 */
class ChecklistStore(private val db: SQLiteDatabase) {

    fun list(): List<ChecklistSummary> {
        val sql = """
            SELECT c.$ID, c.$NAME, c.$NOTE,
                count(CASE WHEN s.$KIND = 'N' THEN i.$ID END),
                count(CASE WHEN s.$KIND = 'N' AND i.$CHECKED = 'Y' THEN i.$ID END),
                count(DISTINCT CASE WHEN s.$KIND = 'E' THEN s.$ID END)
            FROM $CHECKLISTS c
            LEFT JOIN $SECTIONS s ON s.$CHECKLIST_ID = c.$ID
            LEFT JOIN $ITEMS i ON i.$SECTION_ID = s.$ID
            GROUP BY c.$ID
            ORDER BY c.$NAME COLLATE NOCASE, c.$ID
        """.trimIndent()
        return db.rawQuery(sql, null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(ChecklistSummary(c.getLong(0), c.getString(1), c.getString(2) ?: "",
                        c.getInt(3), c.getInt(4), c.getInt(5)))
                }
            }
        }
    }

    fun load(id: Long): StoredChecklist? {
        val [name, note] = db.query(CHECKLISTS, arrayOf(NAME, NOTE), "$ID=?", arrayOf(id.toString()),
            null, null, null).use { c ->
            if (!c.moveToFirst()) return null
            c.getString(0) to (c.getString(1) ?: "")
        }
        val sections = db.query(SECTIONS, arrayOf(ID, KIND, NAME), "$CHECKLIST_ID=?",
            arrayOf(id.toString()), null, null, POSITION).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(StoredSection(c.getLong(0), SectionKind.fromCode(c.getString(1)),
                        c.getString(2), loadItems(c.getLong(0))))
                }
            }
        }
        return StoredChecklist(id, name, note, sections)
    }

    private fun loadItems(sectionId: Long): List<StoredItem> =
        db.query(ITEMS, arrayOf(ID, CHALLENGE, RESPONSE, MEMORY, CHECKED), "$SECTION_ID=?",
            arrayOf(sectionId.toString()), null, null, POSITION).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(StoredItem(c.getLong(0),
                        ChecklistItem(c.getString(1), c.getString(2) ?: "", c.getString(3) == "Y"),
                        c.getString(4) == "Y"))
                }
            }
        }

    /** The checklist as text, for editing and exporting. */
    fun text(id: Long): String? = load(id)?.let { ChecklistFormat.write(it.toChecklist()) }

    /** Keep the original row IDs for matching sections and items, including duplicate lines. */
    fun save(id: Long?, checklist: Checklist): Long = db.transaction {
        val previous = id?.let { load(it) ?: throw SQLiteException("Checklist no longer available") }
        val updated = checklist.withProgress(previous)
        val values = ContentValues().apply {
            put(NAME, checklist.name)
            put(NOTE, checklist.note)
            put(MODIFIED, System.currentTimeMillis())
        }
        val savedId = if (id == null) {
            insertOrThrow(CHECKLISTS, null, values)
        } else {
            update(CHECKLISTS, values, "$ID=?", arrayOf(id.toString()))
            deleteSections(this, id)
            id
        }
        updated.sections.forEachIndexed { sectionPos, section ->
            val sectionId = insertOrThrow(SECTIONS, null, ContentValues().apply {
                if (section.id > 0) put(ID, section.id)
                put(CHECKLIST_ID, savedId)
                put(KIND, section.kind.code)
                put(POSITION, sectionPos)
                put(NAME, section.name)
            })
            section.items.forEachIndexed { itemPos, stored ->
                insertOrThrow(ITEMS, null, ContentValues().apply {
                    if (stored.id > 0) put(ID, stored.id)
                    put(SECTION_ID, sectionId)
                    put(POSITION, itemPos)
                    put(CHALLENGE, stored.item.challenge)
                    put(RESPONSE, stored.item.response)
                    put(MEMORY, if (stored.item.memory) "Y" else "")
                    put(CHECKED, if (stored.checked) "Y" else "")
                })
            }
        }
        savedId
    }

    /** A copy of checklist [id], named as a copy, with nothing checked. Returns its id. */
    fun duplicate(id: Long): Long? {
        val checklist = load(id)?.toChecklist() ?: return null
        return save(null, checklist.copy(name = "${checklist.name} (copy)"))
    }

    fun delete(id: Long) {
        db.transaction {
            deleteSections(this, id)
            delete(CHECKLISTS, "$ID=?", arrayOf(id.toString()))
        }
    }

    /** A reset, restore or group of pending taps is committed as a unit. */
    fun setChecked(changes: Map<Long, Boolean>) {
        db.transaction {
            compileStatement("UPDATE $ITEMS SET $CHECKED=? WHERE $ID=?").use { statement ->
                for ([id, checked] in changes) {
                    statement.bindString(1, if (checked) "Y" else "")
                    statement.bindLong(2, id)
                    if (statement.executeUpdateDelete() != 1) throw SQLiteException("Item no longer available")
                }
            }
        }
    }

    private fun deleteSections(db: SQLiteDatabase, checklistId: Long) {
        db.delete(ITEMS, "$SECTION_ID IN (SELECT $ID FROM $SECTIONS WHERE $CHECKLIST_ID=?)",
            arrayOf(checklistId.toString()))
        db.delete(SECTIONS, "$CHECKLIST_ID=?", arrayOf(checklistId.toString()))
    }

    companion object {
        private const val CHECKLISTS = "checklists"
        private const val SECTIONS = "checklist_sections"
        private const val ITEMS = "checklist_items"
        private const val ID = "_id"
        private const val NAME = "NAME"
        private const val NOTE = "NOTE"
        private const val MODIFIED = "MODIFIED"
        private const val CHECKLIST_ID = "CHECKLIST_ID"
        private const val KIND = "KIND"
        private const val POSITION = "POSITION"
        private const val SECTION_ID = "SECTION_ID"
        private const val CHALLENGE = "CHALLENGE"
        private const val RESPONSE = "RESPONSE"
        private const val MEMORY = "MEMORY"
        private const val CHECKED = "CHECKED"

        /** Creates the tables, in a new user data database or when upgrading to version 3. */
        fun createTables(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS $CHECKLISTS (" +
                "$ID INTEGER PRIMARY KEY AUTOINCREMENT, $NAME TEXT NOT NULL, $NOTE TEXT, " +
                "$MODIFIED INTEGER)")
            db.execSQL("CREATE TABLE IF NOT EXISTS $SECTIONS (" +
                "$ID INTEGER PRIMARY KEY AUTOINCREMENT, $CHECKLIST_ID INTEGER NOT NULL, " +
                "$KIND TEXT NOT NULL, $POSITION INTEGER NOT NULL, $NAME TEXT NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_${SECTIONS}_checklist ON $SECTIONS ($CHECKLIST_ID)")
            db.execSQL("CREATE TABLE IF NOT EXISTS $ITEMS (" +
                "$ID INTEGER PRIMARY KEY AUTOINCREMENT, $SECTION_ID INTEGER NOT NULL, " +
                "$POSITION INTEGER NOT NULL, $CHALLENGE TEXT NOT NULL, $RESPONSE TEXT, " +
                "$MEMORY TEXT, $CHECKED TEXT)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_${ITEMS}_section ON $ITEMS ($SECTION_ID)")
        }
    }
}
