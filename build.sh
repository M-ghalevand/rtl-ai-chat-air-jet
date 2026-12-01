#!/usr/bin/env bash
# Builds dist/persian-rtl-ai-chat-<version>.zip, installable via Settings | Plugins | ⚙ | Install Plugin from Disk.
# Compiles against the jars of a locally installed JetBrains IDE (no Gradle needed).
#   IDE_HOME=/path/to/IDE.app/Contents ./build.sh
# On Windows, Git Bash can auto-detect WebStorm under %LOCALAPPDATA%\Programs.
set -euo pipefail
cd "$(dirname "$0")"

VERSION=$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' src/main/resources/META-INF/plugin.xml)
NAME=persian-rtl-ai-chat
WINDOWS=false
WSL=false
case "${OSTYPE:-}" in
  msys*|cygwin*|win32*) WINDOWS=true ;;
esac
if [[ "${OSTYPE:-}" == linux* ]] && grep -qi microsoft /proc/sys/kernel/osrelease 2>/dev/null; then
  WSL=true
fi

LOCAL_APP_DATA=${LOCALAPPDATA:-}
if [[ "$WINDOWS" == true ]] && command -v cygpath >/dev/null 2>&1; then
  [[ -n "$LOCAL_APP_DATA" ]] && LOCAL_APP_DATA=$(cygpath -u "$LOCAL_APP_DATA")
  [[ -n "${IDE_HOME:-}" ]] && IDE_HOME=$(cygpath -u "$IDE_HOME")
fi

if [[ -z "${IDE_HOME:-}" ]]; then
  if [[ "$WINDOWS" == true ]]; then
    for c in "$LOCAL_APP_DATA"/Programs/WebStorm "$LOCAL_APP_DATA"/Programs/Air/Air "$HOME"/AppData/Local/Programs/WebStorm; do
      if [[ -f "$c/lib/app.jar" ]]; then IDE_HOME=$c; break; fi
    done
  elif [[ "$WSL" == true ]]; then
    for c in /mnt/c/Users/*/AppData/Local/Programs/WebStorm /mnt/c/Users/*/AppData/Local/Programs/Air/Air; do
      if [[ -f "$c/lib/app.jar" ]]; then IDE_HOME=$c; break; fi
    done
  else
    for c in "$HOME"/Applications/*.app/Contents /Applications/*.app/Contents; do
      if [[ -f "$c/lib/app.jar" && -f "$c/lib/intellij.libraries.compose.foundation.desktop.jar" ]]; then IDE_HOME=$c; break; fi
    done
  fi
fi
[[ -n "${IDE_HOME:-}" && -d "$IDE_HOME/lib" ]] || { echo "Set IDE_HOME to a JetBrains IDE (…/Contents on macOS)"; exit 1; }
echo "Compiling against: $IDE_HOME"

JAVAC=${JAVAC:-}
if [[ -z "$JAVAC" ]]; then
  for c in "$IDE_HOME/jbr/bin/javac" "$IDE_HOME/jbr/bin/javac.exe" "${JAVA_HOME:-}/bin/javac" "${JAVA_HOME:-}/bin/javac.exe"; do
    if [[ -x "$c" ]]; then JAVAC=$c; break; fi
  done
  if [[ -z "$JAVAC" && "$WSL" == true ]]; then
    for c in /mnt/c/Users/*/AppData/Local/Programs/WebStorm/jbr/bin/javac.exe; do
      if [[ -x "$c" ]]; then JAVAC=$c; break; fi
    done
  fi
  [[ -n "$JAVAC" ]] || JAVAC=$(command -v javac || true)
fi
[[ -n "$JAVAC" ]] || { echo "javac not found; set JAVAC or install a JDK"; exit 1; }

JAR=${JAR:-}
if [[ -z "$JAR" ]]; then
  for c in "$IDE_HOME/jbr/bin/jar" "$IDE_HOME/jbr/bin/jar.exe" "${JAVA_HOME:-}/bin/jar" "${JAVA_HOME:-}/bin/jar.exe" "$LOCAL_APP_DATA/Programs/Air/Air/jbr/bin/jar.exe"; do
    if [[ -x "$c" ]]; then JAR=$c; break; fi
  done
  if [[ -z "$JAR" && "$WSL" == true ]]; then
    for c in /mnt/c/Users/*/AppData/Local/Programs/Air/Air/jbr/bin/jar.exe; do
      if [[ -x "$c" ]]; then JAR=$c; break; fi
    done
  fi
  [[ -n "$JAR" ]] || JAR=$(command -v jar || true)
fi
[[ -n "$JAR" ]] || { echo "jar not found; set JAR or install a JDK"; exit 1; }

IDE_LIB="$IDE_HOME/lib"
if [[ "$WSL" == true && "$JAVAC" == *.exe ]]; then
  IDE_CLASSPATH="$(wslpath -w "$IDE_LIB")\\*"
  if [[ -d "$IDE_LIB/modules" ]]; then
    IDE_CLASSPATH+=";$(wslpath -w "$IDE_LIB/modules")\\*"
  fi
elif [[ "$WINDOWS" == true && "$JAVAC" == *.exe ]] && command -v cygpath >/dev/null 2>&1; then
  IDE_CLASSPATH="$(cygpath -w "$IDE_LIB")\\*"
  if [[ -d "$IDE_LIB/modules" ]]; then
    IDE_CLASSPATH+=";$(cygpath -w "$IDE_LIB/modules")\\*"
  fi
else
  IDE_CLASSPATH="$IDE_LIB/*"
  if [[ -d "$IDE_LIB/modules" ]]; then
    IDE_CLASSPATH+=":$IDE_LIB/modules/*"
  fi
fi

OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/classes" "$OUT/agent-classes" "$OUT/pkg/$NAME/lib" "$OUT/pkg/$NAME/agent" dist

find agent/src -name '*.java' -print0 | xargs -0 "$JAVAC" --release 17 -nowarn -d "$OUT/agent-classes"
"$JAR" cfm "$OUT/pkg/$NAME/agent/rtl-ai-chat-agent.jar" agent/MANIFEST.MF -C "$OUT/agent-classes" .

find src/main/java -name '*.java' -print0 | xargs -0 "$JAVAC" --release 17 -nowarn -cp "$IDE_CLASSPATH" -d "$OUT/classes"
cp -R src/main/resources/. "$OUT/classes/"
"$JAR" cf "$OUT/pkg/$NAME/lib/$NAME.jar" -C "$OUT/classes" .

rm -f "dist/$NAME-$VERSION.zip"
if command -v zip >/dev/null 2>&1; then
  (cd "$OUT/pkg" && zip -qr "../../dist/$NAME-$VERSION.zip" "$NAME")
elif command -v 7z >/dev/null 2>&1; then
  (cd "$OUT/pkg" && 7z a -tzip "../../dist/$NAME-$VERSION.zip" "$NAME")
elif command -v 7z.exe >/dev/null 2>&1; then
  (cd "$OUT/pkg" && 7z.exe a -tzip "../../dist/$NAME-$VERSION.zip" "$NAME")
elif [[ -n "$JAR" ]]; then
  "$JAR" cf "dist/$NAME-$VERSION.zip" -C "$OUT/pkg" "$NAME"
else
  echo "zip, 7-Zip, or the JDK jar tool is required to create the plugin package"; exit 1
fi
echo "Built dist/$NAME-$VERSION.zip"
