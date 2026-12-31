# H18 — Personal Unity & Ren'Py Game Launcher for Android

Personal-use, strictly open-source 2-APK Android system for managing and running owned Windows **Unity** games (and planned **Ren'Py 7/8** native ARM64 support in Stage 5), tuned for **Redmi Turbo 3** (Snapdragon 8s Gen 3 / Adreno 735, Android 17, non-root).

## Architecture (2 APKs)

| APK | Package ID | Description |
|---|---|---|
| **GameLauncher** | `com.personal.gamelauncher` | Game library (Room DB), streaming `.zip`/`.7z`/`.rar` import (`libarchive` + `ImportForegroundService`), engine auto-detection (Unity Mono/IL2CPP, Ren'Py 7/8), per-game config, Log Viewer, Unity save & Wine registry backup/restore, and GitHub Releases in-app updater. |
| **PCRuntime** | `com.winlator` | Fork of `brunodev85/winlator-app` (commit `6179f85`, LGPL-2.1), keeping `applicationId = com.winlator` so Winlator's prebuilt Glibc `box64`/`ld-linux-aarch64.so.1`/Turnip ICD paths (`/data/data/com.winlator/files/rootfs/...`) resolve natively. Pruned for **Adreno 735** (`Turnip 26.2.0`, `Vortek 3.0`, `Gladio 1.2` + `DXVK 1.10.3/2.4.1` + `VKD3D 2.14.1`), Auto-Container (`G:` mapping + isolated saves), Unity Box64 presets, multi-touch + `Xoay` button + live editor, and gamepad support. |

Both APKs are signed with the same personal keystore and communicate over an explicit Intent + `ContentProvider` protected by the `signature`-level permission `com.personal.gamelauncher.permission.RUNTIME_BRIDGE`.

## Install & In-App Updates

1. Download both `PCRuntime-<version>.apk` and `GameLauncher-<version>.apk` from [Releases](https://github.com/Deptraibidat/H18/releases/latest).
2. Install both APKs (keep the same signing key across upgrades so saves and inter-APK bridge permission stay intact).
3. Inside **GameLauncher**, open **Cập nhật** (Update) and tap **Kiểm tra cập nhật** (auto-check on launch defaults to OFF).
   - Reads `https://github.com/Deptraibidat/H18/releases/latest/download/update.json` over HTTPS (no token embedded).
   - Verifies exact byte `size` and `sha256` before installing (deletes on mismatch).
   - Updates **PCRuntime** first, then **GameLauncher**.

## Documentation & Licenses

- Technical specification: [docs/SPEC.md](docs/SPEC.md)
- Stage test guides: [docs/test-logs/](docs/test-logs/)
- Open-source licenses & notices: [third_party/LICENSES/THIRD-PARTY-NOTICES.md](third_party/LICENSES/THIRD-PARTY-NOTICES.md)

No signing keys, passwords, user games, saves, logs, or tokens are stored in this repository.
