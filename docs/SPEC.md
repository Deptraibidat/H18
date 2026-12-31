# Đặc tả Kỹ thuật (Technical Specification)
## Ứng dụng Chạy Game Unity & Ren'Py Cá Nhân trên Android

> **Phiên bản:** `1.1-draft`  
> **Ngày lập:** `2026-12-31`  
> **Trạng thái:** Chờ người dùng duyệt trước khi bắt đầu Giai đoạn 1  
> **Thiết bị mục tiêu:** Redmi Turbo 3 · Snapdragon 8s Gen 3 (SM8635) · Qualcomm Adreno 735 · RAM 12 GB / ROM 256 GB · Android 17 · Không root (không phụ thuộc Shizuku)

---

## 0. Thứ tự triển khai (bản 1.1)

PCRuntime (Unity) → GameLauncher (thư viện quản lý) → Phát hành & cập nhật qua GitHub `H18` → Điều khiển → **Ren'Py (làm sau cùng)**.

Mọi mục nói về Ren'Py trong tài liệu (kể cả 3, 4.4, 7.2, 8, 9) là thiết kế để dành cho Giai đoạn 5, chưa build trước đó.

## 1. Mục tiêu, Phạm vi & Ràng buộc cứng

### 1.1 Mục tiêu
Xây dựng bộ **2 APK Android dùng cá nhân** (không bán, không phát hành lên kho ứng dụng) để quản lý và chạy các game **Unity (bản Windows)** và **Ren'Py 7 / 8** do chính người dùng sở hữu, dựng hoàn toàn từ mã nguồn mở và không sao chép mã nguồn hay tài nguyên từ bất kỳ ứng dụng độc quyền nào.

### 1.2 Trong phạm vi (In-scope)
- **APK 1 — `GameLauncher` (`com.personal.gamelauncher`):** Thư viện game, nhập từ thư mục hoặc giải nén `.zip` / `.7z` / `.rar`, tự nhận diện engine và file `.exe`, cấu hình riêng từng game, xem/lưu log lỗi, sao lưu/khôi phục file save, và tích hợp sẵn runtime **Ren'Py 7 & 8 native ARM64**.
- **APK 2 — `PCRuntime` (`com.personal.pcruntime`):** Fork từ **Winlator 11.3**, chạy game Unity Windows qua **Wine 10.10 + Box64 + DXVK + Turnip/Vortek** với cơ chế **tự tạo/quản lý container ngầm** (bấm vào game là chạy ngay, không phải tự tạo container).
- **Điều khiển:** Nút ảo tùy biến (có đa chạm và chỉnh bố cục trong game), cảm ứng giả chuột (chế độ tương đối & tuyệt đối), tay cầm vật lý (Xbox/PlayStation/Bluetooth).
- **Giao tiếp liên APK:** Gọi `PCRuntime` qua **Explicit Intent**, chia sẻ cấu hình/log/save qua **ContentProvider**, bảo vệ bằng chữ ký chung (`signature` permission).

### 1.3 Ngoài phạm vi — Tuyệt đối KHÔNG làm (Non-goals)
- Không đăng nhập / tài khoản.
- Không máy chủ riêng / API cloud. Kết nối mạng duy nhất là GitHub để cập nhật (Mục 13).
- Không quảng cáo / không mua hàng trong ứng dụng.
- Không thông báo đẩy (push notification).
- Không thu thập dữ liệu, không telemetry, không báo lỗi tự động lên bên thứ ba (Telegram, Firebase, Crashlytics...).
- Không tự cài ngầm: chỉ tải và cài bản mới khi người dùng đồng ý (Mục 13).
- Không nhúng thư viện Google Play (`play-core`, `renpyiap`).
- Không tải, sử dụng, sao chép hay dịch ngược bất kỳ APK độc quyền nào.

---

## 2. Kiểm toán Mã nguồn Mở & Giấy phép

Tất cả kho mã nguồn dưới đây đã được kiểm tra trực tiếp qua GitHub API ngày `2026-12-31`.

| Thành phần | Kho mã nguồn / Phiên bản | Giấy phép | Tình trạng & Ghi chú kỹ thuật |
|---|---|---|---|
| **Winlator (khung chính)** | `brunodev85/winlator` + `brunodev85/winlator-app` (`v11.3`, cập nhật `2026-12-29`) | **LGPL-2.1** | Đầy đủ mã nguồn Java/C++/JNI và tài nguyên `assets/` (~146 MB, khớp `Winlator_11.3.apk` 150.42 MB). Có thể build ra APK chạy được ngay. |
| **Vortek** (Vulkan wrapper) | `brunodev85/vortek` (submodule của Winlator) | **LGPL-2.1** | Mã nguồn đầy đủ, dùng làm driver Vulkan dự phòng khi Turnip lỗi với 1 số game. |
| **Gladio** (OpenGL→GLES) | `brunodev85/gladio` (submodule của Winlator) | **LGPL-2.1** | Mã nguồn đầy đủ, giữ slot driver OpenGL mặc định của Winlator 11.3. |
| **Wine** | `brunodev85/wine-10.10-custom` (gốc WineHQ) | **LGPL-2.1+** | Đã đóng gói sẵn Wine 10.10 (Glibc) trong `rootfs.tzst` (65 MB) của `winlator-app`. |
| **Box64** (x86_64→ARM64) | `ptitSeb/box64` & `brunodev85/box64` (kèm sẵn `box64-0.4.4.tzst`) | **MIT** | Mã nguồn đầy đủ, hỗ trợ tốt WOW64 và các cờ tối ưu Unity (`STRONGMEM`, `SAFEFLAGS`, `BIGBLOCK`). |
| **DXVK** (D3D9/10/11→Vulkan) | `doitsujin/dxvk` (kèm sẵn `dxvk-1.10.3.tzst` & `dxvk-2.4.1.tzst`) | **zlib** | Mã nguồn đầy đủ. Giữ cả `1.10.3` (Unity cũ) và `2.4.1` (Unity mới); có thêm `vkd3d-2.14.1.tzst` cho game DX12. |
| **Mesa Turnip (Adreno 735)** | `brunodev85/mesa3d-custom` (kèm sẵn `turnip-26.2.0.tzst`) | **MIT** | Đã hỗ trợ tốt **Adreno 735 / SM8635**. **Cấm** dùng các gói "Qualcomm Driver v837/v840" trên `AdrenoToolsDrivers` vì đó là driver độc quyền trích từ ROM. |
| **Ren'Py 7 (Python 2.7)** | `renpy/renpy` (`7.8.7.25031702`) + `renpy/renpy-build` (nhánh `fix-7`) | **MIT** + **LGPL** (SDL/FFmpeg kèm theo) | Bản cuối hỗ trợ Python 2.7 + SDL2 trên Android `arm64-v8a`. Gỡ bỏ `play-core`/`renpyiap` khi build. |
| **Ren'Py 8 (Python 3)** | `renpy/renpy` + `renpy/renpy-build` (mặc định **`8.5.3`**, có lộ trình lên **`8.6.2`**) | **MIT** + **LGPL** (SDL/FFmpeg kèm theo) | `8.5.3` là bản cuối dùng SDL2 → ghép chung mượt với Ren'Py `7.8.7`. `8.6.2` chuyển sang SDL3 → cần tách tên package Java nếu nâng cấp (xem Mục 4.4 & 10). |
| **Giải nén `.zip`/`.7z`/`.rar`** | `libarchive` (biên dịch NDK C/C++) | **BSD-2-Clause** | Đọc/giải nén streaming theo khối cho `.zip`, `.7z`, `.rar` (gồm RAR5). Không dùng `unrar` vì giấy phép không chuẩn OSI mở. |

### 2.1 Khoảng trống mã nguồn đã phát hiện & Phương án thay thế
- **Thiếu script tự động rebuild toàn bộ `rootfs.tzst` từ số 0:** `brunodev85/winlator-app` chứa sẵn file `rootfs.tzst` (65 MB, Wine 10.10 + glibc) và các repo nguồn riêng (`wine-10.10-custom`, `tinyproot`, `glibc_patches`, `pulseaudio-android`), nhưng không kèm 1 script tự động duy nhất để đóng gói lại toàn bộ rootfs.
  - **Phương án chính (đề xuất dùng):** Tái sử dụng `rootfs.tzst` trực tiếp từ kho mở `brunodev85/winlator-app` (`v11.3`, LGPL-2.1) để ra bản chạy nhanh và ổn định. Các thành phần thay đổi thường xuyên (`box64`, `dxvk`, `turnip`) vẫn có thể tự biên dịch và thay lẻ bất kỳ lúc nào.
  - **Phương án dự phòng:** Nếu Glibc + `targetSdk 28` gặp trở ngại sâu với Android 17, có thể chuyển sang fork **`coffincolors/winlator`** (nhánh `cmod_bionic`, giấy phép **MIT**, dùng NDK 27, cấu trúc Bionic/ARM64EC). Nhược điểm: ngừng cập nhật từ `12/2025` và cấu trúc container phức tạp hơn.

### 2.2 Kế hoạch cắt gọn Driver & Tài nguyên (tối ưu cho Adreno 735)
Trong `winlator-app/app/src/main/assets/`:

| Nhóm tài nguyên | GIỮ LẠI | LOẠI BỎ (giảm dung lượng & bớt rác) |
|---|---|---|
| `graphics_driver/` | `turnip-26.2.0.tzst` (~2.6 MB, Vulkan chính cho Adreno 735), `vortek-3.0.tzst` (~121 KB, Vulkan dự phòng), `gladio-1.2.tzst` (~108 KB, giữ slot `DEFAULT_OPENGL_DRIVER` mặc định của Winlator 11.3) — **tổng ~2.88 MB** | `virgl-23.1.9.tzst` (~3.4 MB), `zink-22.2.5.tzst` (~3.8 MB) |
| `dxwrapper/` | `dxvk-1.10.3.tzst` (~3.5 MB), `dxvk-2.4.1.tzst` (~4.3 MB), `vkd3d-2.14.1.tzst` (~2.3 MB) | `d7vk-2.5.tzst` (~3.0 MB), `d8vk-1.0.tzst` (~1.8 MB), `cnc-ddraw-7.1` |
| `box64/` | `box64-0.4.4.tzst`, `default.box64rc`, `env_vars.json` | — |
| `wincomponents/` | Các thành phần Windows cần cho Unity (`direct3d`, `directsound`, `directshow`, `xaudio`, `vcrun2005`, `vcrun2010`, `wmdecoder`) | Rà soát bỏ `directplay`/`directmusic` nếu test thực tế không cần |
| Tài nguyên khác | Tối thiểu hóa icon/theme cần thiết | `wallpapers/`, `soundfont/` thừa, chỉ giữ ABI **`arm64-v8a`** |

Ước tính giảm **~15–25 MB** so với Winlator 11.3 gốc (mục tiêu APK 2 khoảng **125–135 MB**).

### 2.3 Lưu ý tuân thủ giấy phép khi giữ bản fork cá nhân
- Giữ nguyên file `LICENSE` và ghi nhận tác giả trong `third_party/LICENSES/` cho từng thành phần (`LGPL-2.1`, `MIT`, `zlib`, `BSD-2-Clause`).
- Nếu sau này bạn quyết định chia sẻ lại APK cho người khác, theo `LGPL-2.1` bạn phải công bố kèm mã nguồn phần đã sửa đổi của Winlator/Wine/Vortek/Gladio.

---

## 3. Kiến trúc tổng thể (2 APK)

```mermaid
flowchart LR
    subgraph APK1["APK 1: GameLauncher (com.personal.gamelauncher)"]
        UI["Thu vien game / Cau hinh / Log Viewer / Save Backup"]
        IMP["Import & Giai nen (libarchive: zip, 7z, rar)"]
        DET["EngineDetector (Unity Mono/IL2CPP, RenPy 7/8)"]
        DB["Room DB (Game, Config, Log, ControlProfile)"]
        SVC["ImportForegroundService (giai nen nen khong bi giet)"]
        CP["GameBridgeProvider (ContentProvider, signature perm)"]
        R7["RenPy7Activity (process :renpy7, librenpython7.so)"]
        R8["RenPy8Activity (process :renpy8, librenpython8.so)"]
    end

    subgraph APK2["APK 2: PCRuntime (com.personal.pcruntime)"]
        LA["GameLaunchActivity (nhan Explicit Intent)"]
        AUTO["AutoContainerManager (Container-1 + map o G:)"]
        XSRV["XServerDisplayActivity (Wine 10.10 + Box64 + DXVK)"]
        CTRL["InputControls (Da cham, nut Xoay, Gamepad)"]
        LOG["LogBridge (ProcessHelper debug callback)"]
    end

    UI --> IMP --> SVC --> DET --> DB
    UI -- "RenPy 7" --> R7
    UI -- "RenPy 8" --> R8
    UI -- "Explicit Intent (RUNTIME_BRIDGE)" --> LA
    LA --> AUTO --> XSRV
    XSRV <--> CTRL
    XSRV --> LOG
    LOG -. "Ghi log & dong bo save qua URI" .-> CP
```

### 3.1 Định danh gói & SDK

| Thuộc tính | APK 1: `GameLauncher` | APK 2: `PCRuntime` |
|---|---|---|
| `applicationId` | `com.personal.gamelauncher` | `com.personal.pcruntime` |
| `minSdkVersion` | `26` (Android 8.0) | `26` (Android 8.0) |
| `targetSdkVersion` | `35` (Android 15) | **`28`** (Android 9 — để né chặn `W^X` khi gọi `execve()` cho Wine/Box64) |
| `compileSdk` | `35` | `35` |
| ABI duy nhất | `arm64-v8a` | `arm64-v8a` |
| Keystore ký | `keys/personal-release.jks` (dùng chung) | `keys/personal-release.jks` (dùng chung) |
| Quyền đặc biệt | `MANAGE_EXTERNAL_STORAGE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` (targetSdk 28, xin lúc chạy), `FOREGROUND_SERVICE`, `WAKE_LOCK` |
| Quyền liên APK | Khai báo `com.personal.gamelauncher.permission.RUNTIME_BRIDGE` (`protectionLevel="signature"`) | Yêu cầu (`uses-permission`) `RUNTIME_BRIDGE` |
| Quyền `INTERNET` | Có, chỉ để cập nhật từ GitHub; thêm `REQUEST_INSTALL_PACKAGES` | Không gọi ra ngoài (chỉ giữ nếu cần loopback `127.0.0.1`) |

> **Giải thích ngắn về `signature` permission:** Cả 2 APK ký cùng 1 file khóa cá nhân (`.jks`), Android sẽ **chỉ** cho phép đúng 2 app này gọi Intent và đọc/ghi `ContentProvider` của nhau; app lạ trên máy không thể truy cập được.

---

## 4. Thiết kế chi tiết APK 1 (`GameLauncher`)

### 4.1 Lược đồ dữ liệu (Room Database)

1. **`GameEntity`** (`games`)
   - `id: String` (PK, UUID)
   - `title: String` (tên hiển thị, chỉnh sửa được)
   - `engine: String` (`UNITY_MONO` | `UNITY_IL2CPP` | `RENPY_7` | `RENPY_8` | `PC_OTHER`)
   - `rootDir: String` (đường dẫn POSIX thật, vd: `/storage/emulated/0/Games/<id>/`)
   - `executablePath: String?` (đường dẫn `.exe` cho Unity/PC; `null` cho Ren'Py native)
   - `renpyVersion: String?` (vd: `"7.8.7"`, `"8.3.7"`, `"8.5.3"`)
   - `iconPath: String?` (trích từ icon game hoặc ảnh bìa do người dùng chọn)
   - `sourceType: String` (`FOLDER` | `ARCHIVE_ZIP` | `ARCHIVE_7Z` | `ARCHIVE_RAR`)
   - `createdAt: Long`, `lastPlayedAt: Long?`, `playTimeMs: Long`
   - `saveBackupDir: String` (thư mục lưu các bản `.zip` sao lưu riêng)

2. **`GameConfigEntity`** (`game_configs`)
   - `gameId: String` (PK, FK → `games.id`, `ON DELETE CASCADE`)
   - `resolution: String` (mặc định `"1280x720"`; hỗ trợ `"960x540"`, `"1280x720"`, `"1600x900"`, `"1920x1080"`, tùy chỉnh)
   - `graphicsDriver: String` (`"turnip"` | `"vortek"` — mặc định `"turnip"`)
   - `dxWrapper: String` (`"dxvk"` | `"vkd3d"` | `"wined3d"` — mặc định `"dxvk"`)
   - `dxvkVersion: String` (`"1.10.3"` | `"2.4.1"` — mặc định `"2.4.1"`, dễ đổi về `"1.10.3"` nếu lỗi)
   - `box64Preset: String` (`"UNITY_MONO"` | `"UNITY_IL2CPP"` | `"STABILITY"` | `"PERFORMANCE"` | `"CUSTOM"`)
   - `box64CustomEnvJson: String?` (chuỗi JSON các biến `BOX64_DYNAREC_*` khi chọn `CUSTOM`)
   - `execArgs: String` (vd: `"-force-gfx-direct"` — có công tắc bật/tắt nhanh trong UI)
   - `forceFullscreen: Boolean` (mặc định `true`)
   - `forceRunViaPcRuntime: Boolean` (mặc định `false`; dùng để ép game Ren'Py kén DLL Windows chạy qua `PCRuntime`)
   - `controlProfileId: String?` (FK → `control_profiles.id`)
   - `extraEnvVarsJson: String?` (tùy chọn nâng cao, vd `TU_DEBUG=noconform`)

3. **`RunSessionLogEntity`** (`run_session_logs`)
   - `sessionId: String` (PK, UUID)
   - `gameId: String` (FK → `games.id`)
   - `runtime: String` (`PC_RUNTIME` | `RENPY_7` | `RENPY_8`)
   - `startedAt: Long`, `endedAt: Long?`
   - `exitCode: Int?`, `crashed: Boolean`
   - `logFilePath: String` (file `.log` thuần text trong bộ nhớ app)
   - `errorSummary: String?` (dòng lỗi chính trích tự động để gợi ý khắc phục)

4. **`ControlProfileEntity`** (`control_profiles`)
   - `id: String` (PK)
   - `name: String` (vd: `"Unity WASD + Xoay"`, `"Point & Click"`, `"Ren'Py Nhanh"`)
   - `engineTarget: String` (`PC` | `RENPY`)
   - `layoutJson: String` (vị trí, kích thước, độ mờ, trạng thái ẩn/hiện, gán phím của từng nút)
   - `mouseMode: String` (`RELATIVE` | `ABSOLUTE`)
   - `updatedAt: Long`

### 4.2 Nhập game & Giải nén (`libarchive` + `ForegroundService`)
- **Quyền lưu trữ:** Xin `MANAGE_EXTERNAL_STORAGE` (*Truy cập tất cả tệp*, người dùng bật 1 lần trong Cài đặt). `GameLauncher` dùng quyền này, `PCRuntime` dùng quyền `READ/WRITE_EXTERNAL_STORAGE`, để cả hai đọc thẳng đường dẫn POSIX thật `/storage/emulated/0/...` với tốc độ tối đa, không bị độ trễ của SAF (`DocumentFile`).
- **Thêm từ thư mục:** Người dùng trỏ vào thư mục game đã chép sẵn (có thể giữ nguyên vị trí gốc để không nhân đôi dung lượng ROM).
- **Thêm từ file nén (`.zip`, `.7z`, `.rar`):**
  - Chạy trong **`ImportForegroundService`** (`foregroundServiceType="dataSync"`) để Android 12–17 không giết tiến trình khi thu nhỏ app.
  - Gọi thư viện C++ **`libarchive`** qua JNI, đọc/giải nén **streaming theo từng buffer (64 KB–256 KB)** thay vì nạp toàn bộ vào RAM — tránh lỗi văng OOM hoặc báo hỏng giả khi gặp file `.7z` solid lớn.
  - Chống Zip Slip (từ chối đường dẫn chứa `../` hoặc đường dẫn tuyệt đối).
  - Tự dọn thư mục lồng thừa (nếu giải nén ra 1 thư mục con duy nhất chứa file game) và hiển thị tiến độ phần trăm + dung lượng.

### 4.3 Quy tắc tự nhận diện Engine & file `.exe` (`EngineDetector`)
Quét đệ quy tối đa độ sâu 4 trong thư mục game:

1. **Unity (Windows):**
   - Dấu hiệu nhận diện: Tồn tại `UnityPlayer.dll` **và** thư mục `<TenGame>_Data/`.
   - Phân loại phụ:
     - Có `GameAssembly.dll` → **`UNITY_IL2CPP`** (gán preset Box64 `UNITY_IL2CPP`).
     - Có `MonoBleedingEdge/` hoặc `<TenGame>_Data/Managed/Assembly-CSharp.dll` → **`UNITY_MONO`** (gán preset Box64 `UNITY_MONO`).
   - Chọn `.exe` tự động:
     - Ưu tiên `<TenGame>.exe` trùng tên với thư mục `<TenGame>_Data/`.
     - Nếu không khớp tên, chọn file `.exe` lớn nhất ở cùng cấp với `UnityPlayer.dll`.
     - **Loại trừ bắt buộc:** `UnityCrashHandler64.exe`, `UnityCrashHandler32.exe`, `UnityCrashHandler.exe`, `unins*.exe`, `vc_redist*.exe`, `dxsetup.exe`, `CrashReport*.exe`, `config.exe`.
     - Nếu vẫn có nhiều ứng viên, cho phép người dùng đổi nhanh trong màn hình Cấu hình game.
2. **Ren'Py 7 vs 8:**
   - Dấu hiệu nhận diện: Có thư mục `game/` (chứa `.rpa`, `.rpyc` hoặc `.rpy`) **và** thư mục `renpy/`.
   - Phân biệt phiên bản:
     - Đọc version trong `renpy/` trước; thư mục `lib/` chỉ để dự phòng (game 7.x cũ có thể không có `lib/py2-*`).
     - Tồn tại `lib/py2-*` → **`RENPY_7`**.
     - Tồn tại `lib/py3-*` → **`RENPY_8`**.
     - Đọc bổ sung `renpy/__init__.py` (tìm `version_tuple = (...)`) và/hoặc header bytecode `.rpyc` để ghi nhận `renpyVersion` chính xác.
3. **Khác (`PC_OTHER`):** Có file `.exe` nhưng không phải Unity/Ren'Py → liệt kê danh sách `.exe` cho người dùng chọn, chạy qua `PCRuntime` với preset `STABILITY`.

### 4.4 Tích hợp Ren'Py 7 & 8 native ARM64 trong APK 1
- **Tách tiến trình & tên thư viện để tránh xung đột C/Python:**
  - Biên dịch 2 thư viện gốc riêng biệt từ `renpy/renpy-build` (đã loại bỏ `play-core`, `renpyiap`):
    - **`librenpython7.so`** (Ren'Py `7.8.7`, Python 2.7, SDL2) → nạp bởi `RenPy7Activity` chạy ở `android:process=":renpy7"`.
    - **`librenpython8.so`** (Ren'Py `8.5.3` mặc định, Python 3, SDL2) → nạp bởi `RenPy8Activity` chạy ở `android:process=":renpy8"`.
  - Khi người dùng thoát game Ren'Py, tiến trình con (`:renpy7` hoặc `:renpy8`) kết thúc hoàn toàn → giải phóng sạch 100% RAM và trạng thái interpreter Python.
- **Trùng class Java:** hai bản dùng chung dex, tách process không giải quyết được. Phải đổi package một bản (`org.renpy.android`, `org.libsdl.app`) và JNI tương ứng ngay từ đầu.
- **Giới hạn tương thích:** hai runtime cố định không chạy được mọi game (game mới hơn runtime, game có module native riêng). Khi lỗi, gợi ý chuyển sang PCRuntime.
- **Khởi chạy từ đường dẫn bất kỳ:** Truyền `base_dir` (`rootDir`), `savedir` riêng theo `gameId`, và đường dẫn log qua biến môi trường (`ANDROID_PUBLIC`, `ANDROID_PRIVATE`, `RENPY_LOG_DIR`) mà không cần chép file game vào thư mục assets của APK.
- **Ghi chú lộ trình nâng cấp Ren'Py `8.6.2` (SDL3):** Nếu sau này có game mới bắt buộc dùng tính năng của `8.6.2` (SDL3), chỉ cần đổi tên package Java bản SDL2 (vd `org.libsdl2.app`) + cập nhật JNI symbol tương ứng ở phía C khi build `renpy-build`, còn lại kiến trúc 2 tiến trình giữ nguyên.
- **Dự phòng:** Mỗi game Ren'Py có nút *"Chạy qua PC Runtime"* trong màn hình cấu hình cho trường hợp rất hiếm game gọi DLL Windows riêng.

### 4.5 Sao lưu / Khôi phục Save & Xem Log
- **Sao lưu save (`.zip` kèm `manifest.json` chứa `gameId`, `engine`, `timestamp`, `appVersion`):**
  - **Ren'Py:** Nén toàn bộ thư mục `savedir` của game (chứa `*.save`, `persistent`, `sync/` nếu có).
  - **Unity:** `PCRuntime` cô lập và cung cấp danh sách thư mục save theo `gameId` (`AppData/LocalLow/...`, `AppData/Roaming/...`, `Documents/My Games/...`) qua `ContentProvider` hoặc đường dẫn nội bộ được ánh xạ; `GameLauncher` đóng gói thành file `.zip` và hỗ trợ khôi phục an toàn (tạo bản backup tự động trước khi ghi đè).
  - **Registry:** `PlayerPrefs` của Unity nằm trong registry của Wine. Backup phải export nhánh `HKCU\\Software\\<Company>\\<Product>` và import lại khi khôi phục.
  - **Save trong thư mục game:** cho phép khai báo thêm đường dẫn save theo từng game.
- **Log Viewer & Cảnh báo lỗi thông minh:**
  - **Không** hiện popup cảnh báo cấu hình gây phiền trước khi mở game.
  - Chỉ khi game thoát bất thường (`exitCode != 0` hoặc `crashed == true`), hiện hộp thoại tóm tắt lỗi kèm **nút xem log đầy đủ** (có tìm kiếm, lọc mức lỗi, lưu/xuất `.log`) và **gợi ý chỉnh nhanh 1 chạm** (vd: đổi DXVK `2.4.1 ↔ 1.10.3`, bật `-force-gfx-direct`, đổi Box64 `Stability`, đổi `Turnip ↔ Vortek`).

---

## 5. Thiết kế chi tiết APK 2 (`PCRuntime` — Fork Winlator 11.3)

### 5.1 Tối giản & Khóa kết nối ngoài
- Giữ mã nguồn lõi `com.winlator.*` (XServer, Wine, Box64, DXVK, InputControls, ALSAServer, WinHandler, `libadrenotools`).
- Áp dụng danh sách cắt gọn driver/wrapper tại Mục 2.2.
- Gỡ bỏ hoặc vô hiệu hóa hoàn toàn các màn hình/nút tải driver online, kiểm tra bản mới, mở trang chủ bên ngoài trong Winlator gốc.
- Vẫn giữ màn hình debug/cài đặt nội bộ ở dạng ẩn (mở từ menu hoặc khi test Giai đoạn 1) để tiện chẩn đoán kỹ thuật.

### 5.2 `GameLaunchActivity` & `AutoContainerManager` (không cần tự tạo container)
- **Lần chạy đầu tiên:** Tự động giải nén `rootfs.tzst` một lần duy nhất (tái sử dụng `RootFSInstaller` với thanh tiến độ rõ ràng).
- **Container nền tái sử dụng (`Container-1`):**
  - Tự tạo sẵn 1 container chuẩn dùng chung (tiết kiệm hàng GB so với việc mỗi game nhân bản cả Wineprefix).
  - Ánh xạ động thư mục game vào **ổ đĩa `G:`** (tôn trọng giới hạn `Container.MAX_DRIVE_LETTERS = 8` của Winlator, giữ nguyên `D:`/`E:` mặc định).
- **Cô lập file save theo `gameId`:**
  - Trước khi khởi chạy, trỏ thư mục dữ liệu người dùng Wine (hoặc symlink/bind bên trong `drive_c/users/xuser/AppData/LocalLow` và `Documents/My Games` theo `gameId`) tới vùng lưu tách biệt `files/game_saves/<gameId>/` để save của các game Unity không ghi đè lẫn nhau và dễ sao lưu 1 chạm.
- **Tạo cấu hình chạy động (dynamic `Shortcut`):**
  - Ghi đè các khóa tương thích trực tiếp với `XServerDisplayActivity.java` của Winlator 11.3 (`screenSize`, `graphicsDriver`, `dxwrapper`, `dxwrapperConfig`, `box64Preset`, `execArgs`, `envVars`, `forceFullscreen`).
  - Nhảy thẳng vào `XServerDisplayActivity` — người dùng chỉ thấy màn hình chờ ngắn rồi vào game.

### 5.3 Preset Box64 tối ưu sẵn cho Unity

| Preset | `BOX64_DYNAREC_STRONGMEM` | `BOX64_DYNAREC_SAFEFLAGS` | `BOX64_DYNAREC_BIGBLOCK` | `BOX64_DYNAREC_CALLRET` | `BOX64_DYNAREC_WAIT` | Khi nào dùng |
|---|---:|---:|---:|---:|---:|---|
| **`UNITY_MONO`** *(mặc định Mono)* | `1` | `1` | `0` | `1` | `0` | Game Unity có `MonoBleedingEdge/` |
| **`UNITY_IL2CPP`** *(mặc định IL2CPP)* | `1` | `1` | `2` | `1` | `0` | Game Unity có `GameAssembly.dll` |
| **`STABILITY`** | `1` | `2` | `0` | `0` | `1` | Game hay đứng/văng ở loading |
| **`PERFORMANCE`** | `0` | `1` | `3` | `1` | `0` | Game 3D nặng cần thêm FPS (khi đã ổn định) |
| **`CUSTOM`** | Tùy người dùng | Tùy người dùng | Tùy người dùng | Tùy người dùng | Tùy người dùng | Chỉnh tay theo từng game |

- Công tắc **`-force-gfx-direct`** ở cấu hình từng game: xử lý lỗi màn hình đen / Unity không khởi tạo được swapchain.
- Gợi ý biến môi trường Turnip nâng cao (khi cần): `TU_DEBUG=noconform` (người dùng tự bật theo từng game trong `extraEnvVarsJson`).

### 5.4 Dọn sạch tiến trình (chống crash khi mở game lần 2)
- Trước khi khởi chạy phiên mới **và** trong hàm `onDestroy()` / khi game thoát:
  1. Dừng `XEnvironment`, `ALSAClient` / PulseAudio, Wine server (`wineserver -k`), các tiến trình con Box64 còn treo thuộc UID ứng dụng.
  2. Xóa các socket/lock tạm trong thư mục runtime (`/tmp/.X11-unix/*`, socket PulseAudio/WinHandler cũ).
  3. Giải phóng lock màn hình và đóng `ForegroundService`.

### 5.5 `LogBridge`
- Móc vào `ProcessHelper.addDebugCallback(...)` của Winlator 11.3 để ghi đồng thời log **Wine + Box64 + DXVK/VKD3D + Turnip/Vortek** vào file log phiên (`sessionId`), giới hạn kích thước an toàn (xoay vòng/cắt bớt nếu vượt 10 MB để tránh đầy bộ nhớ khi game spam log), sau đó đẩy/lưu qua `log_uri` về `GameLauncher`.

---

## 6. Hợp đồng giao tiếp liên APK (Intent & ContentProvider)

### 6.1 Quyền bảo vệ
```xml
<!-- Khai báo trong APK 1 (GameLauncher) -->
<permission
    android:name="com.personal.gamelauncher.permission.RUNTIME_BRIDGE"
    android:protectionLevel="signature" />
```
- `GameLaunchActivity` trong `PCRuntime` đặt `android:exported="true"` và `android:permission="com.personal.gamelauncher.permission.RUNTIME_BRIDGE"`.
- `GameBridgeProvider` trong `GameLauncher` đặt `android:exported="true"` và `android:permission="com.personal.gamelauncher.permission.RUNTIME_BRIDGE"`.

- Khai báo cùng `<permission>` này trong **cả hai APK** để không phụ thuộc thứ tự cài.

### 6.2 Intent khởi chạy (`ACTION_LAUNCH_GAME`)
- **Action:** `com.personal.pcruntime.ACTION_LAUNCH_GAME`
- **Target Component:** `com.personal.pcruntime/.GameLaunchActivity` (Explicit Intent)

| Extra Key | Kiểu | Bắt buộc | Mô tả |
|---|---|---|---|
| `game_id` | `String` | Có | UUID của game trong Room DB |
| `game_name` | `String` | Có | Tên hiển thị trên thông báo `ForegroundService` |
| `exe_path` | `String` | Có | Đường dẫn POSIX đầy đủ tới file `.exe` |
| `working_dir` | `String` | Có | Thư mục gốc của game (sẽ map thành ổ `G:`) |
| `engine_subtype` | `String` | Có | `UNITY_MONO` \| `UNITY_IL2CPP` \| `RENPY_FALLBACK` \| `PC_OTHER` |
| `resolution` | `String` | Có | Vd `"1280x720"` |
| `graphics_driver` | `String` | Có | `"turnip"` \| `"vortek"` |
| `dx_wrapper` | `String` | Có | `"dxvk"` \| `"vkd3d"` \| `"wined3d"` |
| `dxvk_version` | `String` | Có | `"1.10.3"` \| `"2.4.1"` |
| `box64_preset` | `String` | Có | `"UNITY_MONO"` \| `"UNITY_IL2CPP"` \| `"STABILITY"` \| `"PERFORMANCE"` \| `"CUSTOM"` |
| `box64_custom_env` | `String?` | Không | Chuỗi JSON biến môi trường khi `CUSTOM` |
| `exec_args` | `String` | Không | Vd `"-force-gfx-direct"` |
| `force_fullscreen` | `Boolean` | Không | Mặc định `true` |
| `extra_env_vars` | `String?` | Không | Chuỗi JSON biến bổ sung (vd `TU_DEBUG`) |
| `control_profile_id` | `String?` | Không | ID bộ nút ảo đang chọn |
| `log_uri` | `Uri?` | Không | `content://com.personal.gamelauncher.bridge/logs/<sessionId>` |
| `save_sync_uri` | `Uri?` | Không | `content://com.personal.gamelauncher.bridge/saves/<gameId>` |

Cấu hình game truyền bằng extras; bố cục nút ảo do PCRuntime tự lưu theo `control_profile_id`.

Nếu PCRuntime bị hệ thống giết và không trả kết quả, Launcher đánh dấu phiên là "kết thúc bất thường" khi người dùng quay lại.

**Kết quả trả về cho Launcher (`onActivityResult`):**
- `exit_code: Int` (`0` = thoát bình thường, khác `0` = lỗi/văng)
- `crashed: Boolean`
- `duration_ms: Long`
- `error_summary: String?`

### 6.3 ContentProvider (`com.personal.gamelauncher.bridge`)

| URI Route | Thao tác | Mục đích |
|---|---|---|
| `content://com.personal.gamelauncher.bridge/logs/<sessionId>` | `openFile(w)` / `insert` | Ghi log phiên chạy Wine/Box64/DXVK và cập nhật `exit_code`/`error_summary` |
| `content://com.personal.gamelauncher.bridge/saves/<gameId>` | `openFile(r/w)` | Đọc/ghi gói `.zip` sao lưu & khôi phục save giữa `GameLauncher` và `PCRuntime` |

---

## 7. Thiết kế Điều khiển (Giai đoạn 4)

### 7.1 Cho game Unity / PC Runtime
- **Đa chạm đồng thời:** Bộ xử lý chạm tách theo `pointerId` — vừa giữ cụm nút di chuyển (WASD / D-Pad / joystick ảo) bên trái, vừa chạm/kéo chuột bên phải cùng lúc mà không bị nuốt cảm ứng.
- **Nút "Xoay" kết hợp (dành cho game 3D):**
  - Chạm nhanh (`< 200 ms`, di chuyển `< ngưỡng kéo`) → gửi sự kiện **chuột phải (Right-click)**.
  - Giữ + kéo → gửi delta chuột phải xoay camera liên tục.
- **Nút chuột giữa (Middle-click):** Phục vụ các game Unity có zoom/pan bằng nút giữa.
- **Cảm ứng giả chuột 2 chế độ:**
  - `RELATIVE` (như touchpad laptop, có thanh chỉnh độ nhạy).
  - `ABSOLUTE` (chạm đâu bấm đó, tiện cho game 2D/UI/visual novel).
- **Chỉnh bố cục nút ảo ngay trong lúc chơi:** Menu nổi nhỏ → chọn *"Sắp xếp nút"* → kéo thả vị trí, phóng to/thu nhỏ, chỉnh độ mờ, ẩn/hiện từng nút, nút *"Mặc định"* để reset, tự lưu theo `control_profile_id`.
- **Tay cầm vật lý (Xbox / PlayStation / Bluetooth):** Map trục analog, trigger, D-Pad và nút ABXY chuẩn thông qua Android `InputDevice` → `WinHandler` (XInput/DirectInput).

### 7.2 Cho game Ren'Py native
- Cảm ứng gốc trực tiếp của Ren'Py.
- Thanh nút nhanh gọn có thể ẩn/hiện: **Quick Save (`F5` / QS)**, **Quick Load (`F9` / QL)**, **Skip**, **Auto**, **Hide UI**, **Rollback**, **Menu/Back**.
- Hỗ trợ tay cầm qua SDL gamepad mapping.

---

## 8. Cây thư mục & Quy ước đường dẫn

> **Cảnh báo quan trọng về đường dẫn hiện tại:** Thư mục hiện tại là `d:\Wine Androind` có **dấu cách** giữa `Wine` và `Androind`. Android NDK, CMake và một số script Linux rất dễ gặp lỗi đường dẫn khi có dấu cách. **Khuyến nghị đổi tên thành `d:\WineAndroid`** trước khi bắt đầu Giai đoạn 1.

```text
d:\WineAndroid\
├── docs\
│   ├── SPEC.md                          # Tài liệu đặc tả này
│   └── test-logs\                       # Ghi chú kết quả test từng giai đoạn trên máy
├── keys\                                # Keystore cá nhân dùng chung (KHÔNG chia sẻ / KHÔNG push git)
├── launcher\                            # APK 1: GameLauncher (Kotlin + Jetpack Compose / Material 3)
│   ├── app\
│   │   ├── src\main\
│   │   │   ├── java\com\personal\gamelauncher\
│   │   │   │   ├── ui\                  # Library, GameDetail/Config, LogViewer, SaveBackup, Settings
│   │   │   │   ├── data\                # Room DB, Entities, DAOs, Repositories
│   │   │   │   ├── importer\            # ArchiveImporter (ForegroundService), EngineDetector
│   │   │   │   ├── bridge\              # GameBridgeProvider, PcRuntimeLauncher (Intent)
│   │   │   │   └── renpy\               # RenPy7Activity (:renpy7), RenPy8Activity (:renpy8), Overlay
│   │   │   ├── cpp\                     # JNI wrapper cho libarchive (zip/7z/rar streaming)
│   │   │   ├── jniLibs\arm64-v8a\       # librenpython7.so, librenpython8.so (Giai đoạn 5)
│   │   │   └── assets\renpy\            # Core script Python Ren'Py 7.8.7 & 8.x (Giai đoạn 5)
│   │   └── build.gradle.kts
│   └── settings.gradle.kts
├── pc-runtime\                          # APK 2: PCRuntime (fork brunodev85/winlator-app v11.3)
│   ├── app\
│   │   ├── src\main\
│   │   │   ├── java\com\winlator\...    # Lõi Winlator 11.3 (XServer, Wine, Box64, InputControls)
│   │   │   ├── java\com\personal\pcruntime\
│   │   │   │   ├── GameLaunchActivity.java
│   │   │   │   ├── AutoContainerManager.java
│   │   │   │   ├── UnityPresetProvider.java
│   │   │   │   ├── SessionCleaner.java
│   │   │   │   └── LogBridge.java
│   │   │   ├── cpp\                     # Native JNI (winlator, vortekrenderer, gladiorenderer, libadrenotools)
│   │   │   └── assets\                  # RootFS + Box64 + DXVK/VKD3D + Turnip/Vortek/Gladio
│   │   └── build.gradle
│   └── settings.gradle
├── third_party\                         # Ghi chú commit gốc, bản vá, bản sao LICENSE (LGPL-2.1/MIT/zlib/BSD)
└── scripts\                             # Script PowerShell / Bash hỗ trợ build, ký APK, cài ADB, lấy log
```

*(Phần biên dịch `renpy-build` ở Giai đoạn 5 sẽ đặt hoàn toàn bên trong filesystem nội bộ của WSL2, vd `~/renpy-build`, để đạt tốc độ nhanh và tránh lỗi symlink/quyền trên `/mnt/d/`, rồi chỉ sao chép `.so` và assets kết quả sang `launcher\`.)*

---

## 9. Môi trường build & Kiểm tra hiện trạng máy

### 9.1 Hiện trạng máy Windows (kiểm tra ngày `2026-12-31`)
- **Đã có:** `Git`, `WSL` (chưa cài bản phân phối Ubuntu), `OpenJDK 25.0.5` (`C:\Users\Hieu\tools\jdk-25`).
- **Chưa có:** `JDK 17`, `Android SDK / platform-tools (adb)`, `NDK`, `CMake`, `Gradle`, `Python`, `7z`.
- **Dung lượng ổ đĩa trống:** Ổ `C:` **164.1 GB** · Ổ `D:` **96.1 GB** (rất dư dả).
- **Cảnh báo phiên bản Java:** Winlator 11.3 dùng Gradle `8.14.5` + Android Gradle Plugin `8.4.2`, **không tương thích JDK 25**. Cần cài thêm **JDK 17 LTS** song song (chỉ trỏ `JAVA_HOME` trong script build dự án, giữ nguyên JDK 25 trên máy).

### 9.2 Danh sách công cụ cần cài

| Giai đoạn | Công cụ | Lý do |
|---|---|---|
| **Giai đoạn 1–2** | **Eclipse Temurin JDK 17 LTS** | Chạy Gradle/AGP cho cả 2 APK |
| **Giai đoạn 1–2** | **Android SDK Command-Line Tools** *(gọn nhẹ ~4–5 GB, không cần Android Studio)* | Quản lý SDK/NDK/CMake qua `sdkmanager` |
| **Giai đoạn 1–2** | `platform-tools` (`adb`) | Cài APK, kiểm tra `PAGESIZE`, đọc logcat từ Redmi Turbo 3 |
| **Giai đoạn 1–2** | `platforms;android-35`, `build-tools;35.0.0` | Khớp `compileSdk 35` của Winlator 11.3 |
| **Giai đoạn 1** | `ndk;24.0.8215888`, `cmake;3.22.1` | Khớp khai báo gốc của `brunodev85/winlator-app` |
| **Giai đoạn 2** | `ndk;27.2.12479018` | Biên dịch `libarchive` (và dự phòng vá 16KB page size nếu cần) |
| **Giai đoạn 1–5** | **USB Debugging** trên Redmi Turbo 3 | Cài APK trực tiếp qua cáp và debug |
| **Giai đoạn 5** | **WSL2 + Ubuntu 24.04 LTS** (`wsl --install -d Ubuntu-24.04`) | Chạy `renpy/renpy-build` biên dịch `librenpython7.so` & `librenpython8.so` |
| **Giai đoạn 1** | `keys/personal-release.jks` (tạo bằng `keytool`) | Chữ ký chung cho cơ chế bảo mật `signature` giữa 2 APK |

---

## 10. Rủi ro kỹ thuật & Ma trận giảm thiểu

| Mức độ | Rủi ro | Ảnh hưởng | Hướng xử lý cụ thể |
|---|---|---|---|
| **Cao** | **Android 17 + `targetSdk 28` & 16KB Page Size** | Có thể chặn cài hoặc crash khi nạp thư viện native | Chạy `adb shell getconf PAGESIZE` trước. Nếu `16384`: nâng NDK là chưa đủ, phải kiểm tra cả Box64, Wine, rootfs build sẵn. Kiểm tra cài thử trước khi sửa code. |
| **Cao** | **Phantom Process Killer & HyperOS diệt app nền** | Wine + Box64 tạo nhiều tiến trình con → dễ bị tắt đột ngột giữa game | ① Bật *"Tắt giới hạn tiến trình con"* trong Tùy chọn nhà phát triển. ② Đặt Pin của 2 APK thành *"Không hạn chế"*. ③ Chạy `ForegroundService`. Nếu ROM ẩn công tắc trên, chạy 1 lệnh `adb` duy nhất 1 lần từ PC (không cần Shizuku). |
| **Trung bình** | **Xung đột SDL2 (Ren'Py 7) vs SDL3 (Ren'Py 8.6)** | Hai bản dùng chung tên class `org.libsdl.app.SDLActivity` khác chữ ký JNI | Mặc định dùng **Ren'Py `7.8.7` + `8.5.3`** (cùng SDL2, ổn định và gọn nhất). Nếu về sau cần **`8.6.2` (SDL3)**, đổi package Java của bản SDL2 sang `org.libsdl2.app` và vá JNI tương ứng lúc build. |
| **Trung bình** | **File `.7z`/`.rar` lớn gây OOM hoặc bị ngắt nền** | Văng app hoặc báo lỗi hỏng giả khi giải nén | Dùng `libarchive` (C++ NDK) streaming theo khối + chạy trong `ImportForegroundService` + kiểm tra chống Zip Slip. |
| **Trung bình** | **Crash khi mở lại game PC/Unity lần 2** | Tiến trình Wine/XServer/PulseAudio hoặc socket cũ chưa giải phóng | Triển khai `SessionCleaner` chạy cả khi thoát lẫn trước khi khởi chạy phiên mới. |
| **Trung bình** | **Game Unity kén DXVK / Box64** | Màn hình đen, đứng loading, tụt FPS | Gán sẵn preset `UNITY_MONO` / `UNITY_IL2CPP`, công tắc `-force-gfx-direct`, cho đổi nhanh DXVK `2.4.1 ↔ 1.10.3` và `Turnip ↔ Vortek`, gợi ý tự động chỉ khi crash. |
| **Thấp** | **Game Ren'Py gọi DLL Windows riêng** | Không chạy được bằng native ARM64 | Thêm công tắc *"Chạy qua PC Runtime"* cho từng game Ren'Py để mở dự phòng bằng `PCRuntime`. |
| **Thấp** | **Dấu cách trong đường dẫn `d:\Wine Androind`** | Lỗi NDK/CMake khi build | Đổi tên sang `d:\WineAndroid` trước Giai đoạn 1. |

---

## 11. Lộ trình 5 Giai đoạn

### Giai đoạn 1 — Build `PCRuntime` gốc (Winlator 11.3 tối giản cho Adreno 735)
- **Đầu ra:** `pcruntime-stage1.apk` (~125–135 MB)
- **Bước 0:** build `winlator-app` **bản gốc chưa sửa** (ghim commit `6179f85`, repo chưa thấy tag `v11.3`), chạy được 1 game Unity rồi mới cắt driver và đổi package.
- **Công việc:**
  1. Cài JDK 17 LTS, Android SDK Command-Line Tools (`platform-tools`, `android-35`, `build-tools;35.0.0`, `ndk;24.0.8215888`, `cmake;3.22.1`).
  2. Chạy `adb shell getconf PAGESIZE` và kiểm tra cài thử trên Redmi Turbo 3.
  3. Tạo `keys/personal-release.jks`.
  4. Clone `brunodev85/winlator-app` (commit `6179f85`), đổi `applicationId` thành `com.personal.pcruntime`, cắt gọn driver chỉ giữ `Turnip 26.2.0` + `Vortek 3.0` + `Gladio 1.2`, gỡ kết nối tải online, giữ ABI `arm64-v8a`.
  5. Build và ký `pcruntime-stage1.apk`.
- **Kịch bản Test & Nghiệm thu trên Redmi Turbo 3:**
  - Cài đặt thành công trên Android 17 (ghi lại có cần cờ bypass `targetSdk` hay không).
  - Mở app → tự giải nén `rootfs.tzst` hoàn tất không lỗi.
  - Chạy thử **1 game Unity thực tế** của bạn → đạt: vào được gameplay, có hình ảnh đúng màu (Turnip Adreno 735), có âm thanh không rè, thoát ra rồi mở lại lần 2 không crash.

### Giai đoạn 2 — Xây `GameLauncher` + Auto-Container & Giao tiếp liên APK
- **Đầu ra:** `gamelauncher-stage2.apk` + `pcruntime-stage2.apk`
- **Công việc:**
  1. Trên `PCRuntime`: thêm `GameLaunchActivity`, `AutoContainerManager`, `UnityPresetProvider`, `SessionCleaner`, `LogBridge`, quyền `RUNTIME_BRIDGE`.
  2. Trên `GameLauncher`: dựng UI (Compose/Material 3), Room DB, quyền `MANAGE_EXTERNAL_STORAGE`, `libarchive` (`.zip`/`.7z`/`.rar`) trong `ImportForegroundService`, `EngineDetector`, `GameBridgeProvider`, `LogViewer`, sao lưu/khôi phục save Unity (gồm registry).
  3. Tắt mọi tính năng ngoài phạm vi và xác minh chưa có kết nối mạng ngoài (mạng chỉ thêm ở Giai đoạn 3, riêng cho GitHub).
- **Kịch bản Test & Nghiệm thu:**
  - Cài cả 2 APK ký chung khóa.
  - Thêm 1 game Unity từ **thư mục** và 1 game từ **file nén (`.zip`/`.7z`/`.rar`)** → tự nhận đúng engine (Mono/IL2CPP) và chọn đúng `.exe` (không chọn nhầm `UnityCrashHandler`).
  - Bấm 1 chạm từ `GameLauncher` → nhảy thẳng vào game không cần tự tạo container.
  - Đổi cấu hình riêng (độ phân giải, DXVK `1.10.3`/`2.4.1`, preset Box64, `-force-gfx-direct`) → xác nhận thay đổi có hiệu lực ở lần chạy kế tiếp.
  - Kiểm tra **Log Viewer** đọc/xuất được file log sau khi chạy, và **Sao lưu → Xóa thử → Khôi phục save** thành công.

### Giai đoạn 3 — Phát hành GitHub `H18` & cập nhật trong app
- **Đầu ra:** repo `H18`, Release chứa 2 APK và `update.json`, màn hình "Cập nhật" trong Launcher.
- **Test:** cài bản N từ điện thoại, phát hành bản N+1, bấm cập nhật trong app, game và save còn nguyên.

### Giai đoạn 4 — Điều khiển nâng cao & Tối ưu hoàn thiện
- **Đầu ra:** `gamelauncher-stage4.apk` + `pcruntime-stage4.apk`
- **Công việc:**
  1. Hoàn thiện đa chạm WASD + chuột, nút **Xoay** (chạm nhanh = chuột phải, giữ kéo = xoay camera), nút chuột giữa, chế độ chuột `RELATIVE`/`ABSOLUTE`.
  2. Trình **Sắp xếp nút ảo ngay trong game** (kéo thả, đổi cỡ, độ mờ, ẩn/hiện, reset mặc định, lưu vào `control_profiles`).
  3. Tinh chỉnh tay cầm vật lý (Xbox/PlayStation/Bluetooth) .
  4. Tối ưu thời gian mở game, giảm thêm dung lượng APK (strip debug symbols không cần, R8/ProGuard) và chốt bộ `third_party/LICENSES/`.
- **Kịch bản Test & Nghiệm thu:**
  - Test thực tế game Unity 3D: vừa giữ WASD vừa kéo xoay camera mượt không nhảy cảm ứng.
  - Chỉnh bố cục nút ngay trong game, thoát ra mở lại vẫn giữ đúng vị trí đã lưu.
  - Test tay cầm Bluetooth (nếu có) và toàn bộ luồng backup/restore/log trên Unity.

### Giai đoạn 5 — (Làm sau cùng) Tích hợp Ren'Py 7 & 8 native ARM64 vào `GameLauncher`
- **Đầu ra:** `gamelauncher-stage5.apk` (mục tiêu ~75–85 MB)
- **Công việc:**
  1. Cài WSL2 + Ubuntu 24.04 LTS và các gói biên dịch Linux.
  2. Chạy `renpy/renpy-build` trong `~/renpy-build` để biên dịch **`librenpython7.so`** (`7.8.7`) và **`librenpython8.so`** (`8.5.3`), loại bỏ `play-core`/`renpyiap`.
  3. Tích hợp `RenPy7Activity` (`:renpy7`) và `RenPy8Activity` (`:renpy8`), cô lập `savedir` theo `gameId`, ghi log Python traceback.
  4. Nối nút sao lưu/khôi phục save Ren'Py và tùy chọn *"Chạy qua PC Runtime"* dự phòng.
- **Kịch bản Test & Nghiệm thu:**
  - Thêm **1 game Ren'Py 7** và **1 game Ren'Py 8** bản PC → tự phân loại đúng `RENPY_7` / `RENPY_8`.
  - Bấm chạy native mượt, hình ảnh + âm thanh + chuyển cảnh ổn định.
  - Chuyển qua lại giữa game Ren'Py 7 và Ren'Py 8 không xung đột, RAM được giải phóng khi thoát.
  - Save/Load trong game, sao lưu/khôi phục save `.zip`, và đọc được `traceback.txt` khi cố ý test lỗi.

---

## 12. Checklist để bạn rà soát & chốt trước khi vào Giai đoạn 1

Hãy kiểm tra lại các điểm dưới đây — nếu cần sửa điểm nào cứ nhắn, nếu đồng ý hết chỉ cần báo **"duyệt"** để tôi bắt đầu Giai đoạn 1:

- [ ] **Nền tảng PC Runtime:** `brunodev85/winlator-app` v11.3 (`LGPL-2.1`), chỉ giữ `Turnip 26.2.0` + `Vortek 3.0` + `Gladio 1.2` (cấm driver Qualcomm độc quyền).
- [ ] **(Giai đoạn 5) Cặp phiên bản Ren’Py native:** **`7.8.7` (Python 2.7, SDL2) + `8.5.3` (Python 3, SDL2)** — *hoặc đổi sang `8.6.2` (SDL3) nếu bạn có game cụ thể cần `8.6`.*
- [ ] **Đổi tên thư mục làm việc:** Đổi `d:\Wine Androind` → **`d:\WineAndroid`** (bỏ dấu cách để tránh lỗi NDK/CMake).
- [ ] **Bộ công cụ Android:** Dùng **Android SDK Command-Line Tools gọn nhẹ** + **JDK 17 LTS song song** (giữ nguyên JDK 25 trên máy).
- [ ] **Tính năng tùy chọn chưa đưa vào v1:** *"Ngụy trang biểu tượng/tên app"* (đổi tên qua `activity-alias`) — hiện **chưa thêm** để giữ đúng phạm vi gọn sạch; nếu bạn muốn thêm vào Giai đoạn 4 hãy báo.
- [ ] **GitHub:** repo `H18` để công khai (tải được không cần token).

---

## 13. Phát hành qua GitHub Releases & cập nhật trong app

### 13.1 Repo `H18`
- Để **Public**: app tải thẳng, không phải nhúng token. Không nhúng token GitHub vào APK trong mọi trường hợp.
- Công khai APK là phát hành lại: phải kèm mã nguồn đã sửa (LGPL-2.1) và file giấy phép.
- Không đưa lên repo: keystore `.jks`, mật khẩu, file game, save, log cá nhân.

### 13.2 Mỗi Release gồm
- `GameLauncher-<version>.apk`, `PCRuntime-<version>.apk`
- `update.json`: với mỗi APK có `versionCode`, `versionName`, `url`, `size`, `sha256`, ghi chú thay đổi.

Cả hai APK có mặt trong mọi Release, để link "latest" luôn đủ file.

### 13.3 Cập nhật trong app
1. Người dùng bấm "Kiểm tra cập nhật" (tùy chọn: tự kiểm tra khi mở app, mặc định tắt).
2. Launcher đọc `https://github.com/<tài khoản>/H18/releases/latest/download/update.json`.
3. So `versionCode` của cả Launcher và PCRuntime đang cài.
4. Tải APK qua HTTPS, kiểm tra `size`, `sha256`; sai thì xóa.
5. Cài bằng `PackageInstaller`. Lần đầu phải cho phép "Cài ứng dụng không xác định"; Android có thể hỏi xác nhận mỗi lần.
6. Cập nhật PCRuntime trước, Launcher sau cùng.

### 13.4 Điều kiện bắt buộc
- Luôn ký bằng **cùng một keystore** và tăng `versionCode`. Mất keystore thì phải gỡ app cài lại, mất dữ liệu trong app. Sao lưu keystore ở nơi riêng.
- Khi bản mới đổi rootfs/Box64/DXVK, PCRuntime phải nâng cấp mà không xóa save.

### 13.5 Script phát hành
`scripts/release` build, ký, tính SHA-256, tạo `update.json` rồi đăng bằng GitHub CLI (`gh release create`).
