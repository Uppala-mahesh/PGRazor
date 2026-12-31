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
7. Check My Defenders against the game. A missing placement time should stay unknown. Coin values are estimates. Cross-user discovery requires the [Live operator integration](../../tools/community-gyms/README.md).
8. Preview settings restoration before applying a single section. Confirm that the other settings remain unchanged.

The bundled nest catalog currently contains zero reports. See [nest publishing](../NESTS.md). Kecleon notifications are disabled. Cell tracking still requires confirmation. Phone checks are pending.
