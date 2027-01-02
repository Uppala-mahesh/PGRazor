# Fork phone test

Build from a clean checkout of Uppala-mahesh/PGRazor main. Record the commit with `git rev-parse HEAD`. Follow [Local playable build](../BUILDING.md#local-playable-build) with the original ARM64 Pokémon GO 0.441.2 (2026121002) input. Use the same signing key as your previous build for an in-place update. Keep signing files and the game input outside Git.

## Included work

This integration starts from jpitty03/PGRazor through `cea1ed04`. It includes the following pull request heads from that repository, with conflicts resolved for the fork.

- Walk recording and export (#98), Discord GPX links (#94), route history (#89).
- World Map search (#103), S2 grids (#101), Nearby travel checks (#104), encounter history (#92) and Pokémon stats (#82).
- Selective restore (#100), automation controls (#97) and gym defenders (#68).
- Pinap rules (#156), automatic research catches (#150), Auto-Raid results and perfect catch stopping (#149), and species selection inversion (#138).

Fork features also include Smart Hunt, collection goals, Showcase filters, gym search, map drafts, timed round trips and the choice of grid or list shortcuts. This is a combined test branch. Other open PR heads are outside this build.

## Phone checks

1. Launch from a cold start. Confirm sign-in, game readiness and the location controls. Background the game and resume it twice. Check that a single shortcut panel remains.
2. Switch grid and list layouts. Move the automation status, open its task and check that closing it returns control to the game.
3. Open World Map, select a saved place, pan, zoom, toggle both grids and return from a search. Check that tiles recover after reconnecting.
4. Add three named stops. Move, reverse, clear and undo. Close the map, reopen it and verify the saved draft. Preview a recording separately and confirm the draft survives. Walk a named route and check its label. Verify a timed round trip rejects a stale start position.
5. Record, save, export and reopen a short GPX. Switch profiles and check that drafts, recorded walks, storage reads and encounter history stay separate.
6. Open Nearby independently of Smart Hunt. Check a matching and an excluded species, stop the hunt, then verify normal catch settings. Check item use on Scatterbug and raid catches before enabling unattended play.
7. Check My Defenders against the game. While the game is live, refresh should show gym names and coordinates from the map after a short wait. Interrupt a refresh with another automation, then confirm the retry waits for the map again instead of reusing an old snapshot. A missing placement time should stay unknown. Coin values are estimates. Cross-user discovery requires the [Live operator integration](../../tools/community-gyms/README.md).
8. Preview settings restoration before applying a single section. Confirm that the other settings remain unchanged.

## Smart Hunt travel checks

Use a fresh build from main after v0.3.34-phone.1. The phone.1 APK predates travel.

1. Choose a target with an exact feed location and a reported expiry. Leave **Loaded on my game map** unchecked to include feed-only sightings. Verify **Stay here** never moves the player.
2. Select **Walk to matches** and start the hunt. Check the countdown, distance and target on the overlay. Drag the joystick to interrupt travel. Make sure the old walk never resumes on its own.
3. With **Teleport to matches**, stop during the countdown and check that the player stays put. Start again and let the countdown finish. Check the destination, encounter identity and catch outcome. If no spawn appears, the hunt should move on after waiting for the map.
4. In mixed mode, compare a short walk with a target farther than 300 m. Watch for cooldown and avoid spending items on mismatches.
5. Open a compatible saved collection goal. Start with **Stop after one matching catch per target species** enabled. Check that a failed catch does not advance the count and a confirmed catch removes that species from this run. Verify automatic stop after the last target.

## Collection and nest checks

1. Open **Feeds → Nests** online and search for **PoGO Nest**. The bundled administrator list is empty. Community reports come from the [public directory](../NESTS.md) and may change between checks. Reopen offline after a successful refresh. Check that saved reports remain available until expiry and that personal GPX lists survive.
2. Open **Automation → Collection hunts** and check the storage snapshot before starting. These hunts use worldwide feed travel and may spend items. Start with overlapping saved goals. Verify one confirmed catch advances each matching goal once, then stop the run and check the usual filters.
3. Compare **Collection intelligence → Storage** against the game's Candy balance for a single-branch evolution. Check a traded Pokémon separately. A Candy match does not verify other evolution conditions.
4. Check **Showcases** before and after changing an entry in game. Verify that a refreshed entry status never claims a reward.

Kecleon still needs taps to detach from a stop. Zygarde Cell pickup, Party Play joining, challenge selection and Showcase actions remain in game. See the [automation limits](../PGMOD-ROADMAP.md#remaining-integration-work). Phone verification is pending.
