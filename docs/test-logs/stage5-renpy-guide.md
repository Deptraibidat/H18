# Hướng dẫn Giai đoạn 5 — Ren'Py 7 & 8 Native ARM64 (WSL2)

## 1. Vì sao Giai đoạn 5 đang tạm dừng trong phiên này?
- Máy Windows hiện **chưa bật / chưa cài bản phân phối Linux trên WSL2** (`wsl.exe --status` trống; việc kiểm tra/bật tính năng Windows yêu cầu quyền **Administrator** và có thể cần khởi động lại máy).
- `renpy/renpy-build` chỉ hỗ trợ biên dịch từ môi trường **Linux** (cần `debootstrap`, `clang/llvm`, `python3-dev`, `libtool`, ...).

## 2. Phát hiện quan trọng đã kiểm tra trực tiếp trên GitHub ngày 2026-12-31
- Các tag chính thức đã xác minh:
  - **Ren'Py 7 (Python 2.7, SDL2):** `7.8.7.25031702` trên nhánh `renpy/renpy-build` **`fix-7`**.
  - **Ren'Py 8.5 (Python 3, SDL2 cuối cùng):** `8.5.3.26051504`.
  - **Ren'Py 8.6 (Python 3, SDL3):** `8.6.2.26112614` (`master` của `renpy-build` hiện đã chuyển sang **`libsdl3-dev`**!).
- Do đó, khi build **`8.5.3`**, cần ghim `renpy-build` về commit trước khi chuyển sang SDL3; nếu chọn **`8.6.2`**, bắt buộc đổi tên package Java bản SDL2 (`org.libsdl.app` → `org.libsdl2.app`) + ký hiệu JNI tương ứng để không đụng độ class trong cùng DEX.

## 3. Các bước bật WSL2 (chạy PowerShell bằng Run as Administrator 1 lần)
```powershell
wsl --install -d Ubuntu-24.04
```
Khởi động lại máy (nếu được yêu cầu), mở Ubuntu 24.04 lần đầu để tạo user Linux, rồi chạy:
```bash
bash /mnt/d/WineAndroid/scripts/build-renpy-wsl.sh
```

## 4. Tích hợp vào `GameLauncher` (sau khi có `.so`)
- Đặt `librenpython7.so` và `librenpython8.so` vào `launcher/app/src/main/jniLibs/arm64-v8a/`.
- Đổi package Java cho ít nhất một bản (`org.renpy.android` → `org.renpy7.android`) vì cả 2 chạy chung 1 DEX.
- Khai báo `RenPy7Activity` (`android:process=":renpy7"`) và `RenPy8Activity` (`android:process=":renpy8"`) trong `AndroidManifest.xml`.
- Loại bỏ hoàn toàn `play-core` và `renpyiap`.
- Truyền `ANDROID_PUBLIC`, `ANDROID_PRIVATE`, `RENPY_LOG_DIR` và `savedir` tách theo `gameId`.
