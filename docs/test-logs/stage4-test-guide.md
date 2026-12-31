# Hướng dẫn Test Điều khiển Nâng cao (Giai đoạn 4)

## Các tính năng đã thêm trong `PCRuntime-1.0.0.apk`
- **Đa chạm đồng thời:** Đã sửa lỗi `ACTION_MOVE` trong `InputControlsView` và xây lớp phủ `UnityControlsOverlay` quản lý độc lập từng `pointerId`. Vừa giữ `W/A/S/D/Shift/Space` bên trái, vừa chạm/kéo chuột bên phải mượt mà.
- **Nút "Xoay" kết hợp:**
  - Chạm nhanh (`< 200 ms`) → **Chuột phải (Right-click)**
  - Giữ + kéo → **Xoay camera liên tục** (giữ chuột phải + gửi delta)
- **Nút "Giữa" (Middle-click)** và **Nút "Trái" (Left-click)**.
- **Chế độ chuột:** Chuyển đổi nhanh **Tương đối (Relative)** ↔ **Tuyệt đối (Absolute)** và chỉnh độ nhạy (`Nhạy-` / `Nhạy+`).
- **Sắp xếp nút trực tiếp trong game:**
  - Bấm nút **🎮** góc trên phải → mở thanh nhanh (`Nút ảo`, `Sắp xếp`, `Chuột`, `Nhạy-`, `Nhạy+`, `WASD`, `P&C`).
  - Hoặc **nhấn giữ 🎮** → vào thẳng chế độ **Sắp xếp nút**: kéo thả từng nút, bấm `Cỡ-`/`Cỡ+`, `Mờ-`/`Đậm+`, `Ẩn/Hiện`, `Mặc định`, bấm **`Xong`** để lưu theo `control_profile_id` riêng của từng game.
- **Tay cầm vật lý:** Không chặn `KeyEvent`/`GenericMotionEvent` của tay cầm Xbox/PlayStation/Bluetooth để `WinHandler` xử lý XInput/DirectInput đầy đủ.

## Checklist test trên Redmi Turbo 3
- [ ] Mở game Unity 3D từ `GameLauncher` → bấm **🎮 → Nút ảo**.
- [ ] Vừa giữ `W` vừa kéo màn hình bên phải để di chuyển + xoay góc nhìn cùng lúc.
- [ ] Thử chạm nhanh nút **`Xoay`** (= chuột phải) và giữ kéo nút **`Xoay`** (= xoay camera).
- [ ] Thử nút **`Giữa`** (zoom/pan nếu game hỗ trợ).
- [ ] Nhấn giữ **🎮** → kéo 1 nút sang vị trí mới → tăng cỡ → bấm **`Xong`** → thoát game và mở lại → xác nhận nút vẫn nằm đúng vị trí vừa lưu.
- [ ] Kết nối tay cầm Bluetooth (nếu có) và xác nhận analog/trigger/ABXY hoạt động.
