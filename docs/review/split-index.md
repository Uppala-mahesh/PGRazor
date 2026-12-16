# PGRazor review index

32 upstream drafts, including 29 new feature branches. Checked against [upstream main](https://github.com/jpitty03/PGRazor/commit/ccbfe82558a75f6eebf00f0aaa5be74bbd2c51e7). Combined draft [#79](https://github.com/jpitty03/PGRazor/pull/79) is closed.

Each new branch passed its focused tests, `python -B tools/check.py`, the preview build and APK signature verification. Test counts include skips. The head commit and changed paths on GitHub matched the local branch. No live gameplay or installation verification was performed on these split branches.

| PR | Scope | Files | Suite run / skipped | GitHub merge status |
|---|---|---:|---|---|
| [#68](https://github.com/jpitty03/PGRazor/pull/68) | Show my gym defenders and estimated coins on return | 22 | Earlier draft | mergeable |
| [#74](https://github.com/jpitty03/PGRazor/pull/74) | Prefer Golden Razz on manually joined raid catches | 17 | Earlier draft | mergeable |
| [#78](https://github.com/jpitty03/PGRazor/pull/78) | Preview a gym list and remind me of the next visit | 15 | Earlier draft | mergeable |
| [#80](https://github.com/jpitty03/PGRazor/pull/80) | Switch the quick menu between an icon grid and a labeled list | 14 | 213 / 3 | mergeable |
| [#81](https://github.com/jpitty03/PGRazor/pull/81) | Track manually confirmed Zygarde Cells per account | 10 | 214 / 3 | mergeable |
| [#82](https://github.com/jpitty03/PGRazor/pull/82) | Show base stats, maximum CP and current moves in feed details | 10 | 214 / 3 | mergeable |
| [#83](https://github.com/jpitty03/PGRazor/pull/83) | Require explicit consent before starting live map sharing | 4 | 213 / 3 | mergeable |
| [#84](https://github.com/jpitty03/PGRazor/pull/84) | Revalidate the cached Auto-Raid lineup with ScrapedDuck | 5 | 213 / 3 | mergeable |
| [#85](https://github.com/jpitty03/PGRazor/pull/85) | Refresh filter choices when reopening PoGoCoordinates | 5 | 213 / 3 | mergeable |
| [#86](https://github.com/jpitty03/PGRazor/pull/86) | Keep missing despawn times unknown across feed searches | 6 | 213 / 3 | mergeable |
| [#87](https://github.com/jpitty03/PGRazor/pull/87) | Bound the refresh interval supplied by a live feed | 5 | 213 / 3 | mergeable |
| [#88](https://github.com/jpitty03/PGRazor/pull/88) | Stop waiting indefinitely for a Shundo catch result | 4 | 213 / 3 | mergeable |
| [#89](https://github.com/jpitty03/PGRazor/pull/89) | Record completed and interrupted route sessions per profile | 14 | 214 / 3 | mergeable |
| [#90](https://github.com/jpitty03/PGRazor/pull/90) | Keep floating panels reachable after resizing or rotating | 10 | 213 / 3 | mergeable |
| [#91](https://github.com/jpitty03/PGRazor/pull/91) | Alert Nearby users to reported Kecleon stops | 12 | 213 / 3 | mergeable |
| [#92](https://github.com/jpitty03/PGRazor/pull/92) | Keep a private Nearby encounter history per profile | 13 | 214 / 3 | mergeable |
| [#93](https://github.com/jpitty03/PGRazor/pull/93) | Use one Favorites library on the map and in the quick menu | 12 | 214 / 3 | mergeable |
| [#94](https://github.com/jpitty03/PGRazor/pull/94) | Import a GPX attachment link from Discord in PokéStop Tours | 7 | 213 / 3 | mergeable |
| [#95](https://github.com/jpitty03/PGRazor/pull/95) | Cache themed CARTO tiles and reuse adjacent zoom levels | 10 | 214 / 3 | mergeable |
| [#96](https://github.com/jpitty03/PGRazor/pull/96) | Restore the Settings scroll position after leaving a section | 4 | 213 / 3 | mergeable |
| [#97](https://github.com/jpitty03/PGRazor/pull/97) | Open running automation controls from the status overlay | 8 | 213 / 2 | mergeable |
| [#98](https://github.com/jpitty03/PGRazor/pull/98) | Record walks with named stops and export GPX | 14 | 214 / 3 | mergeable |
| [#99](https://github.com/jpitty03/PGRazor/pull/99) | Publish dated nest reports and merge personal GPX reports | 27 | 213 / 3 | mergeable |
| [#100](https://github.com/jpitty03/PGRazor/pull/100) | Preview a settings restore and choose the sections to apply | 11 | 213 / 3 | mergeable |
| [#101](https://github.com/jpitty03/PGRazor/pull/101) | Draw optional S2 level 14 and 17 grids on the World Map | 9 | 214 / 3 | mergeable |
| [#102](https://github.com/jpitty03/PGRazor/pull/102) | Browse GO Dex stamp rallies from Tours and Saved GPX | 15 | 214 / 3 | mergeable |
| [#103](https://github.com/jpitty03/PGRazor/pull/103) | Accept map links and search saved places in World Map | 10 | 214 / 3 | mergeable |
| [#104](https://github.com/jpitty03/PGRazor/pull/104) | Search Nearby and recheck selected sightings before travel | 14 | 213 / 3 | mergeable |
| [#105](https://github.com/jpitty03/PGRazor/pull/105) | Give the World Map a full-screen viewport and floating controls | 5 | 213 / 3 | mergeable |
| [#106](https://github.com/jpitty03/PGRazor/pull/106) | Publish Golbat raid updates from the feed service | 4 | 213 / 3 | mergeable |
| [#107](https://github.com/jpitty03/PGRazor/pull/107) | Accept Golbat and Poracle spawn webhooks in the feed service | 3 | 213 / 3 | mergeable |
| [#108](https://github.com/jpitty03/PGRazor/pull/108) | Match Nearby sightings against Smart Hunt rules | 17 | 213 / 3 | mergeable |

## Review notes

- Merge status is relative to the current base. A trial merge of #80 and #82 produced conflicts in README and CHANGELOG. Recheck and rebase remaining branches as changes land, especially the World Map, Nearby and Settings changes.
- #80 and #105 include Android simulation images. The offline 360 × 720 map test measured 336 × 237 before and 360 × 720 after. These images do not confirm live gameplay.
- #81 records manual pickups. #91 alerts on reported sightings. #99 ships an empty nest catalog until maintainers publish reports.
- [Battle requests](https://github.com/Uppala-mahesh/PGRazor/pull/15) remain on the fork pending the defender panel in #68.

## Still outside these upstream drafts

The [integration snapshot](https://github.com/Uppala-mahesh/PGRazor/tree/18fef5522dfbe4ecb63a163e94e8713e15b97002) still has additional route draft recovery, route order comparison, walk resume, detours and itinerary changes, shared GPX publishing, named stop progress, hunting presets and goals, and native runtime fixes. The list above covers submitted work only.
