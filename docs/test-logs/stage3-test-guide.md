# Hướng dẫn Phát hành GitHub `H18` & Test Cập nhật trong App (Giai đoạn 3)

## 1. Tạo gói Release cục bộ (Dry-run, chưa đẩy lên GitHub)
```powershell
powershell -ExecutionPolicy Bypass -File D:\WineAndroid\scripts\release.ps1 -Version "1.0.0" -SkipBuild
```
Đầu ra nằm tại `D:\WineAndroid\dist\release\`:
- `PCRuntime-1.0.0.apk`
- `GameLauncher-1.0.0.apk`
- `update.json` (chứa `versionCode`, `versionName`, `url`, `size`, `sha256`, `notes` cho cả 2 APK)

## 2. Khi bạn sẵn sàng tạo repo Public `Deptraibidat/H18` trên GitHub
> **Lưu ý LGPL-2.1:** Công khai APK có chứa Winlator/Wine là phát hành lại, nên cần kèm mã nguồn đã sửa và thư mục giấy phép (`third_party/LICENSES/`). **Tuyệt đối không đẩy** `keys/`, mật khẩu keystore, game, save hay log cá nhân.

Chạy lệnh sau để đăng Release:
```powershell
powershell -ExecutionPolicy Bypass -File D:\WineAndroid\scripts\release.ps1 -Version "1.0.0" -Repo "Deptraibidat/H18" -Notes "Phát hành v1.0.0" -SkipBuild -Publish
```

## 3. Test cập nhật trong app
1. Cài bản `N` (ví dụ `stage2`: Launcher code `1`, PCRuntime code `2`).
2. Đăng bản `N+1` (`1.0.0`: Launcher code `2`, PCRuntime code `3`) lên GitHub Release.
3. Mở **Game Launcher** → bấm biểu tượng **Cập nhật** trên thanh trên cùng → bấm **"Kiểm tra cập nhật"**.
4. Bật quyền *"Cài ứng dụng không xác định"* (lần đầu).
5. Cài **Bước 1: PC Runtime**, sau đó **Bước 2: Game Launcher**.
6. Xác nhận **toàn bộ game và file save vẫn còn nguyên vẹn**.
7. Xác nhận công tắc **"Tự kiểm tra khi mở app"** mặc định đang **Tắt**.
