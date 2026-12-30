# Phase 3 — Showcase Intelligence

## Delivered

- **Showcases tab** in `CollectionIntelligenceDialog` uses only verified snapshot fields: species name/dex, form, CP, IVs, size (`XXL`/`XXS`) and the current `inContest` flag.
- **Sections**:
  - Currently entered (`inContest`) — capped list with entry detail sheet via `describeEntry`.
  - Available XXL in storage — verified XXL entries.
  - Available XXS in storage — verified XXS entries.
- **Identification and filtering**: a species/#dex/#entry search field filters all three sections live without resetting on stats ticks; each row opens the full entry description (species, form, CP, IVs, size, traits, candy if supplied).
- **Explicit unknowns**: the screen states that eligibility for future showcases is unknown and not predicted, the showcase category is not known from storage, no score is invented, and nothing is entered automatically. It also notes that `inContest` only means currently entered, not wins or eligibility. Empty sections state clearly when no matching entries exist.
- **No fabricated scores or eligibility**: there is no scoring formula, no predicted placement, no assumed XXL/XXS qualification rules beyond reporting the verified size field, and no automation action.

## Verification

- `CollectionIntelligenceTest.overviewAndTraits` checks `enteredIndices`, `xxlIndices`, `xxsIndices` and entry descriptions from synthetic verified fields.
- 50k stress test exercises `enteredIndices` and related scans on 50,000 rows.
- UI source compiles via the full Java compile check; on-device visual/device behavior is not device-tested (see `REVIEW-FINDINGS.md`).
