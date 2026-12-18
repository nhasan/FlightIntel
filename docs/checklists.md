# Checklists

The Checklists screen keeps your aircraft's own checklists, to work through
in the cockpit. You write each one from your aircraft's POH or AFM, with
Normal and Emergency sections, then tap the items off as you go. FlightIntel
keeps your place, even if you leave the app, until you reset it.

Open it from the menu, after E6B. Checklists are kept on your device, and
work without a connection.

!!! warning
    Verify every checklist against your aircraft's POH or AFM. FlightIntel
    shows what you write; it can't check it against your aircraft.

## Your checklists

![The Checklists screen](images/checklists-list.webp#only-light){ .screenshot }
![The Checklists screen](images/checklists-list-dark.webp#only-dark){ .screenshot }

Each checklist shows its name, its note, and how far through it you are, such
as *3 of 126 items checked*. Tap one to open it.

The **Add checklist** button at the bottom right offers:

- **New:** write a checklist in the [editor](#writing-a-checklist)
- **Import from file:** read a checklist from a file, such as one shared from
  another device
- **Add example:** add *Example: Cessna 172S*, written for FlightIntel along
  the lines of a C172S checklist, to see how one works. It isn't from the POH;
  replace every item with your aircraft's own.

The **⋮** at the right of a checklist offers **Edit**, **Duplicate**,
**Share**, **Save to file** and **Delete**.

## Using a checklist

![A checklist's Normal tab](images/checklist.webp#only-light){ .screenshot }
![A checklist's Normal tab](images/checklist-dark.webp#only-dark){ .screenshot }

A checklist has a **Normal** tab for its normal sections and an
**Emergency** tab for its emergency ones. Each item shows what to check and
what it should be, such as *Fuel selector* and *BOTH*. Memory items, those to
do without reading, are in bold.

- **Tap an item** to check it off; tap it again to uncheck it.
- **On the Normal tab**, the next item to do is highlighted, and the list
  scrolls to keep it in view.
- **Each section's heading** shows how many of its items are checked, and
  **Reset** once you've begun it. Tap the heading to fold the section to just
  its heading, and again to open it.
- **Sections open as you go.** A checklist opens with only the section you're
  up to open. When you finish a section, it folds away as the next one opens.
- **To start over**, tap **Reset** on a section, or tap the **Reset all** icon
  beside the pencil and confirm to reset the whole checklist.
- **To edit it**, tap the pencil at the top.

Your checked items are kept when you leave the checklist or the app, so you
can pick up where you were. The screen stays on while a checklist is open.

## Writing a checklist

![The checklist editor](images/checklist-edit.webp#only-light){ .screenshot }
![The checklist editor](images/checklist-edit-dark.webp#only-dark){ .screenshot }

A checklist is written as plain text, a line for each part, like this:

```text
# N12345 Cessna 172S
> From the 1998 POH, revision 3

== Normal
## Before Start
Seat belts -- SECURE
Fuel selector -- BOTH

== Emergency
## Engine Failure After Takeoff
! Airspeed -- 68 KIAS
```

| Line | What it is |
|---|---|
| `# ` | The checklist's name. It comes first. |
| `> ` | A note, shown under the name in the list |
| `== Normal`, `== Emergency` | Which tab the sections after it are on. Sections before either are Normal. |
| `## ` | A section, such as *Before Start* |
| Any other line | An item: what to check, then what it should be, split by `--` or by a run of dots, as POHs write them. An item can be just what to check. |
| `! ` in front of an item | A memory item, shown in bold |
| `// ` | A comment, left out of the checklist |

Blank lines are left out too.

A reminder of these sits above the text in the editor. As you type, the
editor checks the text. Below it, it shows how many sections and items the
checklist has and that it's ready to save, such as *17 sections, 126 items.
Ready to save.*, or the lines that need fixing, such as *Line 3: An item has
to be in a section; start one with ##*. Once the text reads cleanly, tap ✓ at
the top right to save it.

When you edit a checklist, items you don't change stay checked.

## Sharing and files

**Share** sends a checklist as a text file, such as
*N12345 Cessna 172S.checklist.txt*, to another app. **Save to file** saves it
where you choose. Either file can be read back with **Import from file**, on
this device or another one, and edited in any text editor.

Checklists are part of the app's data, so Android's backup keeps them along
with your favorites, if your device backs up apps.
