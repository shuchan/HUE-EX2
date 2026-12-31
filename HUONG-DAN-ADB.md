# Cài HUE-EX2 lên màn hình Geely EX2

Có hai cách, tùy xe bạn đã mở khóa ADB chưa:

- **[Cách 1](#cách-1-xe-chưa-mở-khóa-adb-dùng-usb)**: xe **chưa mở khóa ADB** (dùng USB). Gói cài sẵn, mở khóa và cài app trong **một lần**, không cần gõ lệnh trên máy tính.
- **[Cách 2](#cách-2-xe-đã-mở-khóa-adb)**: xe **đã mở khóa ADB**. Cài thẳng qua Wi-Fi từ máy tính, 2 phút.

Chỉ áp dụng cho màn hình **IHU629G** chạy Flyme Auto (EX2 đời đầu). Xem phiên bản ở **Cài đặt xe → Xe của tôi** (mục cuối).

> **Tự chịu trách nhiệm.** Đây là cách của cộng đồng, không phải của Geely hay đại lý. Chỉ làm khi xe đỗ, ở số P.

---

## Cách 1: xe chưa mở khóa ADB (dùng USB)

Gói này vừa mở khóa ADB **vừa cài sẵn HUE-EX2**: làm một lần, không cần máy tính và không cần gõ lệnh `adb`. Làm theo các mục 1 → 5 bên dưới.

### 1. Tải gói cài sẵn app

Chọn gói đúng phiên bản phần mềm xe (ở **Cài đặt xe → Xe của tôi**):

| Phiên bản | Tải gói (đã kèm HUE-EX2) |
|---|---|
| 1111 | [HUE-EX2-cai-lan-dau-xe-1111.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1111.zip) |
| 1114 | [HUE-EX2-cai-lan-dau-xe-1114.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1114.zip) |
| 1121 | [HUE-EX2-cai-lan-dau-xe-1121.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1121.zip) |
| 1136 | [HUE-EX2-cai-lan-dau-xe-1136.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1136.zip) |
| 1141 | [HUE-EX2-cai-lan-dau-xe-1141.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1141.zip) |

> Nếu nhập mã Engineering Mode mà **không thấy mục nạp** thì tên thư mục trong gói chưa khớp máy bạn: [báo cho tác giả](https://github.com/shuchan/HUE-EX2/issues) kèm phiên bản, hoặc dùng [Cách 2](#cách-2-xe-đã-mở-khóa-adb) nếu đã mở ADB. Gói không ghi gì vào hệ thống nên không có rủi ro.

Mã SHA-256 của từng gói (nếu muốn kiểm tra) ghi cạnh tên file ở [trang phát hành](https://github.com/shuchan/HUE-EX2/releases/latest).

**Gói này làm gì:** kiểm tra đúng màn hình IHU629G, bật ADB qua Wi-Fi (`persist.adb.tcp.port=5555`), rồi đặt sẵn HUE-EX2 vào `/data/app` để màn hình **tự cài khi khởi động**. Gói **chỉ ghi vào vùng dữ liệu, không đụng vào hệ thống** — gỡ app hay khôi phục cài đặt gốc là xe trở lại như cũ. Phần mở khóa ADB là của cộng đồng EX2; HUE-EX2 chỉ thêm app của mình vào và ký lại bằng đúng khóa mà màn hình chấp nhận.

> Chỉ cần gói ở Cách 1 này. **Không cần** tải thêm gói mở khóa trần.

### 2. Chuẩn bị USB

USB phải ở định dạng **FAT32**. Định dạng lại sẽ xóa hết dữ liệu trong USB.

- USB **từ 32 GB trở xuống**: định dạng trực tiếp bằng Windows (bấm chuột phải vào USB, chọn Format, chọn FAT32).
- USB **lớn hơn 32 GB**: dùng chương trình [fat32format (bản GUI)](https://ridgecrop.co.uk/index.htm?guiformat.htm).

Cần Wi-Fi nhà hoặc điểm phát từ điện thoại để app tải giọng đọc Google về sau.

### 3. Chép gói vào USB

Giải nén gói đã tải, chép **nguyên thư mục** vào gốc USB. Tên thư mục khác nhau theo phiên bản (xe tìm đúng tên này), cứ giữ nguyên tên có sẵn trong gói. Ví dụ gói xe 1121:

```
USB:\3C6025_SW0E22H0530H112100000_user_995\OS\update.zip
```

![USB có thư mục 3C6025, bên trong là thư mục OS chứa file update](anh/cai-usb-thu-muc.png)

Giữ nguyên `update.zip`, **không giải nén** file này. Thư mục `__MACOSX` (nếu có) thì bỏ.

### 4. Mã mở menu ẩn

Mã tính theo **ngày giờ đang hiện trên màn hình xe**:

- **Engineering Mode:** `#*` + (tháng + 10) + ngày + giờ
- **Dialer Mode:** `#*` + (tháng + 5) + ngày + giờ

Giờ tính kiểu 12 giờ, luôn 2 chữ số (19 giờ là `07`). Ví dụ lúc 19:25 ngày 20/07:

| Menu | Cách tính | Mã |
|---|---|---|
| Engineering Mode | 07+10=17, ngày 20, giờ 07 | `#*172007` |
| Dialer Mode | 07+5=12, ngày 20, giờ 07 | `#*122007` |

### 5. Cài gói

1. Cắm USB vào xe, chờ màn hình báo đã nhận USB.
2. **Tắt Bluetooth** để xe ngắt kết nối điện thoại.
3. Mở app **Điện thoại**, nhập mã **Engineering Mode**. Menu ẩn tự mở.
4. Bấm mục **U盘升级** (khung xanh lá trong ảnh) để cài gói. Đừng bấm các mục khác. Xe tự khởi động lại và cài.

   ![Menu Engineering Mode: khung xanh lá là cài từ USB, khung xanh dương là Wi-Fi](anh/cai-usb-menu.png)

5. Gần cuối, màn hình chạy dòng **HUE-EX2: dang dat app...** rồi **báo lỗi "Installation aborted": đây là chuyện bình thường**, không xóa gì cả. Bấm giữ nút **bài trước** trên vô lăng tới khi xe khởi động lại.

Sau khi khởi động lại, chờ 1–2 phút: **HUE-EX2 tự hiện** trong danh sách app. ADB cũng đã mở sẵn, nên từ nay app tự cập nhật.

> **Nếu app không hiện sau vài phút:** một số bản màn hình không tự quét `/data/app`. Khi đó làm [Cách 2](#cách-2-xe-đã-mở-khóa-adb) đúng một lần (ADB đã mở rồi, chỉ cần `adb install`). Lần sau app tự cập nhật, không phải làm lại.

---

## Cách 2: xe đã mở khóa ADB

> **Giữ an toàn:** khi ADB đang mở, ai ở cùng mạng Wi-Fi với xe cũng có thể điều khiển màn hình xe. Chỉ nối xe vào Wi-Fi nhà hoặc điện thoại của bạn, **đừng nối Wi-Fi công cộng** (quán cà phê, trạm sạc, khách sạn), và đặt mật khẩu cho Hotspot của xe.

App tự cập nhật sau lần cài đầu, nên thường bạn **không phải làm gì** — bản mới tự về sau vài giờ (ở số P). Muốn cài tay hoặc cài lần đầu:

**Chuẩn bị trên máy tính Windows**

1. Tải [platform-tools (file .zip của Google)](https://dl.google.com/android/repository/platform-tools-latest-windows.zip). Bấm chuột phải vào file, chọn **Extract All** (Giải nén tất cả). Bạn có thư mục `platform-tools`, bên trong có file `adb.exe`.
2. Tải [HUE-EX2.apk](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2.apk), rồi chép vào **chính thư mục `platform-tools` đó**, nằm cạnh `adb.exe`.

   ![Thư mục platform-tools có cả adb và HUE-EX2](anh/cai-adb-thu-muc.png)

**Chuẩn bị trên xe**

3. Kết nối xe vào **cùng Wi-Fi** với máy tính và ghi lại **IP của xe** (xem [phụ lục](#6-bật-adb-qua-wi-fi)).
4. Mở app **Điện thoại** trên xe, nhập mã **Dialer Mode** (xem [mục 4](#4-mã-mở-menu-ẩn)), bấm nút **ADB** một lần (nếu chưa bật ADB).

**Cài app**

5. Trên máy tính, mở thư mục `platform-tools`. Bấm vào **thanh địa chỉ** ở phía trên cửa sổ, gõ `cmd` rồi nhấn **Enter**. Một cửa sổ đen hiện ra, đó là nơi gõ lệnh.

   ![Gõ cmd vào thanh địa chỉ rồi nhấn Enter](anh/cai-adb-cmd.png)

6. Gõ lệnh kết nối, thay `192.168.1.50` bằng IP của xe, rồi nhấn Enter:

   ```
   adb connect 192.168.1.50:5555
   ```

   ![Thay 192.168.1.50 bằng IP của xe](anh/cai-adb-lenh.png)

   Hiện `connected to …` là đã kết nối. Nếu xe hỏi cho phép gỡ lỗi, bấm đồng ý. Nếu không kết nối được, quay lại bước 4 bấm nút **ADB** lần nữa, vì có thể lần trước bấm nhầm thành tắt.

7. Gõ lệnh cài rồi nhấn Enter, chờ khoảng nửa phút. Hiện `Success` là xong.

   ```
   adb install -r HUE-EX2.apk
   ```

Báo `'adb' is not recognized` là cửa sổ đen chưa mở đúng thư mục: làm lại bước 5. Báo `failed to stat` hoặc `No such file` là file APK chưa nằm cạnh `adb.exe`, hoặc tên file bị đổi, ví dụ `HUE-EX2 (1).apk`: đổi lại thành `HUE-EX2.apk`.

Không quen gõ lệnh thì dùng [ADB AppControl](https://adbappcontrol.com/en/): nhập IP, bấm kết nối, chọn **Install** rồi chọn file APK.

---

## Phụ lục: bật lại ADB qua Wi-Fi khi mất mạng

Hotspot hoặc CarPlay không dây làm xe rời Wi-Fi và mất ADB. Lấy lại:

### 6. Bật ADB qua Wi-Fi

1. Mở **Engineering Mode** (mã theo giờ hiện tại). Bấm mục **无线网络** (Wi-Fi, mũi tên xanh dương trong ảnh) rồi kết nối vào Wi-Fi của bạn. Đừng bấm các mục khác.

   ![Mũi tên to: mục Wi-Fi cần bấm. Cột bên trái: IP của xe](anh/cai-wifi-ip.png)

2. Nối Wi-Fi xong, ghi lại địa chỉ ở dòng **IP** hoặc **Wi-Fi IP** trong cột bên trái. Trong ảnh là `192.168.1.50`.

   ![Hai dòng IP và Wi-Fi IP trong cột bên trái](anh/cai-ip.png)

3. Bấm Home để thoát. Mở **Điện thoại**, nhập mã **Dialer Mode**, bấm nút **ADB** một lần.

## Gặp lỗi?

| Lỗi | Cách xử lý |
|---|---|
| Nhập mã không mở menu | Kiểm tra lại tháng, ngày, giờ theo đồng hồ **trên xe**. Giờ phải kiểu 12 giờ, 2 chữ số. |
| Xe không nhận gói | USB phải FAT32. Thư mục gói phải ở gốc USB và `update.zip` giữ nguyên. |
| App không tự hiện (Cách 1) | Dùng [Cách 2](#cách-2-xe-đã-mở-khóa-adb) cài tay một lần; ADB đã mở sẵn. |
| `adb connect` không được | Máy tính và xe phải cùng một Wi-Fi. Bật lại nút ADB trong Dialer Mode. |
| Chỉ muốn bỏ HUE-EX2 | Trong app: **Cài đặt → Bảo trì, báo lỗi → Gỡ sạch HUE-EX2**. ADB vẫn mở. |
| Muốn trả xe về như cũ | **Cài đặt xe → Xe của tôi → Khôi phục cài đặt gốc**. Xóa hết app đã cài và khóa ADB lại. |

---
Viết lại ngắn gọn từ [hướng dẫn của ngochoangimsat trên xethongminh.net](https://xethongminh.net/threads/huong-dan-mo-khoa-va-cai-dat-phan-mem-cho-man-hinh-xe-geely-ex2.5527/). Phần mở khóa do cộng đồng EX2 làm (lời nhắn trong gói bằng tiếng Nga và tiếng Bồ Đào Nha). Gói Cách 1 thêm HUE-EX2 vào và ký lại bằng khóa platform công khai của AOSP mà màn hình đã tin. Gói miễn phí: ai bán file này cho bạn là lừa.
