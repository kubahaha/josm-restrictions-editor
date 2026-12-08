#!/bin/sh
set -eu
JOSM_JAR=${JOSM_JAR:-/usr/share/josm/josm.jar}
sh build.sh
mkdir -p build/test-classes
find test -name '*.java' -print > build/test-sources.txt
javac --release 11 -encoding UTF-8 -cp "$JOSM_JAR:build/classes" -d build/test-classes @build/test-sources.txt
java -Djava.awt.headless=true -cp "$JOSM_JAR:build/classes:build/test-classes" org.openstreetmap.josm.plugins.restrictionseditor.RestrictionModelTest
java -Djava.awt.headless=true -cp "$JOSM_JAR:build/classes:build/test-classes" org.openstreetmap.josm.plugins.restrictionseditor.TranslationTest