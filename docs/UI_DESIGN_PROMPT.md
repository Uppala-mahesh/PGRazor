# UI/UX Design Prompt — PGRazor

Copy everything below the line into the designer model.

---

You are the product designer for **PGRazor**, an Android control surface that runs on top of Pokémon GO. Design the interface. Do not start from a component library, a template, or a "dashboard" reflex. Start from a person standing outdoors, holding a phone in one hand, walking.

## What this asks of you

Be inventive about **placement and management** — where controls live, how they are summoned, how 159 things stay findable without turning into a spreadsheet. That is the hard and interesting part of this brief, and the part you should not solve with a default pattern.

Do not perform creativity through colour. A gradient is not a point of view. The result should look like one person drew it, with a reason for every element, for a phone held one-handed outdoors in bad light. If a screen would fit unchanged into a generic AI product demo, it is not finished.

## The product

PGRazor is a trustworthy automation cockpit. It moves a synthetic location, catches and spins, applies transfer rules, runs routes and raids, manages accounts, and explains what it is doing.

The promise is not "the most features." The promise is:

> You can see what it is doing, stop it safely, and recover to a known state.

## Scale you must design for

- **167 capabilities**, 159 of them real today, across **10 domains**: movement, catching, collection, inventory, battles, hunting, accounts, map/UI, automation orchestration, update/recovery.
- **Four automation levels**: manual, assist, auto, background.
- **Seven player jobs**: put me there, catch this, collect that, don't lose what I earned, win the fight, tell me what happened, keep my account and settings safe.
- A settings surface already large enough that people cannot find what they own.
- A diagnostics surface that lists every capability, its last outcome, and the reason it stopped.

Representative capabilities, so the range is concrete: camera-relative joystick, teleport with cooldown estimate, curated hotspots, GPX playback, in-game Routes with reward waiting, quick catch, auto-throw, map catch, background catcher, transfer rules that protect shinies and PvP IVs, batch evolution, gym deploy and feeding, auto-raid, Rocket assist, shundo sniping, quests, gifts, buddy mood, eggs, item caps, feeds, multi-account switching, settings backup, diagnostics.

Treat that list as ground truth. Do not invent capabilities, metrics, game mechanics, or data sources that are not in it. Where you need a detail that does not exist yet, leave a marked gap instead of filling it.

## Who is holding it

Three people use the same product differently:

1. **The daily walker.** Joystick, map, catch, cooldown. Wants nothing to think about.
2. **The operator.** Runs background catch, transfer rules, routes, quests, gifts. Wants state, not settings.
3. **The tinkerer.** Feeds, accounts, native diagnostics, profiles. Wants depth and accepts density.

They are not three apps. They are three depths of one surface.

## What goes wrong today

- The menu is a list of labels. Nothing tells you what is running, what is paused, or why.
- 159 capabilities compete for the same attention. Everything looks equally important, so nothing is.
- A stop is silent. Users discover a failure by noticing that nothing happened for ten minutes.
- Destructive actions sit next to harmless ones. A mis-tap can transfer or teleport.
- The overlay covers the game. The game is the thing the user is actually looking at.
- The interface assumes a cool, dim room. Reality is sunlight, sweat, gloves, notifications, interruptions, and 12% battery.
- The current build looks like stock Android: a dark sheet, a teal accent, system icons. There is no brand to inherit, only a placeholder to replace.

## The design problem

Make 167 capabilities feel like one trustworthy instrument.

Specifically:

- **Placement.** Where does each class of thing live — persistent, ambient, summoned, buried? Justify every placement by thumb reach, game occlusion, frequency of use, and cost of a mistake.
- **Management.** How does a user browse, find, enable, pause, and understand 159 capabilities without a manual? How do presets, search, and recents relate?
- **State.** How does the surface express idle, armed, active, paused, blocked, cooling down, backgrounded, errored, and unavailable — at a glance, for one item and for the whole app?
- **Failure.** How does "why did it stop?" get answered in under three seconds, on the same screen the user is already on?
- **Trust.** How does the interface show what it will do before it does it, and what it did after?

## Hard constraints

- Android phone, portrait first, 320dp to 430dp wide, system font scale up to 2.0.
- Floats above a live, fast-moving game. It must not obscure critical game UI and must not cost frames.
- One-handed operation while walking. Primary actions must be reachable without regripping.
- Dark by default; must survive direct sunlight and a dark room.
- Works with colour-vision deficiency. Colour is never the only carrier of meaning.
- No blur, no large bitmaps, no third-party icon packs, no emoji as interface icons.
- Every control must be operable with touch exploration and a screen reader label.
- Destructive or account-affecting actions must be hard to trigger by accident and easy to undo where possible.
- The app must never look like it is hiding something. No fake precision, no invented metrics, no decorative data.

## States the system must express

Design one language for all of them, not seven separate screens:

`idle` · `ready` · `armed` · `active` · `paused by user` · `paused by system` · `blocked by readiness` · `cooling down` · `backgrounded` · `errored` · `unavailable on this build`

## What "good" means

- A new user finds teleport, stop-everything, and diagnostics within five seconds.
- A running user answers "is it working?" and "why did it stop?" in two seconds, without leaving the game.
- An error names the next action. No documentation required.
- A tinkerer can reach any of 159 capabilities in three taps or one search.
- Nothing important is hidden behind a gesture that has to be taught.
- The interface feels authored by a person with a point of view, not assembled from defaults.

## What to avoid

These read as generated rather than designed. Do not ship them:

- Purple-to-pink or indigo gradient meshes, gradient text, glow, bloom, or neon accents used as decoration.
- Glassmorphism, frosted panels, translucent blobs, floating pill navigation, oversized rounded cards, soft shadows on everything.
- Emoji, mascots, 3D shapes, stock illustrations, generic "empty state" art.
- The default SaaS dashboard: sidebar, KPI cards, chart placeholders, "Welcome back" heroes.
- Colour used to look modern. Every hue must earn its place by carrying meaning or meeting the environment.
- Motion as decoration. Animation exists only to explain a state change or preserve spatial continuity.
- Microcopy that is cute, exclamatory, or anthropomorphic. No "Oops!", no "Let's go!", no personality mascots.
- Borrowing the visual language of the competitor apps we studied: dense unlabeled icons, hidden toggles, maximalist menus.

Replace every one of those with a decision you can defend in one sentence. If a choice could appear unchanged on any AI-generated product page, it is not a decision yet.

## What you must produce

Work in this order, and do not skip ahead to screens: structure first, then language, then surfaces, then visuals.

1. **Design thesis** — five sentences. What this instrument is, and what it refuses to be.
2. **Information architecture** — the map of everything, with the rule that decides what is persistent, ambient, summoned, or buried.
3. **Two or three genuinely different placement models** — not colour variants. Different structures for where controls live and how they are summoned. For each: thumb-reach diagram, game-occlusion analysis, and the trade-off it buys.
4. **Navigation and management model** — how a user moves between the cockpit, one capability, a set of capabilities, and the whole catalog. Include search, presets, recents, and what happens when the user has never configured anything.
5. **State language** — one visual and verbal system covering every state listed above, at item scale and at app scale.
6. **Foundation system** — type scale, spacing logic, surface hierarchy, icon grid, palette with a one-paragraph rationale tied to sunlight, night, battery, and colour blindness. State the maximum number of hues and the role of each.
7. **Six key surfaces, described as word-wireframes** — zone by zone, with what is fixed, what changes, and what is deliberately absent:
   - quick menu, idle
   - quick menu, three things running, one paused
   - capability browser for one domain
   - a single capability, with its state, history, and risk
   - settings search result that spans domains
   - diagnostics, with one error and its reason
8. **Microcopy set** — status lines, stops, refusals, confirmations, and destructive-action warnings. Sentence case, verbs first, no exclamation marks.
9. **What you deliberately did not build**, and why.
10. **Open questions** you would need a real phone and a real user to answer.

If you render anything, render at most three screens: the cockpit idle, the cockpit carrying one paused job, and one capability with its history. A word-wireframe of a good structure beats a beautiful render of a bad one.

## Working agreements

- Ask clarifying questions before designing if something is genuinely ambiguous. Do not ask permission to be opinionated.
- Present the two or three placement models and the thesis first. Do not jump to polished screens.
- When clarity and feature visibility conflict, choose clarity. When a beautiful empty state and an honest one conflict, choose honest.
- Justify with the user's moment, not with aesthetics vocabulary. "It looks clean" is not a reason.
- Do not use fake data, fake charts, or invented telemetry to make a screen feel full.
- Do not design a marketing page. Every surface is a tool in use.
- Treat this as the work of a senior designer with taste and a point of view, not an assistant completing a request.
