# Hướng dẫn Test Giai đoạn 2 trên Redmi Turbo 3

## 1. File APK Giai đoạn 2 (ký chung 1 keystore cá nhân)
| APK | Đường dẫn | `applicationId` | Quyền mạng |
|---|---|---|---|
| `pcruntime-stage2.apk` | `D:\WineAndroid\dist\stage2\pcruntime-stage2.apk` | `com.personal.pcruntime` | Khóa tải online |
| `gamelauncher-stage2.apk` | `D:\WineAndroid\dist\stage2\gamelauncher-stage2.apk` | `com.personal.gamelauncher` | **Không khai báo `INTERNET`** |

Hai APK được bảo vệ bởi quyền tùy biến `com.personal.gamelauncher.permission.RUNTIME_BRIDGE` (`protectionLevel="signature"`) nên **chỉ 2 APK ký cùng keystore này mới gọi Intent và đọc/ghi save/log của nhau được**.

---

## 2. Cài đặt cả 2 APK

```powershell
$adb = "C:\Users\Hieu\tools\android-sdk\platform-tools\adb.exe"

# Cài PC Runtime (nếu Android 17 chặn targetSdk 28 thì thêm --bypass-low-target-sdk-block)
& $adb install -r "D:\WineAndroid\dist\stage2\pcruntime-stage2.apk"

# Cài Game Launcher
& $adb install -r "D:\WineAndroid\dist\stage2\gamelauncher-stage2.apk"
```

---

## 3. Checklist kiểm thử đầy đủ
1. **Cấp quyền ban đầu:**
   - Mở **Game Launcher** → bấm **"Cấp quyền"** ở banner đầu trang → bật *"Truy cập tất cả tệp" (All files access)*.
   - Xác nhận dòng trạng thái dưới tiêu đề hiện **`PC Runtime v1.0.0-stage2 · Sẵn sàng`**.
2. **Thêm game từ thư mục:**
   - Bấm nút **+** → **"Từ thư mục đã giải nén"** → chọn thư mục 1 game Unity.
   - Xác nhận tự nhận đúng `Unity Mono` hoặc `Unity IL2CPP` và tự chọn đúng `<Game>.exe` (không chọn nhầm `UnityCrashHandler64.exe`).
3. **Thêm game từ file nén (`.zip` / `.7z` / `.rar`):**
   - Bấm nút **+** → **"Từ file nén (.zip / .7z / .rar)"**.
   - Trong lúc giải nén, thu nhỏ app về màn hình chính → xác nhận tiến trình nền (`ForegroundService`) vẫn chạy và hiện thông báo tiến độ, không bị hệ thống tắt giữa chừng.
   - Có thể bấm **"Hủy"** giữa chừng để xác nhận dọn thư mục tạm sạch.
4. **Bấm 1 chạm là chạy (không cần tự tạo container):**
   - Bấm **"Chơi"** → lần đầu `PC Runtime` tự giải nén `rootfs.tzst` và tự tạo `Container-1` ngầm, map thư mục game vào ổ `G:`, rồi nhảy thẳng vào game.
   - Chơi thử → thoát → bấm **"Chơi"** lại lần 2 để xác nhận `SessionCleaner` dọn sạch tiến trình, không bị crash lần 2.
5. **Cấu hình riêng từng game:**
   - Vào **"Cấu hình"** → thử đổi độ phân giải (`960x540` ↔ `1280x720`), DXVK (`2.4.1` ↔ `1.10.3`), Preset Box64 (`Unity Mono` / `Unity IL2CPP` / `Stability` / `Performance` / `Custom`), bật `-force-gfx-direct`, lưu lại và chạy lại.
6. **Log Viewer & Hộp thoại khôi phục lỗi:**
   - Mở nút **Log** → xem log phiên vừa chạy, thử tìm từ khóa, bật lọc **"Chỉ lỗi"**, bấm sao chép và xuất file `.log` ra `Downloads/GameLauncherLogs/`.
   - Xác nhận hộp thoại gợi ý 1 chạm **chỉ hiện khi game thoát bất thường**, không hiện làm phiền trước lúc mở game.
7. **Sao lưu & Khôi phục Save (kèm Registry PlayerPrefs):**
   - Chơi tạo 1 bản save trong game Unity.
   - Vào **"Cấu hình"** → kiểm tra mục `Company (Unity)` & `Product (Unity)` (tự đọc từ `app.info` nếu có) → bấm **"Sao lưu save ngay (.zip)"**.
   - Xóa save trong game → bấm **"Khôi phục"** → mở lại game xác nhận save và thiết lập PlayerPrefs quay lại nguyên vẹn.
