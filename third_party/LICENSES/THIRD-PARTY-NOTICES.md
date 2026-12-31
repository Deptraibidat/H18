# Third-Party Open-Source Notices

This personal Android project is built strictly from open-source components with zero proprietary binaries or reverse-engineered code.

| Component | Source Repository | License | File |
|---|---|---|---|
| **Winlator** (`v11.3`, pinned commit `6179f85`) | `https://github.com/brunodev85/winlator-app` | LGPL-2.1 | `WINLATOR-LGPL-2.1.txt` |
| **Vortek** (Vulkan wrapper, bundled via Winlator) | `https://github.com/brunodev85/vortek` | LGPL-2.1 | See Winlator repository |
| **Gladio** (OpenGL→GLES wrapper, bundled via Winlator) | `https://github.com/brunodev85/gladio` | LGPL-2.1 | See Winlator repository |
| **Wine** (`10.10-custom`, inside `rootfs.tzst`) | `https://github.com/brunodev85/wine-10.10-custom` | LGPL-2.1+ | See WineHQ / Winlator |
| **Box64** (`0.4.4`, inside `assets/box64/`) | `https://github.com/ptitSeb/box64` | MIT | See Box64 repository |
| **DXVK** (`1.10.3`, `2.4.1`, inside `assets/dxwrapper/`) | `https://github.com/doitsujin/dxvk` | zlib | See DXVK repository |
| **Mesa Turnip** (`26.2.0`, Adreno 735) | `https://github.com/brunodev85/mesa3d-custom` | MIT | See Mesa3D repository |
| **libarchive** (`3.8.12`, streaming `.zip`/`.7z`/`.rar`) | `https://github.com/libarchive/libarchive` | BSD-2-Clause | `LIBARCHIVE-BSD-2-Clause.txt` |
| **XZ Utils / liblzma** (`5.8.5`, static for `.7z`/`.xz`) | `https://github.com/tukaani-project/xz` | 0BSD | `XZ-0BSD.txt` |

Note: Proprietary Qualcomm ROM drivers (`v837`/`v840`) and non-OSI `unrar` are intentionally excluded.
Note: If APKs derived from LGPL-2.1 components (Winlator, Wine, Vortek, Gladio) are ever distributed publicly, the corresponding modified source code and license texts must be made available alongside the release.
