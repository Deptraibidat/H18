# H18 — Trình chạy game Unity & Ren'Py cá nhân trên Android

Hệ thống 2 APK Android mã nguồn mở hoàn toàn, dùng cho mục đích cá nhân để quản lý và chạy các game Windows **Unity** đã sở hữu (và dự kiến hỗ trợ **Ren'Py 7/8** native ARM64 ở Giai đoạn 5), tối ưu cho **Redmi Turbo 3** (Snapdragon 8s Gen 3 / Adreno 735, Android 17, non-root).

## Kiến trúc (2 APK)

| APK | Package ID | Mô tả |
|---|---|---|
| **H18 Player** | `com.personal.gamelauncher` | Giao diện tối phẳng kiểu công cụ kỹ thuật (`#000000`/`#0D1117`/`#0A84D6`), lưới thư viện 2 cột, nhập game streaming từ `.zip`/`.7z`/`.rar` (`libarchive`), tự nhận diện engine, cấu hình riêng từng game, Log Viewer, sao lưu save Unity + Registry, cập nhật trong app qua GitHub Releases (không BOM) và gửi log lên GitHub Issues (không cần bật PC 24/7). |
| **H18 PC Runtime** | `com.h18.pcrt` | Bản fork độc lập từ `brunodev85/winlator-app` (commit `6179f85`, LGPL-2.1). Vá đường dẫn Glibc dạng streaming giữ nguyên độ dài byte (`/data/data/com.winlator` -> `/data/data/com.h18.pcrt`) nên chạy song song an toàn với các app Winlator khác trên cùng điện thoại. Cắt gọn driver cho **Adreno 735** (`Turnip 26.2.0`, `Vortek 3.0`, `Gladio 1.2` + `DXVK 1.10.3/2.4.1` + `VKD3D 2.14.1`), Auto-Container (ánh xạ ổ `G:` + tách riêng save), preset Box64 cho Unity, cảm ứng đa chạm + nút `Xoay` + chỉnh bố cục trực tiếp và hỗ trợ gamepad. |

Cả 2 APK được ký cùng một personal keystore và giao tiếp qua Explicit Intent + `ContentProvider`, bảo vệ bởi quyền mức `signature` (`com.personal.gamelauncher.permission.RUNTIME_BRIDGE`).

## Cài đặt & Cập nhật trong app

1. Tải cả 2 file `PCRuntime-<version>.apk` và `GameLauncher-<version>.apk` từ [Releases](https://github.com/Deptraibidat/H18/releases/latest).
2. Cài đặt cả 2 APK (giữ cùng chữ ký keystore khi nâng cấp để bảo toàn file save và quyền cầu nối liên APK).
3. Trong **H18 Player**, mở mục **Cập nhật** và bấm **Kiểm tra cập nhật** (tự kiểm tra khi mở app mặc định tắt).
   - Đọc `https://github.com/Deptraibidat/H18/releases/latest/download/update.json` qua HTTPS (không nhúng token).
   - Kiểm tra chính xác `size` và `sha256` trước khi cài (tự xóa nếu sai lệch).
   - Cập nhật **H18 PC Runtime** trước, sau đó đến **H18 Player**.

## Tài liệu & Giấy phép

- Đặc tả kỹ thuật: [docs/SPEC.md](docs/SPEC.md)
- Hướng dẫn test từng giai đoạn: [docs/test-logs/](docs/test-logs/)
- Thông báo & giấy phép mã nguồn mở: [third_party/LICENSES/THIRD-PARTY-NOTICES.md](third_party/LICENSES/THIRD-PARTY-NOTICES.md)

Kho mã nguồn này không lưu khóa ký (signing key), mật khẩu, game cá nhân, file save, log hay token.
