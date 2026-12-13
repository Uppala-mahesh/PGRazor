# PGRazor feed sources

Checked December 12, 2026. Counts reflect the downloaded snapshots.

| Need | Source and evidence | Decision |
|---|---|---|
| Stamp rallies | [GO Dex rally data](https://raw.githubusercontent.com/sbd1017/go-dex/main/data/rallies.json) returned HTTP 200. The Dec 11 edition contains 8 rallies, 524 stops and 48 groups. The [project](https://github.com/sbd1017/go-dex) says maintainers add rallies by hand. | Integrated. Best fit among the checked sources because it contains coordinates, grouping, reward rules and optional dates. The bundled copy includes the [MIT license](https://github.com/sbd1017/go-dex/blob/main/LICENSE). |
| Event calendar and boss rotation | [ScrapedDuck events](https://raw.githubusercontent.com/bigfoott/ScrapedDuck/data/events.json) returned 61 records and [raids](https://raw.githubusercontent.com/bigfoott/ScrapedDuck/data/raids.json) returned 22. No stamp rally entries appeared in the events snapshot. Data from LeekDuck via [ScrapedDuck](https://github.com/bigfoott/ScrapedDuck). | Keep the existing RaidLineup integration for event dates and boss rotation. These endpoints do not supply a live list of nearby gyms. |
| Stardust bonuses | [WatWowMap species 415](https://raw.githubusercontent.com/WatWowMap/pogo-data-api/main/data/v1/pokemon/415.json) returned Combee and bonusStardustCapture of 650. | Useful for a future boosted-species filter. This is bonus data only, with no current nest locations. |
| Nest locations | [Nestcollector](https://github.com/Kinrre/nestcollector) finds possible areas in OpenStreetMap and requires a configured database. [ReactMap](https://github.com/WatWowMap/ReactMap) is map software. Public GitHub searches also returned regional and old community trackers. | No verified worldwide feed with species, locations and recent migration dates. Candidate park geometry or a single sighting cannot establish a nest. No unverified nest pins added. |
| Live sightings | PGRazor already has iFlowGo and LivePokeMap adapters. The local code also contains PoGoCoordinates and PoGoAPI integrations. | These services were not tested with a player account. No ranking of real-world coverage or latency is supported by these tests. |

The cloud network denied connections to several non-GitHub sites, including The Master Nest, PoGoAPI and the official Pokémon GO site. The network result does not establish whether those services are available on a phone.

## What updates automatically

Opening PokéStop Tour or the route library loads the bundled directory or a more recent valid saved copy. When due, the app requests one fixed public JSON URL in the background. The successful check interval is 12 hours. A failed request keeps the local edition and permits another attempt on opening after 15 minutes in the same process. The catalog request sends no player coordinates or credentials. The server sees ordinary network request information, including the client IP.

A list date is the publisher’s edition date. It is not an in-game availability guarantee. Entries are filtered against the device calendar date, inclusive of supplied start and end dates. Undated community routes remain available in the APK. They change with an app update. The game determines which stamps and rewards are active.

## Player files

The Poké Lid list matches the feed at six decimal places across all 476 stops. It appears once. All Japan retains its 516 stops as a separate combined itinerary. Sendai and Hawlucha contain eight distinct stops each. Lake St. Clair is a walking route with 122 points. The two-stop suggestion uses the shortest sum of the current map position to the first stop plus the first stop to the second in one prefecture. It does not know the player's in-game stamp collection.
