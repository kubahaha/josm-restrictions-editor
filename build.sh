#!/bin/sh
set -eu

JOSM_JAR=${JOSM_JAR:-/usr/share/josm/josm.jar}
if [ ! -f "$JOSM_JAR" ]; then
    printf 'JOSM JAR not found: %s\n' "$JOSM_JAR" >&2
    exit 1
fi
if ! command -v javac >/dev/null 2>&1 || ! command -v jar >/dev/null 2>&1; then
    printf 'A JDK with javac and jar is required.\n' >&2
    exit 1
fi
mkdir -p build/classes dist
find src -name '*.java' -print > build/sources.txt
javac --release 11 -encoding UTF-8 -cp "$JOSM_JAR" -d build/classes @build/sources.txt
jar cfm dist/restrictionseditor.jar manifest.mf -C build/classes . -C resources .
printf 'Built dist/restrictionseditor.jar\n'