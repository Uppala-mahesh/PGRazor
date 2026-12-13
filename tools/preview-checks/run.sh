#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
build=${PREVIEW_BUILD:-"$root/pgrazor/build"}
jars=${ROBOLECTRIC_JARS:?Set ROBOLECTRIC_JARS to the absolute path of the local JAR directory}
sdk=${ANDROID_HOME:?Set ANDROID_HOME}/platforms/android-36/android.jar
work=$(mktemp -d)
echo "Test output in $work"
cd "$work"
(cd "$jars" && sha256sum --quiet -c "$here/jars.sha256")
classes=$(python - "$build" <<'PY'
from pathlib import Path
from zipfile import ZipFile
import sys

build = Path(sys.argv[1]).resolve()
with ZipFile(build / 'pgrazor-preview.apk') as apk, ZipFile('itinerary-assets.zip', 'w') as output:
    for name in apk.namelist():
        if name.startswith('assets/pgrazor/'):
            output.writestr(name[7:], apk.read(name))
    assert 'pgrazor/tours/community.gpx' in output.namelist()
matches = build.glob('compile-*/dev/pgrazor/WalkRecorder.class')
print(max(matches, key=lambda path: path.stat().st_mtime_ns).parents[2])
PY
)
cp="$work:$classes:$jars/*"
javac -cp "$sdk:$cp" -d "$work" "$here"/*.java
java --add-opens java.base/java.io=ALL-UNNAMED -Dstage=after -Drobolectric.offline=true \
  -Drobolectric.dependency.dir="$jars" -cp "$cp" org.junit.runner.JUnitCore \
  dev.pgrazor.RecorderTest dev.pgrazor.TripTest dev.pgrazor.ItineraryTest \
  dev.pgrazor.DetourTest dev.pgrazor.ResumeTest dev.pgrazor.BuilderTest \
  dev.pgrazor.WorldTest dev.pgrazor.BerryUiTest
