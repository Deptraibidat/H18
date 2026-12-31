# Thông báo Mã nguồn Mở Bên thứ ba (Third-Party Open-Source Notices)

Dự án Android cá nhân này được xây dựng hoàn toàn từ các thành phần mã nguồn mở, không chứa file nhị phân độc quyền hay mã dịch ngược.

| Thành phần | Kho mã nguồn | Giấy phép | Tệp giấy phép |
|---|---|---|---|
| **Winlator** (`v11.3`, commit cố định `6179f85`) | `https://github.com/brunodev85/winlator-app` | LGPL-2.1 | `WINLATOR-LGPL-2.1.txt` |
| **Vortek** (Vulkan wrapper, tích hợp qua Winlator) | `https://github.com/brunodev85/vortek` | LGPL-2.1 | Xem kho mã nguồn Winlator |
| **Gladio** (OpenGL→GLES wrapper, tích hợp qua Winlator) | `https://github.com/brunodev85/gladio` | LGPL-2.1 | Xem kho mã nguồn Winlator |
| **Wine** (`10.10-custom`, trong `rootfs.tzst`) | `https://github.com/brunodev85/wine-10.10-custom` | LGPL-2.1+ | Xem WineHQ / Winlator |
| **Box64** (`0.4.4`, trong `assets/box64/`) | `https://github.com/ptitSeb/box64` | MIT | Xem kho mã nguồn Box64 |
| **DXVK** (`1.10.3`, `2.4.1`, trong `assets/dxwrapper/`) | `https://github.com/doitsujin/dxvk` | zlib | Xem kho mã nguồn DXVK |
| **Mesa Turnip** (`26.2.0`, Adreno 735) | `https://github.com/brunodev85/mesa3d-custom` | MIT | Xem kho mã nguồn Mesa3D |
| **libarchive** (`3.8.12`, giải nén streaming `.zip`/`.7z`/`.rar`) | `https://github.com/libarchive/libarchive` | BSD-2-Clause | `LIBARCHIVE-BSD-2-Clause.txt` |
| **XZ Utils / liblzma** (`5.8.5`, liên kết tĩnh cho `.7z`/`.xz`) | `https://github.com/tukaani-project/xz` | 0BSD | `XZ-0BSD.txt` |

Lưu ý: Dự án chủ động loại bỏ các driver độc quyền trích từ ROM Qualcomm (`v837`/`v840`) và `unrar` (không đạt chuẩn OSI).
Lưu ý: Nếu phân phối công khai các APK kế thừa từ thành phần LGPL-2.1 (Winlator, Wine, Vortek, Gladio), cần công bố kèm mã nguồn phần đã chỉnh sửa và đầy đủ văn bản giấy phép tương ứng.
