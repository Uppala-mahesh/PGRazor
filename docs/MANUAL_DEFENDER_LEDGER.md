# Defender coin ledger (manual)

**Settings → Battles → Gyms → Defender coin ledger.** Add one local note for
each defender. Enter a gym label and, if needed, minutes already defended.
Use **Record return** after an observed return; the optional minutes field
lets the return be assigned to the correct day when recorded later.
Enter **Coins received** only if you know what the game showed. A blank
field means unknown; zero is a recorded amount. Edit a returned row to
correct or clear that amount. The entered total is separate from the
estimate, and clearing the estimate does not change payouts you entered.
Uncheck **Show returned defenders** to focus on active notes. This only
changes the current view; it never deletes history or changes the estimate.
Returned notes are shown again the next time you open the ledger.

The display estimates one coin per completed ten minutes up to 50 and uses
the recorded return date for its per-profile daily total. It rolls over by
the device's local calendar and marks 8 hours 20 minutes as ripe by
estimate, without claiming a payout. The cap notice does not block recording.
**Clear today’s estimate** resets this journal's counter, not the game, and
does not erase the notes. If you use multiple devices or omit returns,
the journal cannot know the actual daily total.

**Copy estimate** in a ripe row copies the manually entered gym label, status,
and estimate. This does not send a message or include GPS coordinates. A gym
label you personally enter can still be sensitive; review before sharing.

The ledger stores at most 128 rows in an app-private per-profile
`manual-defender-estimates-v1.properties` file using Android `AtomicFile`.
It is not part of the settings serialization. On open or edit, returned
rows at least seven days old are dropped; active rows are never silently
evicted. There is no scheduled worker. Use **Edit label** to correct a gym
name without changing its recorded times or estimates. Invalid labels show
an error on the field without closing the dialog. Row actions include the
gym label for screen readers. **Remove entry** deletes the note.
The ledger neither calls the game nor changes the existing Gym Slotter
or Berry Feeder. There are no deploy or feeding rules, network calls,
automatic claims, or server payout reads.

Host verification:
```sh
python -B -m unittest discover -s pgrazor/test -p test_defender_coin_ledger_java.py
```

This covers time boundaries, same-day cap and estimates, return dates, manual
reset, history retention, copy output, label edits, bounded records, and round-trip
serialization. It does not simulate game state or Android process death.
