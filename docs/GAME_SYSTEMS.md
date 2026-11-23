# Pokémon GO systems baseline (0.435.2)

This is the ground truth the atlas measures against: what the real game offers, what it
costs, what it limits, and which parts a client can actually see. It is written for the
person designing automation, not for a player looking for tips.

**Evidence.** The stock-game screenshots in `apks/pgo_original/` (24 images) and the
game's own English string table decoded from `assets/text/i18n_en-us.jgz` in the 0.435.2
build (43,327 keys). Quoted keys are from that table. No stock APK was available for
disassembly, and nothing here was executed or contacted. Where a number is community
knowledge rather than a client string, it is marked **[community]**.

**Scope.** Systems the four clients interact with. Not a full game guide: no Pokémon
lists, no event calendar, no raid boss tables.

---

## 1. The loop and the map

The map is the product. Everything else is a modal opened from it.

| Object | What it is | Player action | Automation surface |
|---|---|---|---|
| Wild spawn | A Pokémon at a spawn point, usually for 30 minutes **[community]**; incense and event spawns differ | Tap, catch | Detect, filter, encounter, throw, flee |
| PokéStop | Spinnable point, 5-minute cooldown **[community]** | Spin Photo Disc for items, field research, stickers | Detect, spin, read reward, route to next |
| Gym | Team-owned point with defenders and raids | Battle, deploy, feed berries, spin, raid | Detect team/slots/motivation, deploy, feed, attack |
| Power Spot | Temporary Max Battle location | Collect Max Particles, start Max Battle | Detect, collect, battle, chain |
| Route | A user-created walking line with a start and end | Follow, create, rate | Detect nearby, start, walk, complete |
| Showcase | A contest stop for a chosen Pokémon | Enter, score by size | Detect, enter, claim |
| Rocket stop / balloon | Team GO Rocket encounter | Battle grunt/leader, rescue Shadow Pokémon | Detect, battle, purify |
| Raid egg / raid | Timed gym event | Join lobby, battle, catch boss | Detect tier/boss, lobby count, join, catch |
| Lure / incense | Temporary spawn modifier | Walk or sit to attract spawns | Trigger, walk pattern, count spawns |
| Friend / gift | Social object, not on the map | Send/open gifts, trade, battle | Open, send, track friendship |

The core loop is **move → encounter → catch → appraise/transfer → spend resources →
repeat**, with spins and research feeding the resource side and raids/Max Battles/Gyms
feeding the battle side.

### The three distances

1. **Real distance** — what Adventure Sync and egg hatching count, derived from phone
   step/location data.
2. **In-game distance** — what the client reports for buddy candy, eggs, and routes.
3. **Synthetic distance** — what a location mod injects. The game cannot tell the
   difference at the API boundary; Niantic's server-side plausibility checks can.

Automation that moves the player is therefore not "walking the character"; it is
**choosing a synthetic position and speed that the client will report as movement**.
Everything about cooldowns, route completion, and egg distance follows from that.

---

## 2. Time, resets, and the cooldown myth

- **Daily reset** is local midnight for most counters: gifts, special trades, raid pass,
  research stamp, buddy swap, route bonuses, Max Particle daily cap.
- **Weekly challenges** run on a weekly boundary from the Social tab
  (`feature_weekly_challenges_name`).
- **Streaks** (catch, spin, research) are separate counters with their own UI.
- **Despawn** is per-spawn, not global. A feed that shows a 90-second timer is guessing or
  reading the client's spawn timer; both can be wrong after a relog.

**Cooldown is not a game mechanic.** The 0.435.2 string table contains no teleport
cooldown; the only "cooldown" strings are buddy feeding, Mega/Primal rest periods, referral
codes, and Max Particle collection. What exists is a server-side softban: after
implausible travel the account can be temporarily unable to catch or spin, with no
published formula. Every mod's "cooldown timer" — including PGRazor's — is an estimate
built from distance and last action, not a value read from the game.

This matters for the atlas: a competitor that presents cooldown as fact is presenting
folklore as telemetry. PGRazor labels its clock **EST** for the same reason.

---

## 3. Catching

Pipeline: spawn → tap → encounter modal → select ball and berry → throw → shake checks →
caught or fled. The client knows the species, level, IVs, moves, weight/height, shiny
state, and catch circle at encounter time. That is why encounter-time IV display and
"block non-shiny" are possible at all.

**Modifiers that stack in the catch calculation:**

- Ball tier (Poké, Great, Ultra, Premier, Master, Safari, Beast, event balls).
- Berry (Razz, Nanab, Pinap, Golden Razz, Silver Pinap) — Razz/Golden Razz improve catch,
  Nanab calms movement, Pinap/Silver Pinap multiply candy.
- Throw accuracy (Nice/Great/Excellent) and ring size.
- Curveball.
- Type medals (bronze/silver/gold/platinum per type).
- Weather boost (also raises the IV floor to 4/4/4 **[community]**).
- First-throw bonus, AR+ bonus, event bonuses.
- Target's base catch rate, level, and flee rate.

**Outcomes the client exposes:** caught, fled, broke out, attack/jump animation, shiny
sparkle, "Ditto" disguise reveal, "Zorua" reveal, research/mission encounter flags.

**Constructs that only mods have:** catch preview (show IV/shiny before throwing), auto
throw, guaranteed hit, frozen target, quick catch (skip the summary animation), block
non-shiny, auto berry, ball-selection strategy. None exist in the stock client.

**Shiny/hundo language:** hundo = 15/15/15; nundo = 0/0/0; shundo = shiny hundo. A "hundo
hunt" is a filter plus travel policy, not a game mode. Shiny rate is species/event
dependent and never shown by the client; any app that displays a "shiny rate" is showing
an estimate.

---

## 4. Collection and progression

| System | What it does | Constraints that automation must respect |
|---|---|---|
| Appraisal | Reveals IV stars and bars | Client shows 0–4 stars and 100%; exact IVs are third-party parsing or mod overlay |
| Power up | Raises Pokémon level with Stardust + Candy | Cost rises with level; Candy XL required above 40 |
| Evolve | Changes species, consumes Candy, sometimes an item | Some require walking, lures, time of day, party, or a specific item |
| Mega/Primal | Temporary boosted form, consumes Mega/Primal Energy | Rest period after use (`mega_perk_cooldown_days`); one Mega at a time |
| Fusion | Necrozma/Kyurem/Calyrex fusion (`fusion_feature_name`) | Cannot fuse buddy, Shadow, or Purified (`fusion_buddy_error_toast`, `error_fusion_shadow`, `error_fusion_purified`) |
| Purify | Shadow → Purified, raises IVs, cheaper power-ups | Costs Stardust/Candy; cannot purify a deployed defender |
| Transfer | Sends to professor for Candy | Favourites, defenders, eggs, and some event Pokémon are protected; Candy XL chance rises with level |
| Trade | Swaps with a nearby friend | Special trades capped (5/day base, `5_special_trades_total`), stardust cost by friendship/registration, lucky floor 12/12/12 **[community]** |
| Tags | Player-defined labels | Mods use tags as automation selectors (e.g. a "buddy" tag) — powerful and fragile |
| Storage | Pokémon and item capacity | Bought upgrades; full storage blocks catches and spins |

**Candy and Stardust are the two economies.** Candy is species-bound (catch, transfer,
walk, hatch, raid, research); Stardust is universal (catch, hatch, raid, GBL, research,
team gifts). Both have event multipliers and both are consumed by power-ups, trades,
second charged moves, and purification. Any "stardust farm" or "XP farm" is a policy for
choosing actions that pay one of these, not a separate game system.

**IV floors** (useful for filters, community-verified): wild 0/0/0, weather-boosted
4/4/4, raid/research/egg/GBL 10/10/10, lucky trade 12/12/12. A "hundo from raid" is
therefore 1 in 216; a wild hundo is 1 in 4,096.

---

## 5. Items, bag, and economy

Bag categories seen in the stock screenshots: Medicine, Berries, Gifts, Trainer Boosts,
TMs, Evolution Items, Key Items. Balls and incubation items live in their own sections.

- **Balls**: Poké, Great, Ultra, Master, Premier, Safari, Beast, event balls.
- **Healing**: Potion, Super, Hyper, Max, Revive, Max Revive.
- **Berries**: Razz, Nanab, Pinap, Golden Razz, Silver Pinap.
- **Battle items**: TMs (fast/charged/elite), Rare Candy/XL, evolution stones, lures,
  incense, star pieces, lucky eggs, raid passes (free/premium/remote), incubators.
- **Key items**: Rocket Radar, Super Rocket Radar, camera, postcard book, Zygarde Cube.
- **Max Particles** are a currency, not a bag item; they cap daily and are spent on Max
  Battles (`bonus_mp_cap_*`).

**PokéCoins** come from gym defence (50/day cap, `pokecoins_daily_limit_reached`) and
shop purchase. The shop sells boxes, tickets, and storage upgrades. Free daily items:
one raid pass from a gym spin, one single-use incubator from a PokéStop spin
(`daily_free_single_incubator`), Daily Adventure Incense.

**Discarding** is manual in the stock client and per-item. Mods add keep-limit rules and
presets ("Raid Prep", "Catch Prep") — a policy layer over the same discard call. Because
discard is destructive, a trustworthy client must show the keep table before applying it.

---

## 6. Research, quests, and passes

| Type | Source | Claim model |
|---|---|---|
| Field Research | PokéStop spin, up to 3 held **[community]** | Complete task, claim reward, one stamp/day |
| Special Research | Storyline, account milestones | Step-by-step, claim per step |
| Timed Research | Event window | Expires with event |
| Collection Challenge | Event | Catch/raid/hatch a list |
| Daily Research | Daily tab | Small task, PokéCoin reward |
| Research Breakthrough | 7 stamps | Weekly encounter + items |
| GO Pass | Season pass | Rank rewards, basic + deluxe track |
| Party Challenge | Party Play | Group task |
| Level-up research | Trainer level milestones | Unlocks at levels |

The client has a **claim flow** for each: task complete → reward bubble → claim. Auto-claim
is a mod construct that presses the same flow; it can fail silently if the reward bubble
is obscured by another modal. "Auto-delete task" is also a mod construct: it spends a
task slot to reroll until the desired task appears, and it must never delete a task whose
reward is already claimed or whose task is a gym-bonus task (PGRazor's exception).

**Passes.** One free Raid Pass per day from a gym spin; Premium Battle Passes bought in
the shop; Remote Raid Passes for remote joins. Remote raids have a daily cap that event
bonuses raise (strings show 20/30/uncapped variants). Max Battles use Max Particles, not
raid passes; remote Max Battles have their own cap.

---

## 7. Buddies, eggs, friends, social

**Buddy.** One active buddy; swapping is limited to once per day
(`buddy_swap_warning_normal`). Hearts come from feeding, playing, snapshotting, battling,
walking, and opening gifts; 20 hearts/day is the community cap. Buddy level rises through
hearts; Best Buddy gives a CP boost and a badge. Walking earns Candy by species distance.
Buddy excitement (knots) doubles hearts/candy while active **[community]**. Poffins fill
excitement. Feeding berries on the map also feeds the buddy.

**Eggs.** 2/5/7/10/12 km pools; one infinite incubator plus limited-use incubators; hatch
requires walking the distance (Adventure Sync can count real-world steps). Hatch IV floor
10/10/10 **[community]**. Eggs occupy Pokémon storage and cannot be transferred; they can
be queued but not skipped without an incubator.

**Friends.** Friendship levels Good/Great/Ultra/Best, raised by gifts, trades, battles,
and raids. Gifts: open cap 100/day base (`bonus_gift_open_daily_100`), send cap separate;
each gift contains items and a postcard. Stickers decorate gifts. Lucky Friends guarantee
the next trade is lucky. Trading is proximity-based, with special-trade and stardust costs.

**Party Play.** Up to four nearby trainers (`feature_party_play_name`), shared Party Power
in battles, event challenges. **Campfire** is the out-of-game meetup/raid coordination
layer, linked from the game (`browse_campfire`).

---

## 8. Battles

### Gyms

Defenders have motivation that decays; feeding berries restores it. Defeating all
defenders opens slots; deploying a Pokémon claims the gym for your team. Coins accrue
while defending (50/day cap). Gyms also host raids and can be spun.

### Raids

Tiers: 1, 3, 5, Mega, Primal, Elite, Shadow, and (in this build's strings) Super Mega.
Flow: egg hatches → lobby (up to 20 trainers, `feature_raid_desc`) → battle → Premier
Balls based on damage/friendship/team → catch. Passes: free daily, premium, remote.
Rewards: boss encounter, TMs, Rare Candy/XL, Golden Razz, Mega Energy. Remote joining
requires a Remote Raid Pass and has a daily cap.

### Max Battles

Power Spots host Dynamax/Gigantamax battles. Collect Max Particles (daily cap; strings
sell 1,600–10,000 as bonuses, base 800 **[community]**), spend them to start, battle with
Max Moves, then catch. Max Moves have levels and are upgraded with Max Particles/Candy.
Gigantamax requires many players. Remote Max Battles exist with their own cap.

### GO Battle League

Five free sets/day base (strings offer "10 additional ... total of 15"), each set = 5
battles. Rank 1–20 plus rating; Great/Ultra/Master leagues and cups rotate by season.
Rewards: Stardust, encounters, TMs, rare candy. Premium track costs a pass. Party Power
can apply in party battles.

### Team GO Rocket

Grunts at stops and in balloons; leaders require a Rocket Radar; Giovanni requires a Super
Radar. Shadow Pokémon must be purified; Frustration can be removed only during events.
Shadow raids are a separate raid tier. Rocket battles are the main source of Shadow
Pokémon and purification medals.

### Trainer battles

Nearby friend battles, QR-code battles, and remote friend battles. No ranked ladder
outside GBL.

---

## 9. Events and cadence

The game runs on **seasons** (roughly three months) with a season pass (GO Pass), rotating
spawns, and a calendar of:

- Community Day (one species, 3 hours, boosted shiny).
- Spotlight Hour (one species, 1 hour, bonus).
- Raid Hour / Raid Day / Max Battle Day.
- GO Fest, GO Tour, Safari Zone, Wild Area (ticketed, in-person or global).
- Research Day, Collection Challenges, Timed Research.
- Showcases, Route events, Party Play challenges.
- Campfire meetups with check-in rewards (`campfire_checkin_reward_notification_toast`).

For automation this means **the correct policy changes weekly**. A client that hardcodes
"best raid boss" or "best spawn" is always stale; a trustworthy client shows the policy
and its date, and lets the user override it.

---

## 10. Limits and anti-abuse

| Limit | Value / behaviour | Evidence |
|---|---|---|
| Gifts opened | 100/day base, 200 with bonus | `bonus_gift_open_daily_100`, `bonus_gift_open_daily_200` |
| Special trades | 5/day base | `5_special_trades_total` |
| Remote raids | Daily cap; event variants 20/30/uncapped | `bonus_rrp_limit_20_raids_max_battle`, `bonus_rrp_limit_uncap` |
| Max Particles | Daily cap; 1,600–10,000 event variants | `bonus_mp_cap_*` |
| PokéCoins from gyms | 50/day | `pokecoins_daily_limit_reached` |
| Buddy swap | Once/day | `buddy_swap_warning_normal` |
| Research stamps | One/day | `quests_collect_stamps_message` |
| Zygarde Cells | 3/day base, 5 with bonus | `breakfast_tappable_tutorial_body_temp2` |
| Mateo gift exchange | 3 Routes/day base, 25 with bonus | `mateo_3_routes` |
| GBL sets | 5/day base, 15 with bonus | `gbl_sets_extra_fifteen_total` |
| Catch/spin soft caps | ~4,800 catches and ~2,400 spins/day **[community]** | Not in client strings |
| Bag / storage | Purchasable caps | `itemstorageupgrade.1_description` |

**Anti-cheat is server-side and unpublished.** The client can be modified to report any
location, speed, or encounter; Niantic's server can compare travel time, IP/ASN, device
attestation, behaviour patterns, and report integrity. No mod can prove safety, and no
"cooldown" makes an action safe. This is the ethical ceiling of the whole category, and
the reason PGRazor's promise is transparency and recoverability rather than stealth.

---

## 11. What a client can and cannot know

| Observable at the client | Not observable / server-side |
|---|---|
| Species, level, IVs, moves, shiny, size, catch circle at encounter | Shiny rate, spawn algorithm, future spawns |
| Spawn position and despawn timer while in range | Other players' exact positions |
| Stop/gym state, raid egg timer, lobby count | Raid damage by other players before it resolves |
| Inventory, candy, stardust, XP, quests, friends list | Drop rates, anti-cheat flags, account trust score |
| Route line and completion distance | Route cell validity before submission |
| Max Particle count and cap | Server-side Max Battle matchmaking details |

**Feeds are not game data.** LivePokeMap, PoGoCoordinates, and similar services are
third-party aggregations of user reports/scans. They can be stale, duplicated, or bait.
An app that treats a feed as ground truth will teleport to empty ground; a trustworthy app
shows the source, age, and distance, and never hides that it is guessing.

---

## 12. Glossary used by the atlas

- **Spoof** — inject a synthetic location.
- **Cooldown** — a mod's estimate of how long to wait after travel; not a game value.
- **Softban** — temporary server-side block on catching/spinning after implausible travel.
- **Teleport** — jump to coordinates; **walk** — move continuously at a speed.
- **GPX** — a file of track points; **route** — either an in-game Route or a mod's saved
  path, disambiguated in the atlas.
- **Feed** — third-party spawn/raid/quest data.
- **Sniper** — teleport to a specific spawn, catch, return.
- **Shundo hunt** — repeatedly travel to 100% IV shiny candidates.
- **VGP / Go Plus** — a virtual version of the physical auto-catcher.
- **Catch preview** — show IV/shiny before the throw.
- **Keep rule** — a predicate that protects a Pokémon from transfer.
- **Automation level** — manual, assist, auto, background.
