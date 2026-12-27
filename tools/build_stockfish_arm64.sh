#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
: "${ANDROID_NDK_HOME:?ANDROID_NDK_HOME 환경 변수에 Android NDK 설치 경로를 지정하세요.}"

case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) HOST_TAG="windows-x86_64" ;;
  Darwin*) HOST_TAG="darwin-x86_64" ;;
  Linux*) HOST_TAG="linux-x86_64" ;;
  *) echo "지원하지 않는 빌드 호스트: $(uname -s)" >&2; exit 2 ;;
esac

TOOLCHAIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$HOST_TAG/bin"
if [[ ! -d "$TOOLCHAIN" ]]; then
  echo "NDK 툴체인을 찾지 못했습니다: $TOOLCHAIN" >&2
  echo "ANDROID_NDK_HOME 경로와 호스트용 NDK 설치를 확인하세요." >&2
  exit 2
fi
export PATH="$TOOLCHAIN:$PATH"

if [[ ! -x "$TOOLCHAIN/aarch64-linux-android29-clang++" ]]; then
  echo "Android ARM64 NDK 컴파일러를 찾지 못했습니다: $TOOLCHAIN/aarch64-linux-android29-clang++" >&2
  exit 2
fi
# Match the official Stockfish Android cross-compilation environment.
export LDFLAGS="${LDFLAGS:-} -static -Wno-unused-command-line-argument"

WORK="$PROJECT_ROOT/.stockfish-build"
if [[ ! -d "$WORK/Stockfish/.git" ]]; then
  mkdir -p "$WORK"
  git clone --depth 1 --branch sf_19 https://github.com/official-stockfish/Stockfish.git "$WORK/Stockfish"
fi

cd "$WORK/Stockfish/src"
make net
JOBS="${JOBS:-4}"
make -j"$JOBS" build ARCH=armv8 COMP=ndk
make strip ARCH=armv8 COMP=ndk

DEST="$PROJECT_ROOT/app/src/main/jniLibs/arm64-v8a/libstockfish.so"
mkdir -p "$(dirname "$DEST")"
cp stockfish "$DEST"
chmod 755 "$DEST"
if command -v file >/dev/null 2>&1; then
  file "$DEST" | grep -Eqi 'ELF 64-bit.*ARM aarch64' || {
    echo "생성된 Stockfish가 ARM64 ELF가 아닙니다." >&2
    exit 3
  }
fi

echo "완료: $DEST"
echo "ARM64 Stockfish 파일 크기: $(wc -c < "$DEST") bytes"
echo "앱을 다시 빌드하면 ARM64 Stockfish가 APK의 jniLibs에 포함되고, 설치 시 읽기 전용 nativeLibraryDir에 추출됩니다."
