#!/bin/sh
set -eu
cd "$(dirname "$0")/../../.."
dist=target/loader/dist
api=$dist/lazuria-plugin-api-0.1.0.jar
b=src/tools/bukkit
test -f "$api" || { echo 'Run ./lazuria check first' >&2; exit 2; }
test -f "${POSEIDON_JAR:?Set POSEIDON_JAR to an absolute path to the reference server}" || exit 2
out=$(mktemp -d target/bridge.XXXXXXXX)
trap 'rm -rf "$out"' EXIT
mkdir "$out/code" "$out/probe"
javac --release 8 -proc:none -Xlint:all,-options -Werror -cp "$api:$POSEIDON_JAR" -d "$out/code" "$b"/java/lazuria/tools/bukkit/*.java
jar cf "$dist/lazuria-bukkit.jar" -C "$out/code" .
javac --release 8 -proc:none -Xlint:-options -cp "$POSEIDON_JAR" -d "$out/probe" "$b"/probe/lazuria/tools/bukkit/probe/BetaProbe.java
jar cf "$dist/BetaProbe.jar" -C "$out/probe" . -C "$b/probe" plugin.yml
if test -n "${PERMISSIONS_JAR:-}"; then
    mkdir "$out/permissions"
    javac --release 8 -proc:none -Xlint:-options -cp "$POSEIDON_JAR:$PERMISSIONS_JAR" -d "$out/permissions" "$b"/permissions/lazuria/tools/bukkit/probe/PermissionProbe.java
    jar cf "$dist/PermissionProbe.jar" -C "$out/permissions" . -C "$b/permissions" plugin.yml
fi
