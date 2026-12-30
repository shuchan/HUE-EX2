# Cài HUE-EX2 lên màn hình Geely EX2

Có hai cách, tùy xe bạn đã mở khóa ADB chưa:

- **[Cách 1](#cách-1--đã-mở-khóa-adb-rồi)** — xe **đã mở khóa ADB**: cài thẳng qua Wi-Fi, 2 phút.
- **[Cách 2](#cách-2--chưa-mở-khóa-adb-lần-nào)** — xe **chưa mở khóa ADB lần nào**: dùng gói cài sẵn, mở khóa và cài app trong **một lần**, không cần gõ lệnh trên máy tính.

Chỉ áp dụng cho màn hình **IHU629G** chạy Flyme Auto (EX2 đời đầu). Xem phiên bản ở **Cài đặt xe → Xe của tôi** (mục cuối).

> **Tự chịu trách nhiệm.** Đây là cách của cộng đồng, không phải của Geely hay đại lý. Chỉ làm khi xe đỗ, ở số P.

---

## Cách 1 — Đã mở khóa ADB rồi

App tự cập nhật sau lần cài đầu, nên thường bạn **không phải làm gì** — bản mới tự về sau vài giờ (ở số P). Muốn cài tay hoặc cài lần đầu:

**Chuẩn bị trên máy tính Windows**

1. Tải [platform-tools (file .zip của Google)](https://dl.google.com/android/repository/platform-tools-latest-windows.zip). Bấm chuột phải vào file, chọn **Extract All** (Giải nén tất cả). Bạn có thư mục `platform-tools`, bên trong có file `adb.exe`.
2. Tải [HUE-EX2.apk](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2.apk), rồi chép vào **chính thư mục `platform-tools` đó**, nằm cạnh `adb.exe`.

**Chuẩn bị trên xe**

3. Cho xe vào **cùng Wi-Fi** với máy tính và ghi lại **IP của xe** (xem [phụ lục](#6-bật-adb-qua-wi-fi)).
4. Mở **Điện thoại** trên xe, nhập mã **Dialer Mode** (xem [mục 4](#4-mã-mở-menu-ẩn)), bấm nút **ADB** một lần.

**Cài app**

5. Trên máy tính, mở thư mục `platform-tools`. Bấm vào **thanh địa chỉ** ở phía trên cửa sổ, gõ `cmd` rồi nhấn **Enter**. Một cửa sổ đen hiện ra, đó là nơi gõ lệnh.
6. Gõ lệnh kết nối, thay `192.168.1.50` bằng IP của xe, rồi nhấn Enter. Hiện `connected to …` là đã kết nối. Nếu xe hỏi cho phép gỡ lỗi, bấm đồng ý.

   ```
   adb connect 192.168.1.50:5555
   ```
7. Gõ lệnh cài rồi nhấn Enter, chờ khoảng nửa phút. Hiện `Success` là xong.

   ```
   adb install -r HUE-EX2.apk
   ```

Báo `'adb' is not recognized` là cửa sổ đen chưa mở đúng thư mục: làm lại bước 5. Báo `failed to stat` hoặc `No such file` là file APK chưa nằm cạnh `adb.exe`, hoặc tên file bị đổi, ví dụ `HUE-EX2 (1).apk`: đổi lại thành `HUE-EX2.apk`.

Không quen gõ lệnh thì dùng [ADB AppControl](https://adbappcontrol.com/en/): nhập IP, bấm kết nối, chọn **Install** rồi chọn file APK.

---

## Cách 2 — Chưa mở khóa ADB lần nào

Gói này vừa mở khóa ADB **vừa cài sẵn HUE-EX2**: làm một lần, không cần máy tính và không cần gõ lệnh `adb`. Làm theo các mục 1 → 5 bên dưới. Mất khoảng 15 phút.

### 1. Tải gói cài sẵn app

Chọn gói đúng phiên bản phần mềm xe (ở **Cài đặt xe → Xe của tôi**):

| Phiên bản | Tải gói (đã kèm HUE-EX2) |
|---|---|
| 1111 | [HUE-EX2-cai-lan-dau-xe-1111.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1111.zip) |
| 1114 | [HUE-EX2-cai-lan-dau-xe-1114.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1114.zip) |
| 1121 | [HUE-EX2-cai-lan-dau-xe-1121.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1121.zip) |
| 1136 (thử nghiệm) | [HUE-EX2-cai-lan-dau-xe-1136.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1136.zip) |
| 1141 (thử nghiệm) | [HUE-EX2-cai-lan-dau-xe-1141.zip](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2-cai-lan-dau-xe-1141.zip) |

> Gói **1136, 1141 chưa thử trên xe thật**. Nếu nhập mã Engineering Mode mà **không thấy mục nạp** thì tên thư mục trong gói chưa khớp máy bạn: [báo cho tác giả](https://github.com/shuchan/HUE-EX2/issues) kèm phiên bản, hoặc dùng [Cách 1](#cách-1--đã-mở-khóa-adb-rồi) nếu đã mở ADB. Gói không ghi gì vào hệ thống nên không có rủi ro.

Mã SHA-256 để kiểm tra (nếu muốn):
- xe 1111: `436ac7d562aeb9ccabc1b405967c246ad47d860b83ba264d900230084e500fcf`
- xe 1114: `11dfea614a1a5b3b622e3f5566f285c470452bda0481a4796a71c646321d4bdc`
- xe 1121: `50a08d10ca906b4da69c0ea322356a030c5038687f688827a8826596333fab8b`
- xe 1136: `996ac6ef3dfa1f488b4d1a58ead09b49ca9a2f19990a6eedb7fe3958ef4f1058`
- xe 1141: `1e225603c82b6fda03656dc3b26e49990fda36d410c524e010db45d0b95ed46c`

**Gói này làm gì:** kiểm tra đúng màn hình IHU629G, bật ADB qua Wi-Fi (`persist.adb.tcp.port=5555`), rồi đặt sẵn HUE-EX2 vào `/data/app` để màn hình **tự cài khi khởi động**. Gói **chỉ ghi vào vùng dữ liệu, không đụng vào hệ thống** — gỡ app hay khôi phục cài đặt gốc là xe trở lại như cũ. Phần mở khóa ADB là của cộng đồng EX2; HUE-EX2 chỉ thêm app của mình vào và ký lại bằng đúng khóa mà màn hình chấp nhận.

> Chỉ cần gói ở Cách 2 này. **Không cần** tải thêm gói mở khóa trần.

### 2. Chuẩn bị USB

Một USB định dạng **FAT32**. USB trên 32 GB thì dùng [guiformat](https://ridgecrop.co.uk/index.htm?guiformat.htm). Cần Wi-Fi nhà hoặc điểm phát từ điện thoại để app tải giọng đọc Google về sau.

### 3. Chép gói vào USB

Giải nén gói đã tải, chép **nguyên thư mục** vào gốc USB. Tên thư mục khác nhau theo phiên bản (xe tìm đúng tên này), cứ giữ nguyên tên có sẵn trong gói. Ví dụ gói xe 1114:

```
USB:\3C6025_SW0E22H0306H111400000_user_995\OS\update.zip
```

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
4. Bấm mục **tô màu xanh lá** để cài gói. Xe tự khởi động lại và cài.
5. Gần cuối, màn hình chạy dòng **HUE-EX2: dang dat app...** rồi **báo lỗi "Installation aborted": đây là chuyện bình thường**, không xóa gì cả. Bấm giữ nút **bài trước** trên vô lăng tới khi xe khởi động lại.

Sau khi khởi động lại, chờ 1–2 phút: **HUE-EX2 tự hiện** trong danh sách app. ADB cũng đã mở sẵn, nên từ nay app tự cập nhật.

> **Nếu app không hiện sau vài phút:** một số bản màn hình không tự quét `/data/app`. Khi đó làm [Cách 1](#cách-1--đã-mở-khóa-adb-rồi) đúng một lần (ADB đã mở rồi, chỉ cần `adb install`). Lần sau app tự cập nhật, không phải làm lại.

---

## Phụ lục: bật lại ADB qua Wi-Fi khi mất mạng

Hotspot hoặc CarPlay không dây làm xe rời Wi-Fi và mất ADB. Lấy lại:

### 6. Bật ADB qua Wi-Fi

1. Mở **Engineering Mode** (mã theo giờ hiện tại). Bấm mục **tô màu xanh dương** để vào cài đặt Wi-Fi, kết nối vào Wi-Fi của bạn.
2. Ghi lại **địa chỉ IP** ở cột bên trái, ví dụ `192.168.1.50`.
3. Bấm Home để thoát. Mở **Điện thoại**, nhập mã **Dialer Mode**, bấm nút **ADB** một lần.

## Gặp lỗi?

| Lỗi | Cách xử lý |
|---|---|
| Nhập mã không mở menu | Kiểm tra lại tháng, ngày, giờ theo đồng hồ **trên xe**. Giờ phải kiểu 12 giờ, 2 chữ số. |
| Xe không nhận gói | USB phải FAT32. Thư mục gói phải ở gốc USB và `update.zip` giữ nguyên. |
| App không tự hiện (Cách 2) | Dùng [Cách 1](#cách-1--đã-mở-khóa-adb-rồi) cài tay một lần; ADB đã mở sẵn. |
| `adb connect` không được | Máy tính và xe phải cùng một Wi-Fi. Bật lại nút ADB trong Dialer Mode. |
| Muốn trả xe về như cũ | **Cài đặt xe → Xe của tôi → Khôi phục cài đặt gốc**. Xóa hết app đã cài và khóa ADB lại. |

---
Viết lại ngắn gọn từ [hướng dẫn của ngochoangimsat trên xethongminh.net](https://xethongminh.net/threads/huong-dan-mo-khoa-va-cai-dat-phan-mem-cho-man-hinh-xe-geely-ex2.5527/). Phần mở khóa do cộng đồng EX2 làm (lời nhắn trong gói bằng tiếng Nga và tiếng Bồ Đào Nha). Gói Cách 2 thêm HUE-EX2 vào và ký lại bằng khóa platform công khai của AOSP mà màn hình đã tin. Gói miễn phí: ai bán file này cho bạn là lừa.
