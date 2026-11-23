# In-Game Feature Matrix

Status: product-discovery draft  
Scope: PGRazor, PGS Delta, PGS rhGEK, Rasiel  
Method: static source/DEX/native/asset inspection; no APK execution, login, or server contact

This is not a cheat-development guide. It is a comparison of user-facing
capabilities and the product decisions behind them. Native strings prove that
code paths exist; they do not prove that a feature is exposed, reliable, or
usable.

## How to read the evidence

| Tag | Meaning |
|---|---|
| `S` | Source-verified in the PGRazor repository |
| `D` | DEX-verified in a decompiled class |
| `N` | Native-string evidence (capability inferred, UI not verified) |
| `A` | Asset/UI evidence (tab, icon, label) |
| `R` | Remote component; not present locally, behavior inferred |
| `—` | Not found in the inspected build |
| `?` | Opaque or unverified |

Coverage is evidence of implementation, not a quality claim. A feature can be
present and still be unreliable, unsafe, or hard to discover.

## The seven player jobs

Players do not ask for “auto-transfer keep masks.” They ask:

1. **“Put me where I want to be.”** — teleport, walk, routes, map.
2. **“Catch what matters.”** — manual/auto catch, filters, shundo/hundo.
3. **“Collect without babysitting.”** — spins, quests, gifts, buddy, eggs.
4. **“Don’t lose what I earned.”** — transfer protection, inventory, healing.
5. **“Win the fight.”** — raids, gyms, Rocket, PvP, teams.
6. **“Tell me what happened.”** — status, logs, errors, diagnostics.
7. **“Keep my account and settings safe.”** — accounts, cooldown, update,
   backup, recovery.

Every feature below belongs to one of those jobs. That is the human map; the
tables are the implementation map.

## 1. Movement and navigation

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Virtual joystick | Walk without touching the map | S | N | N | A | Manual | Camera-relative option in PGRazor |
| Map tap behavior | Choose walk vs teleport | S | N | ? | A | Manual | Per-pin actions in PGRazor |
| Teleport to coordinates | Jump to a precise point | S | N | N | A | Manual | Cooldown estimate before jump |
| Teleport to saved place | Revisit a known point | S | N | ? | A | Manual | Favorites/saved places |
| Curated hotspots | Discover useful locations | S | N | ? | A | Manual | 14 curated PGRazor hotspots |
| Last location | Resume where you stopped | S | N | ? | ? | Auto | Persistence requirement |
| GPX import | Follow a recorded path | S | N | ? | A | Auto | File-based route |
| GPX playback | Walk a route automatically | S | N | ? | A | Auto | Looping and speed control |
| Custom route builder | Chain stops/gyms | S | N | ? | A | Auto | Route discovery/selection |
| In-game Routes | Walk official Routes | S | N | ? | A | Auto | Wait for each reward |
| Route reward wait | Avoid skipping rewards | S | N | ? | ? | Auto | State-machine dependency |
| Speed control | Match a safe walking speed | S | N | ? | A | Config | Must interact with cooldown |
| Cooldown timer | Know when a jump is safe | S | N | N | A | Config | Local estimate, not server truth |
| Cooldown-aware teleport | Block unsafe jumps | S | N | N | ? | Auto | Safety-critical |
| Remote gym travel | Reach a gym for feeding/battle | S | N | N | A | Assist | Bounded batch |
| Place search | Find a location by name | S | N | ? | A | Manual | Map dependency |
| Nearby layers | See stops/gyms/raids/quests | S | N | ? | A | Manual | POI refresh |
| Map gestures | Pan/zoom/inspect | S | N | ? | A | Manual | Projection correctness |
| Map tile cache | Keep the map usable | S | N | ? | ? | Auto | Bounded memory/disk |
| Per-account location | Keep accounts separate | S | N | ? | A | Auto | Identity boundary |

## 2. Catching

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Manual catch | Throw when I choose | S | N | N | A | Manual | Baseline |
| Quick catch | Skip the catch animation | S | N | N | A | Assist | Encounter control |
| Auto-throw in encounter | Throw without tapping | S | N | N | A | Auto | Ownership/pause rules |
| Map catch | Catch a tapped Pokémon | S | N | ? | A | Assist | No encounter screen |
| Auto-catch nearby | Catch while moving | S | N | N | A | Background | VGP/VGP+ |
| Ball selection | Use the right ball | S | N | N | A | Config | Red-ball-only default in VGP |
| Berry selection | Use the right berry | S | N | N | A | Config | Encounter priorities |
| Throw rating | Aim for better throws | S | N | N | A | Assist | Curve/excellent |
| Curveball | Improve catch odds | S | N | N | A | Assist | Throw policy |
| Catch chance | See estimated odds | S | N | ? | A | Config | UI/IV dependency |
| IV display | Decide whether to keep | S | N | N | A | Config | Overlay |
| Shiny check | Avoid losing a shiny | S | N | N | A | Auto | Protection rule |
| Encounter scanner | See what is nearby | S | N | ? | A | Manual | Feed/map dependency |
| Catch filter | Catch only what I want | S | N | N | A | Config | Species/IV/size |
| Flee/retry policy | Handle failed throws | S | N | N | ? | Auto | Uncertainty handling |
| Uncertain outcome pause | Never retry a maybe-catch | S | N | N | ? | Auto | Safety-critical |
| Raid bonus catch | Catch after a raid | S | N | N | A | Assist | Raid integration |
| Research encounter catch | Clear research encounters | S | N | N | A | Auto | Quest integration |
| GO Safari Ball | Use event-specific balls | S | N | ? | ? | Config | Event policy |
| Shiny-lock protection | Never transfer a shiny | S | N | N | A | Auto | Transfer boundary |

## 3. Collection and daily loops

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Auto-spin stops | Keep items stocked | S | N | N | A | Background | Radius/ownership |
| Spin radius | Avoid unsafe range | S | N | N | A | Config | Cooldown interaction |
| Quest claim | Claim completed research | S | N | N | A | Auto | Research service |
| Quest delete | Remove unwanted tasks | S | N | N | A | Auto | Filter policy |
| Quest encounter | Catch waiting encounters | S | N | N | A | Auto | Encounter ownership |
| Gift send | Clear gift inventory | S | N | N | A | Auto | Friend eligibility |
| Gift open | Collect friend items | S | N | N | A | Auto | Bag-space handling |
| Sticker attach | Use owned stickers | S | N | ? | A | Config | Optional |
| Friend management | Choose recipients | S | N | ? | A | Config | Eligibility rules |
| Buddy feed | Raise buddy mood | S | N | N | A | Auto | Reserve-aware |
| Buddy pet/snapshot | Complete buddy tasks | S | N | N | A | Auto | Menu-open behavior |
| Buddy swap | Switch active buddy | S | N | ? | A | Assist | Policy |
| Egg incubation | Use free incubators | S | N | N | A | Auto | Unlimited-only default |
| Incubator selection | Pick shortest/longest | S | N | ? | A | Config | Distance policy |
| Daily incense session | Hunt during one walk | S | N | ? | A | Assist | Timed session |
| Galarian bird watch | Watch loaded spawns | S | N | ? | A | Assist | Manual catch handoff |
| Item pickup | Collect rewards | S | N | N | A | Auto | Inventory boundary |
| Event boxes | Open visible map boxes | S | N | ? | ? | Auto | Events screen |
| Quick spin | Spin a stop without the full animation | S | N | ? | A | Assist | Readiness-gated; local only |

## 4. Inventory, transfer, and progression

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| IV display | Judge a Pokémon quickly | S | N | N | A | Config | Overlay |
| Transfer rules | Keep what matters | S | N | N | A | Config | Rule engine |
| Keep favorites | Never transfer favorites | S | N | N | A | Auto | Hard rule |
| Keep shiny | Never transfer shiny | S | N | N | A | Auto | Hard rule |
| Keep legendary/mythical | Protect rare species | S | N | N | A | Auto | Hard rule |
| Keep XXS/XXL | Protect size collection | S | N | N | A | Auto | Size rule |
| Keep PvP IV | Protect league spreads | S | N | N | A | Auto | PvP data dependency |
| Custom species keep | Protect a personal list | S | N | N | A | Config | User list |
| Auto-transfer | Clear low-value catches | S | N | N | A | Auto | Exact-ID safety |
| Mass transfer | Bulk cleanup | S | N | N | A | Assist | Confirmation |
| Batch evolution preview | See what will evolve | S | N | N | A | Assist | Tagged batch |
| Batch evolution | Evolve many at once | S | N | N | A | Auto | Cutscene skip |
| Evolve-transfer | Evolve then transfer | S | N | ? | A | Auto | Rule interaction |
| Smart healing | Use potions efficiently | S | N | N | A | Auto | Battle prep |
| Item discard | Keep bag under control | S | N | N | A | Config | Stock + new items |
| Bag cleanup | Apply keep caps | S | N | N | A | Auto | Inventory scope |
| Tags/categories | Organize a collection | S | N | ? | A | Config | UI/search |
| PvP rank | See league usefulness | S | N | ? | A | Config | PvP snapshot |

## 5. Battles

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Rocket battle assist | Beat grunts | S | N | N | A | Assist | Manual/auto boundary |
| Shadow encounter | Catch the shadow Pokémon | S | N | N | A | Assist | Encounter integration |
| Rocket mini-game | Handle the starter mini-game | S | N | N | A | Auto | “No mini-game” policy |
| Gym battle | Fight a gym | S | N | N | A | Assist | Team/health |
| Gym defender deploy | Fill an open slot | S | N | N | A | Auto | Tagged defender |
| Gym feeding | Feed own defenders | S | N | N | A | Auto | Berry reserve |
| Raid battle | Join and fight | S | N | N | A | Assist | Lobby wait |
| Auto-raid | Find/travel/fight a raid | S | N | N | A | Auto | Player threshold |
| Raid lobby wait | Avoid starting alone | S | N | N | A | Auto | Configurable |
| Remote gym | Feed/battle from afar | S | N | ? | A | Assist | Travel/cooldown |
| Dynamax/Max | Max battles | S | N | N | A | Assist | Team policy |
| PvP | Player battles | S | N | N | A | Assist | Team/seat |
| Counter teams | Pick effective attackers | S | N | N | A | Config | Metadata dependency |
| Dodge policy | Avoid charged moves | S | N | ? | A | Assist | Timing |
| Smart healing | Heal before battle | S | N | N | A | Auto | Potion/revive mix |
| Battle automation master | Stop all battle helpers | S | N | N | A | Config | Global gate |

## 6. Hunting and feeds

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Shundo sniper | Teleport to a 100% shiny | S | N | N | A | Auto | Experimental |
| Hundo hunt | Find perfect-IV spawns | S | N | N | A | Assist | Feed dependency |
| Shiny hunt | Find reported shinies | S | N | N | A | Assist | Feed dependency |
| IV feed | See reported Pokémon | S | N | ? | A | Manual | LivePokeMap/other |
| Spawn feed | See what is nearby | S | N | ? | A | Manual | Filtering |
| Raid feed | Find raids | S | N | ? | A | Manual | Map integration |
| Quest feed | Find quests | S | N | ? | A | Manual | POI integration |
| Gym feed | Monitor gyms | S | N | ? | A | Manual | Team/defender |
| Species filter | Hide noise | S | N | ? | A | Config | Feed UI |
| Distance filter | Keep hunts local | S | N | ? | A | Config | Map/cooldown |
| Cooldown-aware hunt | Do not jump too fast | S | N | N | ? | Auto | Safety-critical |
| LivePokeMap | Use a paid feed | S | — | — | A | Manual | User subscription |
| PoGoCoordinates | Discord/guest feed | S | — | — | A | Manual | External service |
| Discord sign-in | Authenticate to a feed | S | — | — | A | Manual | Account boundary |
| Guest feed | Browse without login | S | — | — | A | Manual | Capability |
| Map pin actions | Walk/teleport from a report | S | N | ? | A | Manual | Map bridge |

## 7. Accounts and identity

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Multi-account | Keep separate identities | S | N | ? | A | Config | Profile store |
| Account switch | Change account safely | S | D | ? | A | Assist | Logout/login transaction |
| Remembered accounts | Avoid retyping | S | D | ? | A | Config | Vault/journal |
| Google OAuth | Sign in with Google | S | D | ? | D/R | Manual | Custom OAuth in PGS/Rasiel |
| Token storage | Persist sessions securely | S | D | ? | D/R | Auto | Keystore |
| Profile isolation | Separate settings/location | S | N | ? | A | Auto | Per-profile paths |
| Per-account settings | Different behavior per account | S | N | ? | A | Config | Namespacing |
| Per-account location | Different last location | S | N | ? | A | Auto | Session boundary |
| Logout/login | Switch cleanly | S | D | ? | A | Assist | Game wrapper |
| Session recovery | Survive a crash | S | D | ? | A | Auto | Journal replay |
| Root/non-root mode | Choose install model | S | — | — | — | Config | PGRazor root module |
| Premium/license | Gate paid features | — | D | N | R | Config | PGS/Rasiel |
| Signature identity | Make the repack look official | — | D | ? | — | Auto | PGS `SignatureMock` |

## 8. Map, UI, and observability

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Quick menu | Reach features fast | S | N | N | A | Manual | R launcher |
| Draggable overlay | Put controls where I want | S | N | N | A | Manual | Persisted positions |
| Joystick style | Match my hand | S | N | ? | A | Config | Size/position |
| Themes | Light/dark comfort | S | ? | ? | A | Config | UI system |
| Overlay scaling | Fit my screen | S | ? | ? | A | Config | Density |
| Hide overlay | Make the game look stock | S | N | N | A | Config | Privacy/visual |
| Battery mode | Reduce graphics load | S | N | ? | A | Config | Performance |
| Local time | Know the spoofed local time | S | N | ? | A | Config | Clock overlay |
| Notifications | Know when something happens | S | N | ? | A | Config | Android notifications |
| Logs | See what happened | S | N | N | A | Config | Event log |
| Diagnostics | Explain failures | S | N | N | A | Config | Foundation gap |
| Export/import settings | Move a setup | S | N | ? | A | Config | JSON backup |
| Settings search | Find a toggle | — | ? | ? | A | Config | PGRazor gap |
| Profiles | Save complete setups | — | ? | ? | A | Config | PGRazor gap |
| Event screen | See current events | S | ? | ? | A | Manual | Boxes/events |
| Parent-off gating | Prevent accidental automation | S | ? | ? | ? | Config | Safety |
| Redacted log export | Share diagnostics safely | S | ? | ? | ? | Config | Security |
| Cutscene skip | Never watch the same animation twice | S | N | N | A | Assist | Suppresses cutscene and result screens |

## 9. Automation orchestration

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Master automation switch | Stop everything now | S | N | N | A | Config | Global gate |
| Per-feature toggles | Choose what runs | S | N | N | A | Config | Too many without status |
| Pause/resume | Stop without losing state | S | N | N | A | Auto | State machine |
| Ownership rules | One feature owns an action | S | N | N | A | Auto | Prevent double-catch |
| Cooldown gate | Never act too fast | S | N | N | A | Auto | Safety-critical |
| Fail-closed | Stop on uncertainty | S | N | N | A | Auto | Trust boundary |
| Error reason | Tell me why it stopped | S | N | N | A | Config | Diagnostics gap |
| Status overlay | See current activity | S | N | N | A | Config | At-a-glance |
| Background behavior | Keep working in background | S | N | N | A | Config | Lifecycle |
| Startup grace | Do not act during load | S | N | N | A | Auto | 1,500 ms |
| Session recovery | Resume after restart | S | N | N | A | Auto | Persistence |
| Schedule | Run at a time | S | N | ? | A | Config | Daily loops |
| One request at a time | Avoid overlapping actions | S | N | N | A | Auto | Concurrency |
| Uncertain outcome pause | Never retry a maybe | S | N | N | A | Auto | Data correctness |

## 10. Update, recovery, and release

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Version/build info | Know what I run | S | D | N | A | Config | Local drift in PGRazor |
| Update check | Get a newer build | — | D | N | R | Config | PGS/Rasiel |
| APK download | Install an update | — | D | N | R | Auto | DownloadManager |
| SHA-256 verify | Reject corrupt updates | S | D | ? | R | Auto | PGS hash-only |
| APK signature verify | Reject wrong signer | S | — | ? | R | Auto | PGS gap |
| Rollback/floor | Prevent downgrade | S | D | ? | R | Auto | PGS release floor |
| Premium delivery | Deliver paid content | — | D | N | R | Config | PGS |
| Crash recovery | Recover after a crash | S | D | ? | A | Auto | Journal/vault |
| Restart | Apply a switch | S | — | ? | A | Assist | Separate process |
| Backup/restore | Move a setup | S | D | ? | A | Config | Export/import |
| Feature flags | Turn features on remotely | S | N | ? | R | Config | PGRazor mode flags |
| Remote config | Change behavior without update | — | D | ? | R | Config | Trust boundary |
| Telemetry | Understand failures | S | N | ? | R | Config | Privacy |
| Log export | Send a report | S | ? | ? | A | Config | Redaction |

## What the matrix says

### 1. The feature sets are converging

All four products cover the same core loops: movement, catching, transfer,
inventory, battles, accounts, map/feed, UI, update. The differences are mostly
*automation depth*, *integration quality*, and *trust model*.

### 2. PGRazor has the broadest visible feature vocabulary

PGRazor’s source exposes 35 user-facing guides across movement, catching,
automation, inventory, battles, interface, feeds, and accounts. It also has the
clearest separation between Java control plane, native hosts, and UI.

### 3. PGS Delta is the richest native automation engine

Its 10.5 MB `libpgspayload.so` contains operational strings for auto-catch,
auto-spin, auto-transfer, auto-discard, auto-heal/revive, quests, gifts,
buddy, eggs, gyms, raids, Rocket, PvP, routes, map/POI, accounts, premium,
and update. The strings are evidence of capability, not proof of a polished
UI. Its Java layer adds OAuth, encrypted token storage, map UI, signature
spoofing, and a hash-only updater.

The exact split is worth knowing, because it explains the product’s character.
Counting DEX class definitions:

| DEX | Classes | Contents |
|---|---:|---|
| `classes.dex` .. `classes3.dex` | 7,488 each | Stock Pokémon GO code, carried over |
| `classes4.dex` | 3 | `com.pgs.sig` — `NianticCert`, `SigPolicy`, `SignatureMock` |
| `classes5.dex` | 13 | `com.pgs.gauth` OAuth + `ProtectedTokenStore`, `com.pgs.security.PlatformServices` |
| `classes6.dex` | 19 | `com.pgs.mapui` — map overlay, tile source, file picker, `ApkUpdater`, `ApkVerify`, premium delivery |

So **35 Java classes** carry the entire visible product surface — identity,
login, map, update — and every gameplay feature lives in the 10.5 MB native
payload. That is a deliberate division: Java for UI and platform plumbing,
native for game interaction. It keeps the Java layer auditable and pushes all
feature behavior, and all feature risk, behind a symbol table.

### 4. PGS rhGEK is a native monolith

It has no mod DEX: its three DEX files are the game’s own code (7,488 class
definitions, byte-for-byte the same class and method counts as the stock
carried in PGS Delta, differing only in checksum and three string-pool
entries). All modification is outside the Java layer. A 38.9 MB `libmain.so`
contains a large `.data` section and an embedded ELF, plus Dobby, Mapbox,
OAuth/token/update/premium strings. The feature surface is opaque compared
with PGS Delta. This is the “one giant binary” architecture: fast to ship,
hard to audit and maintain.

Read the other way, that is a finding about the *mod itself*: rhGEK adds zero
Java classes and still delivers a broad feature set. The two PGS builds prove
that the gameplay layer does not need a large Java footprint — which is
exactly why the Java layer is where a trustworthy product should put its
control, and the native layer should stay as small as it can.

### 5. Rasiel is a remote-controlled menu

Its local assets expose tabs for accounts, bag, battle, buddy, catch, hunt,
logs, move, tasks, and transfer, plus movement icons (`mv_*`), feed tiers,
quick actions (`r_*`), and a clock widget. The actual menu logic is in a
downloaded `menu.dex`; the APK is a bootstrapper. That gives a small local
attack surface but a large remote trust boundary.

## The human view

### Feature count is not value

A player does not feel “84 toggles.” They feel:

- “It caught the thing I wanted.”
- “It stopped when I needed it to.”
- “It did not transfer my shiny.”
- “It told me why it stopped.”
- “It did not get me soft-banned.”
- “It started in under two seconds.”

Every toggle adds a state permutation. Reliability falls faster than perceived
power rises. The best product is not the one with the most features; it is the
one whose features are **legible, safe, and recoverable**.

### The automation ladder

1. **Manual** — the player taps.
2. **Assist** — the app suggests or performs one step.
3. **Auto** — the app performs the loop.
4. **Background** — the app performs the loop while the player does something
   else.

Each step up the ladder requires one more foundation capability: ownership,
state, cooldown, failure handling, and observability. Adding automation without
those is how “smart” features become account risks.

### Users remember exceptions, not averages

A 99% auto-transfer success rate is irrelevant if the 1% is a shiny. Trust is
built by hard rules, not probabilities:

- never transfer a shiny
- never retry an uncertain catch
- never teleport past cooldown
- never act before the session is ready
- never hide a failure

### Progressive disclosure

The same product should serve three users:

- **Basic:** joystick, map, catch, cooldown.
- **Automation:** VGP, transfer rules, routes, quests, gifts.
- **Expert:** native hosts, feeds, accounts, diagnostics, profiles.

Do not show the expert surface to a new user. Do not hide the status from an
expert.

## Foundation features the feature list depends on

These are not “nice to have”; they are what makes the in-game features
trustworthy.

1. **Feature registry** — one machine-readable list of every feature, its
   state, owner, dependencies, and evidence level.
2. **Diagnostics panel** — current activity, last error, reason, cooldown,
   account, native health, and redacted export.
3. **One automation state machine per domain** — catch, spin, transfer,
   route, battle, account. One owner per action.
4. **Settings search and profiles** — 80 toggles are unusable without search
   and saved setups.
5. **Cooldown and safety gate** — a single source of truth for “may I act?”
6. **Device evidence** — a feature is not done because it compiles; it is done
   when a real device shows the expected result and the failure path.
7. **Update integrity** — signature verification, version floor, rollback,
   and a visible version identity.
8. **Security boundaries** — no remote code execution, no credential
   interception, no hidden overlay, no whole-storage FileProvider.

## What to build, what to defer, what to avoid

### Build now

- Diagnostics + feature registry (read-only first).
- Settings search, profiles, import/export.
- Version identity: one source of truth.
- Preview/onboarding polish.
- Per-feature status and error reasons.

### Build next

- Catch/spin/transfer as one reliable state machine.
- Journey domain: map + walk + route + cooldown.
- Accounts/session hardening.
- Device test harness.

### Defer

- More battle automation.
- Full feed/map suite.
- Multi-account at scale.
- Root/Zygisk distribution.
- Advanced hunting workflows.

### Avoid

- Remote code loading.
- Anti-cheat evasion.
- Credential interception or token theft.
- Hidden overlays or misleading permissions.
- Feature toggles without status or recovery.

## Product thesis

PGRazor should not try to win on “most features.” It should win on:

> **The trustworthy automation cockpit: every feature is visible, every action
> has an owner, every failure has a reason, and every dangerous action has a
> hard stop.**

That thesis fits the source-first architecture and the learning goal. It also
gives a clear “no” to features that add power without legibility.

## Next three passes

1. **Pass A — Feature registry + diagnostics.** Make the existing feature
   surface observable before adding more.
2. **Pass B — Catch/spin/transfer state machine.** One reliable automation
   loop with pause, ownership, uncertainty, and status.
3. **Pass C — Journey domain.** Map, walk, route, and cooldown as one coherent
   workflow.

## Open questions

- Which PGS Delta native features are actually exposed in its UI? We have
  strings, not a UI map.
- What is inside the rhGEK embedded ELF, and is `libhela.so` loaded or just a
  string?
- Which Rasiel menu features exist only in the remote `menu.dex`?
- Which PGRazor features are device-verified versus source-only?
- Do we want a “basic / automation / expert” mode split, or a single surface
  with progressive disclosure?
- Is the product target a daily driver, a learning lab, or a feature leader?
  The matrix supports all three, but the roadmap must choose one.
