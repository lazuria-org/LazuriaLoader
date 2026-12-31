#!/bin/bash
# Compile a local-only test plugin with the named game inputs prepared by ./lazuria check.
set -eu
cd "$(dirname "$0")/../../../.."
t=target/loader
d=${LAZURIA_LOADER_DEPS:-local/loader-deps}
work=$(mktemp -d target/quarry.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
cp="$t/classes/core:$t/classes/launch:$t/classes/spi:$t/classes/host-adapter:$t/classes/host-game-named.jar:$t/game/client-named.jar:$d/*"
javac --release 8 -Xlint:-options -proc:none -cp "$cp" -d "$work" src/playtest/probes/plugins/lazuria/probes/"${2:-QuarryProbe}".java
printf 'Manifest-Version: 1.0\nLazuria-Id: quarryprobe\nLazuria-Plugin: lazuria.probes.QuarryProbe\n\n' > "$work/mf"
sed -i "s/QuarryProbe/${2:-QuarryProbe}/; s/quarryprobe/${3:-quarryprobe}/" "$work/mf"
jar cfm "$work/named.jar" "$work/mf" -C "$work" lazuria
java -cp "$cp" lazuria.core.mapping.RemapTool --tiny "$d"/calamus-intermediary-gen2-b1.7.3-v2.jar "$d"/feather-gen2-b1.7.3+build.1-v2.jar --from named --to "${1:-clientOfficial}" --in "$work/named.jar" --out "target/${2:-QuarryProbe}.jar" --cp "$t/game/client-named.jar" "$t/classes/host-game-named.jar"
