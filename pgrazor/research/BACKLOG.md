# Backlog - Phase 3R (2026-12-05)

Baseline: `13401ab`. Ordered by account risk first, then cost. Every row has a
merge strategy and a rollback note. Nothing here is a UI redesign; the UI work
is explicitly blocked until the location path is safe.

## 1. Strategy key

- **private-fix-now**: fork-local patch, small and testable, carried as its own
  commit. Upstream-owned file, so it is a merge liability; keep the diff
  minimal and send a PR when the shape is stable.
- **topic-branch PR**: upstream-owned and large enough to need review. Develop
  on a topic branch, keep it rebased, open a PR; do not carry it locally long
  term.
- **wait**: blocked on a product decision or upstream work; do not patch yet.

## 2. Ordered backlog

| Rank | Item | Risk | Cost | Strategy | Rollback |
|---:|---|---|---|---|---|
| 1 | A-01 single cooldown gate | critical | M | private-fix-now + PR | revert gate commit; gate is additive |
| 2 | A-02 speed cap + acceleration | critical | S | private-fix-now + PR | revert clamp commit |
| 3 | A-03 transfer queue + delay | high | M | private-fix-now behind flag + PR | set flag off; queue is additive |
| 4 | A-04 provider identity | high | S | private-fix-now + PR | revert one-file change |
| 5 | A-05 hiding chain docs/attestation | high | S | private-fix-now (docs) | revert doc commit |
| 6 | A-07 restore/import gate | medium | S | private-fix-now (with #1) | revert with #1 |
| 7 | A-09 route controller bypass | medium | S | private-fix-now (with #1) | revert with #1 |
| 8 | A-10 automation gate | medium | S | private-fix-now (with #1) | revert with #1 |
| 9 | A-11 history recall gate | medium | S | private-fix-now (with #1) | revert with #1 |
| 10 | A-08 teleport dialog deny path | medium | S | private-fix-now (after #1) | revert dialog commit |
| 11 | A-12 accuracy model | medium | S | private-fix-now + PR | revert one-file change |
| 12 | A-14 cadence jitter | medium | S | private-fix-now + PR | revert one-file change |
| 13 | A-16 restore speed clamp | low-medium | S | private-fix-now (with #2) | revert with #2 |
| 14 | A-15 cooldown history model | medium | M | topic-branch PR | revert + clear gate state |
| 15 | A-13 terrain altitude | medium | M | topic-branch PR | revert one-file change |
| 16 | A-06 scan envelope | medium | M | topic-branch PR / wait | revert constants |

## 3. What must land before any UI work

The following touch the location path and must land first:

1. A-01 gate (including A-07, A-09, A-10, A-11 call sites).
2. A-02 cap and acceleration (including A-16 restore clamp).
3. A-04 provider identity.
4. A-08 dialog deny path, because the dialog is the user-facing surface of the
   gate; changing the UI before the gate exists would encode the wrong
   behaviour twice.

A-12, A-13 and A-14 are one-file synthetic-fix changes and can land in the same
window, but they do not block UI work by themselves. A-03 and A-05 do not block
UI work; A-03 is automation, A-05 is installer docs.

## 4. Item notes

### 1. A-01 single cooldown gate

Implement one gate object with `check(from, to, now)` returning allow / delay /
deny. Make `Control.teleport`, `walkTo`, `walkRoute`, `startAutoWalk`,
`GameRoutesController.issueWalk`, `LocationState.restoreStationary` and
`Cooldown` history recall call it. No position write may bypass it. Add a test
that enumerates the mutation sites and fails if one is added without a gate
call. This is the spine; do not split it into per-surface checks.

### 2. A-02 speed cap and acceleration

One constant for 9.3 km/h, used by `MotionEngine.speed`, `Control.cycleWalkSpeed`,
`OneShotAutomation`, settings import and `LocationState`. Remove the 16/30
presets. Add the 1.5 m/s² ramp in `MotionEngine.step`; keep teleport as a jump
that the gate handles, not as a "speed" value.

### 3. A-03 transfer queue

Add a queue above `transfer_execution`, batch size 10-20, measured delay
between batches. Keep the single-slot lifecycle and the 10 s timeout. Put it
behind a setting so it can be disabled without a revert. Do not add a sleep to
the hook; schedule the next batch on the existing host loop.

### 4. A-04 provider identity

Carry the last real provider name from the callback into the periodic delivery
state. Do not hardcode `"fused"`. If no callback has fired, skip the tick or
use the platform default once, not a constant forever.

### 5. A-05 hiding chain

Document Magisk/KernelSU/APatch -> Zygisk Next/NeoZygisk -> DenyList + Shamiko
+ PIF, per manager, and add a build/install check that records the chain state.
This is docs and installer only; no gameplay merge risk.

### 6-9. A-07, A-09, A-10, A-11

All are call-site changes for A-01. Keep them in the same commit as the gate or
in a directly following commit so the "0 gates" count cannot regress. Add the
call sites to the enumeration test.

### 10. A-08 dialog deny path

After the gate exists, make the dialog show the gate decision and offer wait or
cancel. `Skip teleport confirmation` may suppress the dialog, never the gate.
Do not let the dialog own the cooldown logic.

### 11. A-12 accuracy

Use the real callback's accuracy when present; otherwise 5-7 m stationary and
8 m moving with small variation. Derive from speed/provider, not a per-fix
random.

### 12. A-14 jitter

Schedule the next tick with ±20% jitter around the base period. Let the
provider callback drive delivery when it fires; the periodic tick is a
fallback, not the only clock.

### 13. A-16 restore clamp

Clamp restored/imported speed to 9.3 and rewrite out-of-range saved values.
This is part of A-02, not a separate design.

### 14. A-15 history model

Decide whether a teleport resets the cooldown or is recorded as a movement
event. The gate needs a complete timeline; the gameplay-only history is not
enough. This is a design change and needs a topic branch.

### 15. A-13 terrain altitude

Needs a terrain source. If none is available offline, carry the last real
altitude and add ±2 m noise; do not invent a constant. Topic branch because the
data source is a design decision.

### 16. A-06 scan envelope

First decide whether 80 m shiny scanning is a product requirement. If yes,
amend the checklist rule with evidence; if no, move to 20 m base / 200 m max /
200 results and read the game's minimum refresh. The 1000 km feed search is a
separate product decision and should be documented as such.

## 5. Merge policy

Upstream is pushing daily. Every private fix must be:

- one topic per commit, with the rule ID in the message;
- covered by a test that fails before the fix and passes after;
- free of unrelated formatting, so a rebase is mechanical;
- documented in `work/BUILDLOG.md` with the command and exit code.

A local patch to an upstream-owned file is a merge liability. When a fix is
stable, open a PR with the test and the rule citation; if upstream takes it,
drop the local commit at the next import. Do not accumulate a private fork of
the location path.

## 6. Rollback notes

- A-01/A-07/A-09/A-10/A-11: one commit; revert restores the direct writes. No
  data migration. If the gate writes state, clear that state on revert.
- A-02/A-16: one commit; revert restores 30 km/h. No data migration.
- A-03: flag off is the rollback; no revert needed.
- A-04/A-12/A-13/A-14: one-file changes; revert is clean.
- A-05: docs only; revert is clean.
- A-06: constants; revert is clean. If the rule is amended instead, keep the
  amendment commit.
- A-15: gate state schema; revert requires clearing the state file. Document
  the file path before shipping.
