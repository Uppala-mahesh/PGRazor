# PGRazor feature previews

These [screen galleries](screens) show successive development builds in Android 14 simulations with sample data. Download an HTML file and open it locally. The screenshots are embedded. Some earlier galleries show options or file formats that later changed.

| Area | Galleries |
| --- | --- |
| Navigation | [Quick access](screens/PGRazor-quick-access.html), [Live overlays](screens/PGRazor-live-overlays.html), [Settings backup](screens/PGRazor-backup.html) |
| Map | [World Map](screens/PGRazor-world-map.html), [Favorites](screens/PGRazor-favorites.html), [Nearby](screens/PGRazor-nearby-results.html), [Field guide](screens/PGRazor-field-guide.html) |
| Routes | [Builder](screens/PGRazor-route-builder.html), [Order comparison](screens/PGRazor-route-comparison.html), [Live routes](screens/PGRazor-live-routes.html), [Shared routes](screens/PGRazor-shared-routes.html) |
| Walks | [Recorder](screens/PGRazor-walk-recorder.html), [Upcoming stops](screens/PGRazor-upcoming-stops.html), [Walk controls](screens/PGRazor-walks.html) |
| Tours | [Automatic rallies](screens/PGRazor-automatic-rallies.html), [Tour progress](screens/PGRazor-tour-progress.html), [GPX](screens/PGRazor-GPX-screens.html), [Early nest reports](screens/PGRazor-nest-screens.html) |
| Raid berries | [Before](screens/before.png), [After](screens/after.png) |

See the [feed research](feed-sources.md) for the data sources examined during development. Availability and counts reflect the dates in the notes.

## Repeat the UI checks

The [simulation suite](../../tools/preview-checks) runs separately from the APK build. It passed 71 checks against the preview built from `1d8b431`. The earlier experiments under `history/` depend on older fixtures and are excluded from this run.

On Linux, set `ANDROID_HOME` to the SDK with Android 36 and `ROBOLECTRIC_JARS` to an absolute path containing the offline JARs listed in [jars.sha256](../../tools/preview-checks/jars.sha256). The suite uses Robolectric 4.14.1 and JUnit 4.13.2. The JARs and instrumented Android images are external dependencies. The script verifies their checksums before running.

```sh
python -B pgrazor/build.py
bash tools/preview-checks/run.sh
```

The runner prints its temporary output directory for the screenshots. Device behavior and live gameplay still need separate checks.
