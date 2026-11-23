# Feature Registry and Diagnostics

Status: Pass 2 foundation, live signals
Scope: how the capability inventory becomes typed app data, what reports into it, and what the diagnostics screen shows

The product rule is simple: **one writer per truth**. The feature matrix is the
only place where capabilities are described; everything else is generated or
observed.

## The chain

```
docs/INGAME_FEATURE_MATRIX.md          the human inventory (10 domains, 167 capabilities)
        |
        |  tools/feature_registry.py
        v
docs/FEATURES.json                     machine-readable registry (all four apps)
        |
        |  same generator
        v
pgrazor/src/dev/pgrazor/FeatureRegistry.java   PGRazor capabilities, typed, shipped in the APK
```

Regenerate and verify:

```powershell
py -3 -B tools/feature_registry.py          # write both generated files
py -3 -B tools/feature_registry.py --check  # fail if either is stale
```

`tools/check.py` runs the check, and `pgrazor/test/test_feature_registry.py`
asserts sync, uniqueness, domain totals, and that the Java catalog carries
every PGRazor row and no competitor-only row.

## Why ids are domain-qualified

Titles repeat across domains. “Smart healing” exists under both Inventory and
Battles; “Tags/categories” appears in more than one place. A bare slug would
collide and silently merge two different capabilities.

Every feature id is therefore `<domain>.<slug>`:

```
movement.virtual-joystick
catching.quick-catch
hunting.shundo-sniper
inventory.auto-transfer
release.version-build-info
```

Ids are stable API. Renaming a title changes the slug, so rename both
deliberately and let the drift test catch the rest.

## Evidence stays attached

`docs/FEATURES.json` keeps the comparative evidence per app (`S`, `D`, `N`,
`A`, `R`, `?`, `-`) and a boolean `present` for PGRazor. The Java catalog drops
the competitor columns and keeps only what the app can honestly claim:

- `present=true` means “source-verified in this repository.”
- Absence means “not found in the inspected build,” not “impossible.”

A capability is never marked present because a native string exists in a
competitor APK. That evidence belongs in the JSON, not in our product.

## The status board

`FeatureStatus` is a bounded, thread-safe, in-memory record of what features
last did:

- outcomes: `ok`, `skipped`, `error`, `active`
- one latest entry per feature, plus a 64-row ring of recent activity
- lifetime counters for the summary line
- unknown feature ids and unknown outcomes are rejected, so a typo cannot
  invent a capability
- timestamps never move backwards, so “newest first” stays true even if a
  caller passes a stale clock
- no coordinates, account identifiers, tokens, or file contents are stored

Nothing writes to the board by hand. `FeatureSignals` is the only translator from
runtime events to reports, so every row has one author.

## Opening it

The quick menu has a **Diagnostics** entry with a heartbeat glyph. It is always
visible and not part of the customizable list, because a hidden diagnostics entry
is useless exactly when it is needed. The preview activity carries an **Open
diagnostics** button that opens the same screen without a game process.

The menu itself is organised into five tabs: **MOVE** (map, walking, routes,
favourites, hotspots, teleport), **CATCH** (feeds, research, automation),
**ITEMS** (custom keep list, gifts, mass evolve), **BATTLE** (auto-raid, gym
automation, shundo sniper), and **SYSTEM** (account, events, diagnostics, hide
overlay, settings). The three new shortcut rows on ITEMS and BATTLE open the
existing `TransferKeepDialog`, `GiftBatchDialog`, `BatchEvolutionSettings`,
`AutoRaidDialog`, `GymAutomationSettings`, and `ShundoSniper` screens. They do
not add a game capability.

`QuickMenuPreviewActivity` mounts the exact menu over a dark surface for visual
checks; it is a developer harness, not a playable client.

## The signal layer

`tools/event_vocabulary.py` lists every event kind the Java layer emits, how many
sites emit it, and which files own them. Run it before wiring a new family; if a
kind is not in `FeatureSignals`, it is deliberately unmapped.

`FeatureSignals` sits between the runtime and the board:

```
native + Java events  ->  Control.event / quickBallOutcome / vgpResult
                              |
                              v
                        FeatureSignals        one mapping table, no duplication
                              |
                              v
                        FeatureStatus         bounded ring, newest first
```

Rules the translator follows:

- **Mapped or ignored.** Each runtime event kind has one entry in a switch. A
  kind with no entry is dropped; it is never guessed at from its text.
- **Phases are closed.** Compound events carry JSON with a `phase`. Only known
  phases produce a report; `nonsense` produces silence, not a fake `ok`.
- **One capability per event.** A gym event lands in feeding or deploy, never
  both. A gift batch lands in sending or opening.
- **Repeats collapse.** The same outcome and reason within 30 seconds refreshes
  a row instead of flooding the ring.
- **Text is classified, not predicted.** For the few kinds that carry only the
  message the app already shows the user, the outcome comes from that message.
- **Failure is isolated.** Each call site is wrapped so a reporting error can
  never change a gameplay decision or stop an automation loop.

Signals worth knowing:
- `catching.quick-catch` — caught, broke free, fled
- `inventory.auto-transfer` — transferred, transfer failed
- `catching.auto-catch-nearby`, `collection.auto-spin-stops` — VGP results
- `catching.map-catch` — surface-badge catch phases
- `automation.fail-closed` and `automation.pause-resume` — readiness and
  suspension, so a stop always has a reason on screen
- the rest of the automation families — raids, gyms, gifts, research, buddy,
  evolution, healing, routes, cutscene skip, shundo.

## The diagnostics screen

`DiagnosticsActivity` renders the registry and the board:

- header: implemented capabilities, domains, build version
- status line: live outcome counts, red when any error is recorded
- one section per domain: title, `implemented/total`, and the player job
- one row per capability: status dot, title, automation level, and the latest
  reason when one exists
- recent activity: the last six reports with wall-clock time
- export: plain text to a user-chosen document URI

Export content is a capability list plus outcome lines. It contains no
settings, no coordinates, and no account data; settings export remains a
separate, explicit flow.

Colours are semantic, not decorative: green `ok`, amber `skipped`, red
`error`, blue `active`, grey `no report yet`.

## What this pass deliberately does not do

- Persist status across restarts.
- Report the map, feed, movement, and account families. They have events, but
  they are not wired yet; the next pass adds them with the same translator.
- Add search, filters, or profiles to the screen.
- Retire `RuntimeHealth`; native scheduler health and feature outcomes are
  different questions and should stay different.
- Treat a report as proof the user saw it. A report is what the app attempted
  or observed, not a guarantee about the game screen.

## Next consumers

1. Movement, map, feed, and account families through the same translator.
2. Settings search indexes the same registry instead of a hand-written list.
3. Profiles record which capabilities a preset enables, by id.
