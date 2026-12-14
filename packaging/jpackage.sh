#!/usr/bin/env bash
# Builds a native POMForge installer with jpackage. Run after "mvn package".
# Usage: packaging/jpackage.sh <type> [dest]
#   type: app-image | deb | rpm | dmg | pkg | msi | exe
# The version comes from pom.xml, so a tag v1.2.3 and pom version 1.2.3 must match.
set -euo pipefail

TYPE="${1:?installer type}"
DEST="${2:-target/installer}"
VERSION=$(mvn -q -DforceStdout help:evaluate -Dexpression=project.version 2>/dev/null | grep -v Picked | tail -n1)
VERSION="${VERSION%-SNAPSHOT}"
APP_VERSION="$VERSION"
# macOS bundles reject a version that starts with 0. The app still shows the real version
# (from version.properties) and the installer file names use it. Only the bundle field differs.
if [[ "$(uname -s)" == "Darwin" && "$VERSION" == 0.* ]]; then
  APP_VERSION="1.${VERSION#0.}"
fi
JAR="pomforge-${VERSION}.jar"
OS="$(uname -s)"

# Modules the app needs. jdk.compiler powers the Java compile gate. jdk.accessibility helps screen readers.
MODULES="java.base,java.desktop,java.logging,java.net.http,java.compiler,jdk.compiler,java.management,java.naming,java.sql,java.xml,java.prefs,java.security.jgss,jdk.unsupported,jdk.crypto.ec,jdk.zipfs,jdk.charsets,jdk.localedata,jdk.accessibility,jdk.httpserver"

ARGS=(
  --type "$TYPE"
  --dest "$DEST"
  --input target/package
  --main-jar "$JAR"
  --main-class dev.pomforge.app.PomForgeApp
  --name POMForge
  --app-version "$APP_VERSION"
  --vendor "POMForge"
  --description "Generates validated Playwright page objects from a live web page"
  --copyright "Apache License 2.0"
  --add-modules "$MODULES"
  --java-options "-Xmx1g"
  --java-options "-Dfile.encoding=UTF-8"
  --add-launcher pomforge-cli=packaging/pomforge-cli.properties
)

case "$OS" in
  Linux*)
    ARGS+=(--icon packaging/icons/pomforge.png)
    if [[ "$TYPE" != "app-image" ]]; then
      ARGS+=(--linux-shortcut --linux-menu-group Development --linux-app-category devel --linux-package-name pomforge)
    fi
    ;;
  Darwin*)
    ICNS=target/pomforge.icns
    if [[ ! -f "$ICNS" ]]; then
      SET=target/pomforge.iconset
      mkdir -p "$SET"
      for s in 16 32 64 128 256 512; do
        sips -z $s $s packaging/icons/pomforge.png --out "$SET/icon_${s}x${s}.png" >/dev/null
        sips -z $((s*2)) $((s*2)) packaging/icons/pomforge.png --out "$SET/icon_${s}x${s}@2x.png" >/dev/null
      done
      iconutil -c icns "$SET" -o "$ICNS"
    fi
    ARGS+=(--icon "$ICNS" --mac-package-name POMForge --mac-package-identifier dev.pomforge.app)
    ;;
  MINGW*|MSYS*|CYGWIN*)
    ARGS+=(--icon packaging/icons/pomforge.ico)
    if [[ "$TYPE" != "app-image" ]]; then
      ARGS+=(--win-menu --win-menu-group POMForge --win-shortcut --win-dir-chooser --win-upgrade-uuid 6c3f2a54-8d1e-4f0b-9a57-2f1e5b7c9d41)
    fi
    ;;
esac

mkdir -p "$DEST"
jpackage "${ARGS[@]}"
ls -la "$DEST"
