# Baseline - Phase 0R (2026-12-05)

Session baseline hash: **`13401ab`**. Every audit claim in this pass is "as of
`13401ab`" unless it cites a different commit.

## 1. Version triple

| Fact | Value | Source |
|---|---|---|
| Product version | `0.1.8` | `pgrazor/VERSION` |
| Game profile selected | `0.437.0.json` | `pgrazor/native/schema/game/current.json` |
| Game version / version code | `0.437.0` / `2026110902` | profile + input package |
| Input package | `com.nianticlabs.pokemongo_0.437.0-2026110902_1arch_7b717b2c2f724a2e37e8f308e187da3f_apkmirror.com.apkm` | `pgrazor/input/` |
| Input SHA-256 | `5be1ff372d8a3aa1c9ce9f4014b3825119086feaf71aae6b0538636acafebdd3` | `tools/game_update.py verify-input` |
| Profile expected SHA-256 | `5be1ff372d8a3aa1c9ce9f4014b3825119086feaf71aae6b0538636acafebdd3` | `0.437.0.json` `input_sha256` |
| Protocol frame | `FRAME_VERSION = 28` | `pgrazor/src/dev/pgrazor/NativeRuntimeTransport.java` |
| Action count | `ACTION_COUNT = 60` | same |
| Upstream | `jpitty03/PGRazor` `main` @ `a4bb16a` (v0.3.13, 2026-12-04) | `git remote -v`, `git log` |

The triple is green: the package on disk, the selected profile and the
generated bindings agree at `0.437.0` / `2026110902`.

`verify-input` reported `identity_verified: true`, `gameplay_verified: false`.
The package identity is proven; gameplay compatibility is not. That distinction
matters for every later claim: the bindings are generated from the package, but
no runtime pass has shown the hooks land.

## 2. What the baseline commit changed

Before `13401ab`, `current.json` selected `0.441.0.json` while the only input
package on disk was `0.437.0`. The `0.441.0` profile expects SHA-256
`b96f5ea3509cc9e437553b26e392af01f5b2ae0d9bdda8a58ffa2edaa76c5a35`; that
package is not present. The previous import left upstream's selection in place
and did not reconcile it with the local input.

Commands and exits:

| Command | Exit | Result |
|---|---:|---|
| `py -3.12 -B tools/game_update.py generate --check` (0.441.0) | 0 | `Game 0.441.0: 6 outputs checked` |
| edit `current.json` -> `0.437.0.json` | 0 | profile switched |
| `py -3.12 -B tools/game_update.py generate` | 0 | `Game 0.437.0: 6 outputs generated` |
| `py -3.12 -B tools/game_update.py verify-input <apkm>` | 0 | `identity_verified: true`, `gameplay_verified: false` |
| `py -3.12 -B tools/game_update.py generate --check` | 0 | `Game 0.437.0: 6 outputs checked` |
| `git commit -m "baseline: retarget game profile to 0.437.0 (input-verified)"` | 0 | `13401ab` |

Generated diff: 7 files, +756/-735:

- `pgrazor/native/catch_wait_schema.h`
- `pgrazor/native/game_bindings.h`
- `pgrazor/native/routes_schema.h`
- `pgrazor/native/schema/game/current.json`
- `pgrazor/native/schema/gifts.json`
- `pgrazor/native/schema/routes.json`
- `pgrazor/native/shared_gift_code.h`

This is the only fork-local code change in the tree. Everything else audited
below is upstream-owned: `git diff jpitty/main` contains only analysis files,
`.gitignore` and `AGENTS.md`.

## 3. What survived the import

| Path | State | Use in this audit |
|---|---|---|
| `pgrazor/research/*.md` (10 files) | present | historical analysis, stale by default |
| `pgrazor/research/stubs/` | present | Kotlin/C++ contract sketches, not product code |
| `pgrazor/research/` corpora + zips | present, gitignored | reference evidence for the old tree |
| `work/BUILDLOG.md`, `work/FEATURES.md`, `work/check_contracts.py` | present | process history and contract check |
| `work/INVENTORY/` | present | file/dossier inventory of the imported tree |
| `docs/` analysis-only files | present, untracked | old product/feature analysis |
| `docs/` upstream files | present, upstream | current upstream documentation |

The preserved analysis describes the pre-import frame-23 tree (145 Java files).
The imported tree has 180 Java files under `pgrazor/src/dev/pgrazor` and
`FRAME_VERSION = 28`. The old documents are therefore **knowledge about a tree
that no longer exists**, not evidence about this one. `UI_SPEC.md`,
`CODE_CONTRACTS.md` and `VALIDATION.md` must not be used to grade current code
without re-reading it.

## 4. Upstream delta, frame 23 -> v0.3.13

Merge-base of the old local `3b0c45a` and upstream `a4bb16a` is `c998ed1`
(v0.3.6 era). Targeted diff stat for the location/cooldown/scan/automation
paths:

| File | Lines changed |
|---|---:|
| `pgrazor/native/shared_host.cpp` | 52 |
| `pgrazor/native/vgp_controller.cpp` | 183 |
| `pgrazor/src/dev/pgrazor/Control.java` | 347 |
| `pgrazor/src/dev/pgrazor/Cooldown.java` | 2 |
| `pgrazor/src/dev/pgrazor/GameRoutesController.java` | 141 |
| `pgrazor/src/dev/pgrazor/NativeRuntimeTransport.java` | 31 |
| `pgrazor/src/dev/pgrazor/Pad.java` | 337 |

Commits that moved these paths (selection, newest first): `bd2a3a8` quick menu
gift/shiny rows, slower VGP+ speeds, 30-minute incense, Kiritimati; `b0e9b3d`
sync location across accounts; `bd69110` per-frame native scans, Mateo/EZ
Dailies; `dabf6e3` Nearby (game map + iFlowGo + LivePokeMap); `fce5fa6` EZ
Button Dailies; `e94f9d0` quick controls, teleport clipboard prefill; `03ccdfc`
proximity pocket mode; `77ce0e7` Autowalk through Settings/menu/Shiny Scanner;
`cf41f14` resume timed-out requests, raid/Rocket catches count toward cooldown;
`3e8632a` PokéStop Tour + IV badge; `6ae16bc` less per-frame work; `ff100d3`
Auto Max + VGP+ auto off/on; `ddc45de` Auto Rocket; `8c1adb6` joystick 1.5 s
center long-press lock; `11a1d8f` Dynamax/Gigantamax, Favorites, skip teleport
confirmation; `74a34f9` Auto Rocket/Keep shadow.

The frame-23 -> 28 delta is large enough that any prior belief about a
specific line is dead until re-read. The audit below re-read the location,
cooldown, speed, provider, scan, transfer and root paths at `13401ab`.

## 5. What the previous import got wrong

1. **It left the profile pointed at a package that is not here.** `current.json`
   selected `0.441.0` while the only input is `0.437.0`. Fixed in `13401ab`.
2. **It preserved analysis without marking it stale inside the analysis.** The
   BUILDLOG note is not enough; `UI_SPEC.md`, `CODE_CONTRACTS.md` and
   `VALIDATION.md` still read as if they describe the product. They describe
   frame 23.
3. **It carried a product claim that did not match the local build.** The
   imported upstream targets 0.441.0; the local input is 0.437.0. Both can be
   true of different trees, but not of one build. The local triple is 0.437.0.
4. **It repeated the old dossier's description of the product as
   closed-source.** The upstream repository is public; the dossier was
   corrected, but the error shows the old analysis was not re-checked against
   the import.
5. **It left the detection rules untested against frame 28.** The first pass
   below shows that most of the rules the old dossier treats as design
   requirements are absent or violated in the current code. That is not a
   regression introduced by the import; it is a gap the old documents did not
   measure.

## 6. Exit condition

- Hash: `13401ab`.
- Working triple: `0.1.8` / game `0.437.0` / version code `2026110902` /
  profile `0.437.0.json` / frame `28` / 60 actions.
- Change list: the seven generated files above; the only fork-local commit.
- Prior beliefs reset to **RE-READ**: all line-level claims in
  `pgrazor/research/*.md` about location, cooldown, speed, provider, scan,
  transfer and root.
