#!/bin/sh
set -eu
base=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
for n in 1 2; do
  printf 'int fixture_identity(void) { return %s; }\n' "$n" |
    "${CC:-cc}" -x c -shared -fPIC -Wl,--build-id=sha1 -o "$tmp/fixture-$n.so" -
done
build_id() { LC_ALL=C readelf -n "$1" | awk '/Build ID:/ {print $3}'; }
first=$(build_id "$tmp/fixture-1.so")
second=$(build_id "$tmp/fixture-2.so")
test -n "$first" && test -n "$second" && test "$first" != "$second"
cat "$base/FixtureLifecycleTest.java" "$base/FixtureLifecycle.java" >"$tmp/FixtureLifecycleTest.java"
"${JAVA:-java}" "$tmp/FixtureLifecycleTest.java" "$first" "$second"
