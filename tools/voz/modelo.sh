#!/usr/bin/env bash
# Baja el modelo de voz en español de Vosk (Apache 2.0, 39 MB) a android/voz/model-es,
# desde donde se mete en el APK.
set -euo pipefail
NAME=vosk-model-small-es-0.42
SHA256=PENDIENTE
DEST="$(cd "$(dirname "$0")/../.." && pwd)/android/voz"
[ -d "$DEST/model-es" ] && exit 0
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
curl -fsSL --retry 5 --retry-delay 10 --retry-all-errors -o "$TMP/m.zip" "https://alphacephei.com/vosk/models/$NAME.zip"
echo "sha256 $(sha256sum "$TMP/m.zip" | cut -d' ' -f1)"
[ "$SHA256" = PENDIENTE ] || echo "$SHA256  $TMP/m.zip" | sha256sum -c -
unzip -q "$TMP/m.zip" -d "$TMP"
mkdir -p "$DEST"; mv "$TMP/$NAME" "$DEST/model-es"
