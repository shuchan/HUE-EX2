# Mở khóa ADB cho màn hình Geely EX2 (để cài HUE-EX2)

Làm một lần duy nhất, mất khoảng 15 phút. Sau đó cài HUE-EX2 qua Wi-Fi, và từ lần sau app tự cập nhật.

> **Tự chịu trách nhiệm.** Đây là cách của cộng đồng, không phải của Geely hay đại lý. Làm sai có thể khiến màn hình chạy lỗi, phải khôi phục cài đặt gốc. Chỉ làm khi xe đỗ, ở số P.

## 1. Xem xe của bạn có làm được không

Vào **Cài đặt xe → Xe của tôi** (mục cuối cùng) để xem phiên bản phần mềm.

| Phiên bản | Tải gói mở khóa |
|---|---|
| 1111 | [3C6025_SW0E22H0128H111100000_user_995.zip](https://github.com/shuchan/HUE-EX2/raw/main/mo-khoa-adb/3C6025_SW0E22H0128H111100000_user_995.zip) |
| 1114, 1121 | [3C6025_SW0E22H0306H111400000_user_995.zip](https://github.com/shuchan/HUE-EX2/raw/main/mo-khoa-adb/3C6025_SW0E22H0306H111400000_user_995.zip) |
| 1136 đến 1141 | Cách khác, xem thư mục "Xe 1136-1141" trong [thư mục chia sẻ](https://drive.google.com/drive/folders/1C-RY92MNmg7f-H0b-pO4vWh-dzMkq9nu). Hướng dẫn này không áp dụng. |

Chỉ áp dụng cho màn hình IHU629G chạy Flyme Auto (EX2 đời đầu).

**Gói này làm gì:** gói kiểm tra đúng màn hình IHU629G, ghi một dòng `persist.adb.tcp.port=5555` để bật ADB qua Wi-Fi, rồi cố ý dừng lại. Gói không xóa và không thay file hệ thống nào. Hai gói có cùng một `update.zip`, chỉ khác tên thư mục. Gói miễn phí: ai bán file này cho bạn là lừa.

Mã SHA-256 để kiểm tra file tải về:
- 1111: `768372f061a6e902d81ce2cf5fcf7fb35256219802bfa58813ce0516a25e54d1`
- 1114/1121: `a0279aa7e107f06aa09cf200a66929e90529d2fc8afe03183623e1fe70db5b64`

## 2. Chuẩn bị

- Một USB định dạng **FAT32**. USB trên 32 GB thì dùng công cụ [guiformat](https://ridgecrop.co.uk/index.htm?guiformat.htm) để định dạng.
- Máy tính có **adb**: tải [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools) của Google rồi giải nén.
- Wi-Fi nhà hoặc điểm phát Wi-Fi từ điện thoại, để màn hình xe và máy tính cùng một mạng.

## 3. Chép gói vào USB

Giải nén gói đã tải, rồi chép **nguyên thư mục** vào gốc USB. Đúng cấu trúc là:

```
USB:\3C6025_SW0E22H0306H111400000_user_995\OS\update.zip
```

Giữ nguyên `update.zip`, **không giải nén** file này. Thư mục `__MACOSX` (nếu có) thì bỏ, không cần chép.

## 4. Mã mở menu ẩn

Mã tính theo **ngày giờ đang hiện trên màn hình xe**:

- **Engineering Mode:** `#*` + (tháng + 10) + ngày + giờ
- **Dialer Mode:** `#*` + (tháng + 5) + ngày + giờ

Giờ tính theo kiểu 12 giờ, luôn 2 chữ số (19 giờ là `07`). Ví dụ lúc 19:25 ngày 20/07:

| Menu | Cách tính | Mã |
|---|---|---|
| Engineering Mode | 07+10=17, ngày 20, giờ 07 | `#*172007` |
| Dialer Mode | 07+5=12, ngày 20, giờ 07 | `#*122007` |

## 5. Cài gói mở khóa

1. Cắm USB vào xe, chờ màn hình báo đã nhận USB.
2. **Tắt Bluetooth** để xe ngắt kết nối với điện thoại.
3. Mở app **Điện thoại**, nhập mã **Engineering Mode** trên bàn phím số. Menu ẩn tự mở.
4. Bấm vào mục **tô màu xanh lá** để cài gói. Xe tự khởi động lại và cài.
5. Cuối quá trình màn hình **báo lỗi: đây là chuyện bình thường**. Lúc đó bấm giữ nút **bài trước** trên vô lăng tới khi xe khởi động lại.

Sau khi khởi động lại, ADB đã được mở khóa.

## 6. Bật ADB qua Wi-Fi

1. Mở lại **Engineering Mode** (mã mới theo giờ hiện tại). Bấm mục **tô màu xanh dương** để vào cài đặt Wi-Fi, rồi kết nối vào Wi-Fi của bạn.
2. Ghi lại **địa chỉ IP** hiện ở cột bên trái, ví dụ `192.168.1.50`.
3. Bấm Home để thoát. Mở **Điện thoại**, nhập mã **Dialer Mode**, rồi bấm nút **ADB** một lần.

## 7. Cài HUE-EX2

Tải `HUE-EX2.apk` ở [Releases](https://github.com/shuchan/HUE-EX2/releases/latest). Mở cửa sổ lệnh trong thư mục Platform Tools rồi chạy:

```
adb connect 192.168.1.50:5555
adb install -r HUE-EX2.apk
```

Thay `192.168.1.50` bằng IP của xe bạn. Thấy `Success` là xong: mở **HUE-EX2** trong danh sách app của xe.

Không quen gõ lệnh thì dùng [ADB AppControl](https://adbappcontrol.com/en/): nhập IP của xe, bấm kết nối, rồi chọn **Install** và chọn file APK.

## Gặp lỗi?

| Lỗi | Cách xử lý |
|---|---|
| Nhập mã không mở menu | Kiểm tra lại tháng, ngày, giờ theo đồng hồ **trên xe**. Giờ phải là kiểu 12 giờ, 2 chữ số. |
| Xe không nhận gói | USB phải là FAT32. Thư mục gói phải nằm ở gốc USB và `update.zip` phải giữ nguyên. |
| `adb connect` không được | Máy tính và xe phải cùng một Wi-Fi. Bật lại nút ADB trong Dialer Mode. |
| Muốn trả xe về như cũ | **Cài đặt xe → Xe của tôi → Khôi phục cài đặt gốc**. Thao tác này xóa hết app đã cài và khóa ADB lại. |

---
Viết lại ngắn gọn từ [hướng dẫn của ngochoangimsat trên xethongminh.net](https://xethongminh.net/threads/huong-dan-mo-khoa-va-cai-dat-phan-mem-cho-man-hinh-xe-geely-ex2.5527/) và [thư mục chia sẻ "Cài Màn hình Ex2"](https://drive.google.com/drive/folders/1C-RY92MNmg7f-H0b-pO4vWh-dzMkq9nu). Gói mở khóa do cộng đồng EX2 làm (lời nhắn trong gói bằng tiếng Nga và tiếng Bồ Đào Nha), không phải của HUE-EX2. Ở đây chép lại nguyên vẹn, không sửa gì, để tải nhanh hơn.
