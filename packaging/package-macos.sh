#!/bin/bash
# Lokaler Apple-Silicon-Prototyp; erzeugt ausschließlich ein jpackage app-image.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [[ "$(uname -s)" != Darwin || "$(uname -m)" != arm64 ]]; then
    echo 'Dieses Skript benötigt macOS auf Apple Silicon.' >&2
    exit 1
fi

export JAVA_HOME="${JAVA_HOME:-$ROOT/tools/jdk-mac/Contents/Home}"
MVN="${MVN:-$ROOT/tools/maven-mac/bin/mvn}"
if [[ ! -x "$JAVA_HOME/bin/jpackage" || ! -x "$MVN" ]]; then
    echo 'JDK 21 und Maven bereitstellen; bei Bedarf JAVA_HOME und MVN setzen.' >&2
    exit 1
fi
JAVA_SETTINGS="$("$JAVA_HOME/bin/java" -XshowSettings:properties -version 2>&1)"
if ! [[ "$JAVA_SETTINGS" =~ os.arch[[:space:]]*=[[:space:]]*aarch64 ]]; then
    echo 'Das ausgewählte JDK muss eine macOS-ARM64-Runtime sein.' >&2
    exit 1
fi

DEST="${MAC_DEST:-$ROOT/dist/macos}"
if [[ -e "$DEST/XBefund.app" ]]; then
    echo "Ziel existiert bereits: $DEST/XBefund.app (vor Neubau verschieben)." >&2
    exit 1
fi
mkdir -p "$ROOT/build/macos" "$DEST"
BUILD="$(mktemp -d "$ROOT/build/macos/package.XXXXXX")"
INPUT="$BUILD/input"
mkdir -p "$INPUT"

echo '1/5 Maven-Build einschließlich Tests'
# Maven räumt target/lib nicht auf; sonst lägen nach einem Update alte und neue JARs nebeneinander.
rm -rf "$ROOT/target/lib"
"$MVN" -B -ntp "-Dmaven.repo.local=$ROOT/tools/m2" package
# Version aus der POM lesen, ohne sie im Paketierungsskript zu duplizieren.
VERSION="$(/usr/bin/xmllint --xpath 'string(/*[local-name()="project"]/*[local-name()="version"])' pom.xml)"
if ! [[ "$VERSION" =~ ^[1-9][0-9]*\.[0-9]+\.[0-9]+$ ]]; then
    echo 'Die POM-Version muss für jpackage MAJOR.MINOR.PATCH mit MAJOR > 0 sein.' >&2
    exit 1
fi
cp "$ROOT/target/xbefund.jar" "$INPUT/xbefund.jar"
cp "$ROOT"/target/lib/*.jar "$INPUT/"

echo '2/5 ARM64-Runtime mit jlink'
# Wie unter Windows, ohne das Windows-exklusive Modul jdk.crypto.mscapi.
MODULES='java.base,java.compiler,java.desktop,java.logging,java.management,java.naming,java.net.http,java.prefs,java.sql,java.xml,jdk.httpserver,jdk.xml.dom,jdk.unsupported,jdk.zipfs,jdk.crypto.ec'
"$JAVA_HOME/bin/jlink" --add-modules "$MODULES" --strip-debug \
    --no-header-files --no-man-pages --compress zip-6 --output "$BUILD/runtime"

echo '3/5 Lokales .app-Bundle mit jpackage'
"$JAVA_HOME/bin/jpackage" --type app-image --name XBefund --dest "$DEST" \
    --input "$INPUT" --main-jar xbefund.jar --main-class de.xbefund.Main \
    --runtime-image "$BUILD/runtime" --app-version "$VERSION" --vendor XBefund \
    --mac-package-identifier de.xbefund.app \
    --java-options '-Dxbefund.home=$APPDIR' --java-options '-Dfile.encoding=UTF-8'

echo '4/5 Bundle-Inhalt prüfen'
APP="$DEST/XBefund.app/Contents"
# Erst nach jpackage kopieren: Sonst nimmt jpackage auch das KoSIT-JAR in den
# Haupt-Classpath auf und hebt die beabsichtigte XML-/Saxon-Prozessisolation auf.
mkdir -p "$APP/app/libs" "$APP/app/config"
cp "$ROOT/libs/kosit-validator-standalone.jar" "$APP/app/libs/"
cp -R "$ROOT/config/xrechnung" "$APP/app/config/"
cp "$ROOT/LICENSE" "$ROOT/NOTICE" "$ROOT/THIRD-PARTY-NOTICES.md" "$APP/app/"
cp -R "$ROOT/licenses" "$APP/app/"
cp "$ROOT/src/main/resources/fonts/OFL.txt" "$APP/app/licenses/NotoSans-OFL.txt"
test -x "$APP/runtime/Contents/Home/bin/java"
test -f "$APP/app/libs/kosit-validator-standalone.jar"
test -f "$APP/app/config/xrechnung/scenarios.xml"
# Finder-Metadaten gehören nicht ins Paket.
find "$DEST/XBefund.app" -name .DS_Store -delete

echo '5/5 Ad-hoc-Signatur'
# Das nachträgliche Kopieren macht die Signatur von jpackage ungültig; macOS meldet die App
# nach einem Download sonst als beschädigt. Kein Ersatz für Developer ID und Notarisierung.
codesign --force --sign - "$DEST/XBefund.app"
codesign --verify --deep --strict "$DEST/XBefund.app"
echo "Fertig: $DEST/XBefund.app"
