# Checklists

Open **Checklists** under **Pilot tools** in the menu. You can write a
checklist, import a text file or try the built-in example. FlightIntel
stores your checklists and checked items on your device, so you can use them
offline.

!!! warning
    Verify every checklist against the Pilot's Operating Handbook (POH) or
    Aircraft Flight Manual (AFM) for your aircraft. The editor checks only
    the text format.

## Your checklists

![Checklists with Normal progress and Emergency section counts](images/checklists-list.webp#only-light){ .screenshot }
![Checklists with Normal progress and Emergency section counts](images/checklists-list-dark.webp#only-dark){ .screenshot }

When the list is empty, choose **New checklist**, **Import from file** or
**Add example**. Once you have a checklist, tap **Add checklist** at the
bottom right for the same choices. The button shrinks to **+** as you
scroll.

- **New** opens a blank [editor](#writing-a-checklist).
- **Import from file** opens the [file picker](#sharing-and-files), then
  lets you review the text before saving.
- **Add example** opens *Example: Cessna 172S*, a sample written for
  FlightIntel. Use it to explore the controls. Replace every item with the
  checklist from your aircraft's handbook before use. Choosing **Add example**
  again reopens the sample if it still has that name.

The list is alphabetical. Each row shows the name, a short preview of any
note, progress through the **Normal** items and a separate count of
**Emergency** sections. Tap the name to open it.

To try changes without losing your original, tap **⋮** beside the name or
press and hold the row. Choose **Duplicate**, then open **Edit** on the
entry ending in *(copy)*. The copy starts with all items unchecked. The
same menu offers **Share**, **Save to file** and **Delete**. Deletion
requires confirmation and can't be undone.

## Using a checklist

![An open Normal section with checked items and the next item highlighted](images/checklist.webp#only-light){ .screenshot }
![An open Normal section with checked items and the next item highlighted](images/checklist-dark.webp#only-dark){ .screenshot }

If your checklist has both **Normal** and **Emergency** sections, tap a tab
or swipe between them. With just one kind, the checklist opens directly to
its sections. The progress bar and count at the top refer to the kind you're
viewing.

Tap a section heading to open or close it. Tap anywhere on an item to check
it, and tap again to uncheck it. Each row shows what to check and, if you
entered one, the expected response. A long response can appear below the
item. Memory items have the whole line in bold.

- **Normal** opens at the first unfinished section. FlightIntel highlights
  the next unchecked item and scrolls only when needed to show it. As you
  check off the highlighted items, completed sections fold up and the next
  unfinished one opens.
- **Emergency** starts with all sections closed. Tap the section you want.
  Opening a second section leaves the first one open.

The screen stays awake while the checklist is open. You can switch tabs
and return to your place. If you leave the app, FlightIntel keeps your
checks for next time. If you see *Progress couldn’t be saved*, tap **Retry**
in the checklist or under its name in the list.

### Resetting progress

- To repeat one section, tap **Reset** beside its heading. This appears
  once you've checked an item. Tap **Undo** in the message to restore that
  section's checks.
- To start again, tap **⋮** at the top, choose **Reset all** and confirm.
  This clears every check in both Normal and Emergency.
  The checklist text stays intact.

The same menu offers **Checklist information** to read the full title and
note, including any revision details you recorded.

## Writing a checklist

![The checklist editor with Formatting help, Preview and Save](images/checklist-edit.webp#only-light){ .screenshot }
![The checklist editor with Formatting help, Preview and Save](images/checklist-edit-dark.webp#only-dark){ .screenshot }

Start a new checklist, or tap the pencil in an open checklist to edit it.
Expand **Formatting help** for a reminder. Enter one part per line.
Try this small example to see how tabs, sections and bold text work.

```text
# Practice checklist
> Formatting example only

== Normal
## Preparation
Checklist title -- REVIEWED
Review the notes

== Emergency
## Practice section
! Sample memory item -- RESPONSE
```

With this text, the editor shows *2 sections · 3 items*. If there's an
error, tap the message below the text to select the line that needs work.
For several errors, tap **All** and choose one from **Lines to fix**.
For example, if an item has no section, insert a line starting
with `##` and a section name above it.

Tap **Preview** to see the checklist with read-only items. You can switch
tabs and unfold sections without changing progress. Tap **Edit** to return
to the text. On a wide screen the preview opens beside the text, and
**Hide preview** closes it.

Tap **Save** when the text is valid. For an existing checklist, you also
need to make a change before **Save** becomes available. Saving a new or
imported checklist opens it. Saving an edit returns you to where you
started. To leave without saving, close the preview, press Back and choose
**Discard**. Choose **Keep editing** to return to your changes.

### Text format

| Line | Meaning |
|---|---|
| `# Name` | Give the checklist one name. |
| `> Note` | Add an optional note. Repeat `>` on each line of a longer note. |
| `== Normal` or `== Emergency` | Set the kind for the sections that follow. The default is Normal. |
| `## Section` | Start a named section. You need at least one section. |
| `Item -- Response` | Put one item in the current section. Separate the two parts with two or more hyphens, three or more dots, or an ellipsis (`…`). |
| `Item` | Omit the separator if there's no response. |
| `! Item -- Response` | Mark the item as a memory item. |
| `// Comment` | Ignore this line. Comments and extra blank lines aren't kept when you save. |

### Which checks survive an edit?

An unchanged item keeps its check within the same named section and kind,
even if you reorder the items. Changing the item, response or memory mark
creates an unchecked item. Renaming a section or moving it between Normal
and Emergency starts that section unchecked. If identical items repeat,
FlightIntel matches them in order, so the first and second copies can keep
different checks.

## Sharing and files

You can move a checklist to another device or edit it on a computer.

1. On **Checklists**, tap **⋮** beside the name. Choose **Save to file**
   to pick a location, or **Share** to choose an app. Both create a plain
   text file such as `Practice checklist.checklist.txt`.
2. If you edit the file, keep it in UTF-8 plain text and follow the
   [text format](#text-format). Imports can be up to 1 MB.
3. On the receiving device, open **Checklists**, choose **Import from file**
   and select the file. Review the text, fix any reported lines and tap
   **Save** to add it as a new checklist.

The file includes the name, notes, sections and items. Your progress stays
on the original device. Android backups can include both saved checklists
and progress as part of FlightIntel's app data.
