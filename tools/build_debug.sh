#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle 8.9가 필요합니다. Android Studio에서 프로젝트를 열어 Build > Build APK(s)를 선택하세요." >&2
  exit 2
fi
if [[ ! -s app/src/main/jniLibs/arm64-v8a/libstockfish.so ]]; then
  echo "Stockfish ARM64 바이너리가 없습니다. Android NDK로 tools/build_stockfish_arm64.sh를 먼저 실행하세요." >&2
  exit 3
fi
gradle --no-daemon :app:assembleDebug
printf '
APK: %s
' "$ROOT/app/build/outputs/apk/debug/Chess.com 체스 핵.apk"
