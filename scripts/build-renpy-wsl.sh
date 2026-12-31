#!/usr/bin/env bash
# Stage 5 helper (run inside WSL2 Ubuntu 24.04 LTS — NOT on /mnt/d/ for speed & symlink safety)
# Prepares separate workspaces for Ren'Py 7.8.7 (Python 2.7 / SDL2) and Ren'Py 8.5.3 (Python 3 / SDL2).
# Does NOT embed Google Play (play-core / renpyiap).
set -euo pipefail

WORK_ROOT="${HOME}/renpy-stage5"
OUT_ROOT="/mnt/d/WineAndroid/launcher/app/src/main"
mkdir -p "${WORK_ROOT}"

echo "=== [1/3] Cloning renpy-build (branch fix-7) for Ren'Py 7.8.7.25031702 ==="
if [[ ! -d "${WORK_ROOT}/renpy-build-7" ]]; then
    git clone --depth 1 --branch fix-7 https://github.com/renpy/renpy-build.git "${WORK_ROOT}/renpy-build-7"
fi

echo "=== [2/3] Cloning renpy-build (master) for Ren'Py 8.x ==="
echo "NOTE: Verify whether you want 8.5.3.26051504 (SDL2 — match last SDL2 commit before sdl3 merge)"
echo "      or 8.6.2.26112614 (SDL3 — requires renaming SDL2 Java package to org.libsdl2.app + JNI)."
if [[ ! -d "${WORK_ROOT}/renpy-build-8" ]]; then
    git clone --depth 50 --branch master https://github.com/renpy/renpy-build.git "${WORK_ROOT}/renpy-build-8"
fi

echo "=== [3/3] Next manual build steps inside WSL2 ==="
cat <<EOF
1. For Ren'Py 7.8.7 (librenpython7.so):
   cd "${WORK_ROOT}/renpy-build-7"
   ./prepare.sh
   # Remove play-core / renpyiap from rapt/buildlib before building
   ./build.sh --platform android --arch arm64_v8a
   # Rename resulting librenpython.so -> librenpython7.so & Java package -> org.renpy7.android / org.libsdl2.app (if pairing with SDL3)

2. For Ren'Py 8.5.3 (librenpython8.so):
   cd "${WORK_ROOT}/renpy-build-8"
   # Checkout commit corresponding to 8.5.3.26051504 (SDL2) — check git log for SDL3 commit
   ./prepare.sh
   ./build.sh --platform android --arch arm64_v8a
   # Rename resulting librenpython.so -> librenpython8.so

3. Copy artifacts into GameLauncher:
   mkdir -p "${OUT_ROOT}/jniLibs/arm64-v8a" "${OUT_ROOT}/assets/renpy7" "${OUT_ROOT}/assets/renpy8"
   cp <path-to>/librenpython7.so "${OUT_ROOT}/jniLibs/arm64-v8a/"
   cp <path-to>/librenpython8.so "${OUT_ROOT}/jniLibs/arm64-v8a/"
EOF
