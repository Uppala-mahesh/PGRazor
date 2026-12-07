# Rally checklist

Open **Settings → Events → Rally checklist**. Name the list, add stop names,
and tick them by hand. Each local account profile has one checklist. There is
no connection to PokéStop Tour, coordinates, travel, rewards, or game state.

**Export checklist file** opens the Android file picker and writes a UTF-8
text backup. **Import checklist file** validates the entire file before
showing the checklist name and progress. Choose **Replace** to replace your
current checklist; **Keep current** leaves it alone. Export the current list
first if you want to keep more than one. If the active profile or checklist
changed while the picker was open, the replacement is rejected.

The format has a version line, a checklist name, and one line per stop.
Each stop line starts with 0 (unchecked) or 1 (checked), then a tab and the
name. At most 100 stops and 32 KiB are accepted. Names can use Unicode and
must be nonempty, single-line, and unique within the list. Windows line
endings are accepted. The file contains labels and progress, not account
credentials. Review names before sharing.

## Verification

```sh
python -B -m unittest discover -s pgrazor/test -p test_rally_checklist_java.py
```

The JVM fixture tests round trips, invalid and oversized files, duplicate
names, and progress. On a device, create a checklist, check an item, close
and reopen it, then export. Change the list, import the backup and cancel:
the change should still be present. Repeat and confirm: the exported
progress should return. Try a malformed file and switch profiles: neither
should overwrite the current checklist. The JVM test does not exercise
Android's document picker.
