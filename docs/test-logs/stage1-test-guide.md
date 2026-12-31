# Hướng dẫn Test Giai đoạn 1 trên Redmi Turbo 3

## 1. File APK đã build
| File | Đường dẫn | Mục đích |
|---|---|---|
| `winlator-orig-6179f85.apk` | `D:\WineAndroid\dist\stage1\winlator-orig-6179f85.apk` | Bản gốc Winlator 11.3 (commit `6179f85`), chưa chỉnh sửa — dùng để test **Bước 0** đối chiếu |
| `pcruntime-stage1.apk` | `D:\WineAndroid\dist\stage1\pcruntime-stage1.apk` | Bản `PC Runtime` (`com.personal.pcruntime`) đã cắt gọn driver cho Adreno 735, khóa tải online, ký bằng keystore cá nhân |

Hai APK có `applicationId` khác nhau nên **cài song song** được trên cùng máy mà không đụng nhau.

---

## 2. Kết nối điện thoại & kiểm tra thông số Android 17 (chỉ làm 1 lần)
Bật **Tùy chọn nhà phát triển → Gỡ lỗi USB (USB Debugging)** trên Redmi Turbo 3, cắm cáp vào PC rồi mở PowerShell chạy:

```powershell
# Thêm đường dẫn adb vào phiên PowerShell hiện tại
$adb = "C:\Users\Hieu\tools\android-sdk\platform-tools\adb.exe"

# 1) Kiểm tra máy đã kết nối và bấm "Cho phép" trên màn hình điện thoại
& $adb devices

# 2) Kiểm tra kích thước trang bộ nhớ (4096 = 4KB chuẩn; 16384 = 16KB cần build lại cả Box64/Wine)
& $adb shell getconf PAGESIZE

# 3) Xem model và phiên bản Android
& $adb shell getprop ro.product.model
& $adb shell getprop ro.build.version.release
```

> **Ghi chú:** Nếu `getconf PAGESIZE` trả về `4096` thì dùng hoàn toàn bình thường. Nếu trả về `16384` hãy gửi kết quả để tôi chuyển phương án xử lý 16KB page size.

---

## 3. Tắt giới hạn tiến trình con (tránh bị HyperOS/Android 17 giết game)
Không cần root hay Shizuku:
- Trên Redmi Turbo 3: **Tùy chọn nhà phát triển → Tắt giới hạn tiến trình con (Disable child process restrictions)** → Bật.
- Cài đặt pin cho `Winlator` và `PC Runtime` → **Không hạn chế (Unrestricted)**.

Nếu ROM ẩn công tắc trên, chạy 1 lệnh `adb` 1 lần:
```powershell
& $adb shell device_config put activity_manager max_phantom_processes 2147483647
```

---

## 4. Cài đặt 2 APK

```powershell
# Cài bản gốc đối chiếu (Bước 0)
& $adb install "D:\WineAndroid\dist\stage1\winlator-orig-6179f85.apk"

# Cài bản PC Runtime đã cắt gọn
& $adb install "D:\WineAndroid\dist\stage1\pcruntime-stage1.apk"
```

> Nếu Android 17 chặn cài do `targetSdkVersion = 28`, thêm cờ `--bypass-low-target-sdk-block`:
> ```powershell
> & $adb install --bypass-low-target-sdk-block "D:\WineAndroid\dist\stage1\pcruntime-stage1.apk"
> ```

---

## 5. Checklist Test 1 game Unity thực tế
1. Mở **`PC Runtime`**, chờ giải nén `rootfs.tzst` hoàn tất (chỉ chạy lần đầu).
2. Xác nhận mục **Graphics Driver → OpenGL** chỉ còn `Gladio`, **Vulkan** còn `Turnip` (mặc định cho Adreno 735) và `Vortek`.
3. Xác nhận mục **Import Profile / Install Component** không còn nút tải từ Internet.
4. Chạy thử 1 game Unity bạn sở hữu (preset khuyến nghị: `STRONGMEM=1`, `SAFEFLAGS=1`, `BIGBLOCK=0` cho Mono hoặc `2` cho IL2CPP; nếu đen màn hình thêm `-force-gfx-direct`).
5. Kiểm tra:
   - [ ] Cài thành công (có cần `--bypass-low-target-sdk-block` không?)
   - [ ] Vào được gameplay, hình ảnh đúng màu với Turnip 26.2.0
   - [ ] Âm thanh rõ, không rè
   - [ ] Thoát game rồi mở lại **lần 2** không bị văng
   - [ ] Chụp/gửi lại log nếu có lỗi: `& $adb logcat -d -s AndroidRuntime:E DEBUG:F > D:\WineAndroid\docs\test-logs\stage1-crash.log`
