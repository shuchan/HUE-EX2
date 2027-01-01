# HUE-EX2 1.27.4 (ver 1)

[▶ Xem video giới thiệu](https://shuchan.github.io/HUE-EX2/#video) · [Liên hệ tác giả qua Zalo](https://shuchan.github.io/HUE-EX2/#lien-he)

App miễn phí cho đầu xe **Geely EX2** (IHU629G, Android 9 / Flyme Auto). Không thương mại hóa.

**App miễn phí.** Bản chính thức chỉ có tại [trang phát hành này](https://github.com/shuchan/HUE-EX2/releases/latest), mã SHA-256 của file APK ghi trong từng bản.

> App không liên quan tới Geely hay nhà phân phối. Bạn tự chịu trách nhiệm khi cài và dùng. App không sửa phần mềm gốc. Muốn bỏ app thì bấm **Gỡ sạch HUE-EX2** ở Cài đặt › Bảo trì, báo lỗi để trả lại những gì app đã đổi rồi tự gỡ; cài đặt app đã đổi vẫn chỉnh lại được trong cài đặt gốc của xe. Trừ điều hòa, sạc không dây, âm lượng, chế độ lái, phanh tái sinh, kính và AEB, mọi lệnh điều khiển chỉ được gửi khi xe ở số P và đứng yên; cốp và rời xe luôn hỏi xác nhận.

## Hai bản
- **Ver 1** (trang này): miễn phí, công khai mã nguồn. Các bản 0.x tới 0.27.2 nay gọi là ver 1.
- **Ver 2**: miễn phí, giao diện mới giống cài đặt gốc của xe, thêm Năng lượng và Tự động: [tải HUE-EX2.apk](https://github.com/shuchan/HUE-EX2/releases/latest/download/HUE-EX2.apk).

Tải ver 1: [HUE-EX2.apk](https://github.com/shuchan/HUE-EX2/releases/download/v1.27.4/HUE-EX2.apk). Các link "bản mới nhất" ở trang này là ver 2.

Ver 1 tự lên ver 2 khi có và giữ cài đặt, trừ màu, nền và cách xếp Trang chủ; muốn ở lại ver 1 thì tắt **Tự lên ver 2** ở Cài đặt › Chung. Công tắc này có từ bản 1.27.2; bản cũ hơn đang bật tự cập nhật thì lên thẳng bản mới nhất. Đã lên ver 2 thì không quay về ver 1.

## Vì sao có HUE-EX2?
Sau 1-2 tháng đi ké xe của vợ và dùng thử app "con ếch", mình thấy màn hình EX2 còn thiếu nhiều tính năng, mà các app hiện có thì chi phí cao, trả tiền rồi vẫn đơ, giật.

Nên mình tự làm một app cho xe của vợ. Dùng thấy khá ổn nên chia sẻ cho anh em: miễn phí, không cần tài khoản, công khai mã nguồn trên GitHub!

**Có đầy đủ những tính năng cần thiết mà các app khác thu phí.**

## Bảng tính năng
Tất cả miễn phí. **In đậm** là những tính năng mà các app khác xếp vào gói trả phí (VIP, Premium).

| Nhóm | Tính năng chính |
|------|-----------------|
| Trang chủ | Số P R N D, tốc độ, pin, quãng đường, nhiệt độ ngoài · Chuyến đi này · Đóng hết kính · **Phím tắt tự chọn, thêm được app** |
| Chế độ lái và an toàn | Eco/Comfort/Sport, phanh tái sinh, nhớ chế độ · Tắt/bật AEB, AVAS · Auto Hold, sạc không dây |
| Điều hòa | **Tự bật khi lên xe, mức nóng/lạnh riêng** · Làm lạnh nhanh, mát dịu, làm nóng nhanh · Tự luân phiên hướng gió · Sấy kính, giữ gió trong |
| Cửa và kính | Mở cửa tự hé kính · Kính, cốp bằng giọng nói hoặc Trang chủ · Âm báo khóa xe |
| Camera | Tự mở 360 khi vào D, khi xi nhan · Camera bên khi rẽ · Mở bằng giọng nói, nút vô lăng |
| Ghi hình | **Ghi 4 camera, đoạn 1–5 phút, giữ đoạn quan trọng, kèm ngày giờ và tốc độ** |
| Âm thanh | Dừng nhạc khi mở cửa · Giới hạn âm lượng lúc bật xe · **EQ cho CarPlay và SmartTube, lưu nhiều kiểu** |
| Giọng nói | **Trợ lý tiếng Việt: điều khiển xe, mở app, đổi cài đặt** · Hỏi Google, thời tiết, quãng đường · **Bấm đúp nút mic** |
| Ứng dụng | **Mở tính năng ẩn CarPlay không dây và Android Auto** · **Tự mở app, chia đôi hai app cạnh nhau, Kho app** · Khóa trẻ em<br>Kho app: Google, Giọng đọc Google, Vietmap Live, Waze, Google Maps, Spotify, SoundCloud, TikTok, VTVgo, Tìm Trạm Sạc, Netflix |
| Màn hình | Sáng/tối/theo xe, tiếng Việt và Anh · Độ sáng và đèn viền theo đèn pha · Tắt màn hình, hình nền · Widget, thanh trên/dưới |
| Cài đặt | Báo khi sạc đủ · Tự cập nhật GitHub · **Chế độ xưởng** · Sao lưu/khôi phục USB · Nhật ký, tín hiệu xe |

## Tính năng
Ảnh chụp trực tiếp trên xe bằng bản 0.23.6, đêm 30/12/2026.

### Trang chủ
![Trang chủ](anh/trang-chu.png)

- Số P R N D, tốc độ, pin, quãng đường còn đi được, nhiệt độ ngoài, ắc quy 12V
- Hình xe báo cửa, kính, cốp đang mở; chạm nắp trước hoặc cốp sau để mở
- Đóng hết kính, đèn viền, chờ khi rời xe, độ sáng màn hình
- **Phím tắt tự chọn, tự xếp, thêm được cả app**
- Vuốt thẻ tốc độ sang trái để xem bài đang phát, chuyển bài, chỉnh âm lượng
- Khi chạy, thẻ hình xe tự đổi thành **Chuyến đi này**: quãng đường, thời gian, phần trăm pin đã dùng; về P là hình xe trở lại
- Vuốt thẻ hình xe sang trái hai lần để xem camera quanh xe, chạm một ô để phóng to
- Vuốt thẻ Chế độ lái sang trái để chỉnh điều hòa, vuốt tiếp để chỉnh đèn viền và độ sáng
- 9 phím tắt tự chọn, thêm được cả app trên xe; vuốt sang trang thứ hai để có thêm 9 phím
- Bốn ô đều vuốt vòng tròn, trái hay phải đều được. Chọn trang cho từng ô ở Màn hình › Giao diện, có thêm Kính và cốp, Ứng dụng, Đồng hồ

### Chế độ lái và an toàn
![Chế độ lái và an toàn](anh/che-do-lai.png)

- Chế độ lái Eco, Comfort, Sport và ba mức phanh tái sinh
- Tự nhớ chế độ lái và phanh tái sinh chọn lần cuối, đặt lại mỗi lần bật xe
- Hiện số P R N D lớn khi chuyển số
- Tắt, bật phanh khẩn cấp tự động (AEB), tắt phải xác nhận và được giữ qua lần bật xe sau
- Tắt, bật âm báo người đi bộ (AVAS), tắt phải xác nhận và được giữ qua lần bật xe sau
- Tắt, bật đèn dẫn đường (Follow Me Home), giữ qua lần bật xe sau
- Auto Hold, sạc không dây
- Mọi mục bật tắt trong app được giữ nguyên qua lần bật xe sau; xe tự đổi lại thì app đặt lại khi còn ở số P
- Báo khi sạc đủ: chọn mức 70, 80, 90 hoặc 100%

### Điều hòa
![Điều hòa](anh/dieu-hoa.png)

- **Tự bật điều hòa khi lên xe, mức riêng cho trời nóng và trời lạnh**
- Nhiệt độ, quạt, sấy kính bằng giọng nói, thanh dưới hoặc widget; hướng gió ở thanh dưới hoặc widget
- Tự chuyển gió trong khi khởi động xe
- Giữ gió trong, tự bật lại khi xe chuyển sang gió ngoài
- Tự lấy gió ngoài khi mở kính
- Một chạm: làm lạnh nhanh, mát dịu, làm nóng nhanh, nghỉ trưa
- Tự luân phiên hướng gió, đổi sau mỗi 2 tới 20 phút

### Cửa và kính
![Cửa và kính](anh/cua-kinh.png)

- Mở cửa tự hé kính cho nhẹ cửa, đóng cửa là tự kéo lên ngay
- Hạ, hé, đóng kính bằng giọng nói; nút Đóng hết kính ở Trang chủ
- Mở cốp trước, cốp sau: chạm hình xe ở Trang chủ hoặc nói
- Rời xe một chạm
- Bật, tắt âm báo khi khóa xe; lời chào khi bật xe và âm thanh khi tắt xe từ file của bạn

### Camera
![Camera](anh/camera.png)

- Tự mở camera 360 khi vào số D, tự trả lại app khi xe chạy
- Tự mở camera khi bật xi nhan, giữ thêm 5 giây sau khi tắt
- Rẽ bên nào hiện camera bên đó cùng camera sau, chạm để đổi kiểu ngang hoặc dọc
- Giới hạn camera xi nhan khi dưới 30 km/h
- Xem thử camera trái, phải
- Tắt được camera 360 gốc khi xi nhan, chỉ còn camera bên và camera sau
- Mở camera 360 bằng phím tắt hoặc giọng nói; mở, đóng bằng nút vô lăng
- Vào số R tự ẩn mọi lớp nổi, không che camera lùi

### Ghi hình
![Ghi hình](anh/ghi-hinh.png)

- Ghi liên tục cả bốn camera vào bộ nhớ trong, thẻ nhớ hoặc USB
- Chọn độ dài đoạn 1, 2, 3, 5 phút, giới hạn 10 tới 40 GB, đầy thì xóa đoạn cũ
- Giữ đoạn quan trọng không bị xóa
- Kèm ngày giờ và tốc độ, xem lại trên xe

### Âm thanh
![Âm thanh](anh/am-thanh.png)

- Tự dừng nhạc khi mở cửa
- Giới hạn âm lượng lúc bật xe
- **Bộ chỉnh âm EQ cho nhạc CarPlay và app trên xe (SmartTube...), lưu nhiều kiểu, sao lưu và khôi phục**

### Giọng nói
![Giọng nói](anh/giong-noi.png)

- **Trợ lý giọng nói tiếng Việt: điều khiển xe, mở app, đổi cài đặt**
- Mất mạng vẫn ra lệnh được: chọn một trong hai bộ nghe ngoại tuyến, câu nói không rời khỏi xe
- Nói theo ý mình: "cho mát tí", "ngột ngạt quá"; nghe sai một hai từ vẫn hiểu, không chắc thì hỏi lại
- Mở hai app cạnh nhau: "mở 2 app", "chia đôi màn hình", hoặc gọi tên như "mở Vietmap và SmartTube"
- Nói "mở nhạc của Sơn Tùng" là SmartTube phát luôn
- Hỏi Google rồi đọc câu trả lời, miễn phí
- Đọc trả lời bằng giọng tiếng Việt, chọn giọng và kênh phát
- **Bấm đúp nút mic trên vô lăng để mở camera 360 hoặc việc khác**
- Giữ nút âm lượng, chuyển bài để gọi việc tự chọn; chọn nút mic cho Siri hoặc HUE-EX2

### Ứng dụng
![Ứng dụng](anh/ung-dung.png)

- CarPlay và Android Auto: mở, khởi động lại khi đen màn hình
- CarPlay không dây, nhớ các điện thoại đã nối và chọn máy ưu tiên
- Bật xe là tự bật Bluetooth và nối theo cách bạn chọn: Wi-Fi (nhà hoặc điện thoại phát), hoặc Hotspot và Bluetooth cho CarPlay không dây
- Mở CarPlay không được thì tự khởi động lại CarPlay rồi nối lại; tắt Wi-Fi là tự phát Hotspot và nối lại CarPlay
- **Tự mở app khi bật xe: HUE-EX2, 2 app cạnh nhau hoặc app khác; chọn riêng mạng tự mở: Wi-Fi hoặc CarPlay không dây**
- **Hai app cạnh nhau, chỉnh tỉ lệ**
- **Lưu 3 cặp app để mở nhanh**
- **Cài app từ file APK trên USB**
- Mở, dừng, gỡ app cài thêm, dừng app chạy ngầm
- **Kho app: Google, Giọng đọc Google, Vietmap Live, Waze, Google Maps, Spotify, SoundCloud, TikTok, VTVgo, Tìm Trạm Sạc, Netflix**
- Giữ nhạc và dẫn đường chạy nền (xe vốn tự đóng app cài thêm sau 30 giây), tự dừng app không dùng cho máy nhẹ
- Kho app: SmartTube, YouTube ReVanced, Metrolist (nghe YouTube Music), Waze Mod (đọc giới hạn tốc độ), VLC, microG, Cài đặt Android; tự kiểm tra chữ ký của hãng trước khi cài
- Khóa màn hình cho trẻ em
- Gỡ sạch HUE-EX2: trả lại những gì app đã đổi trên xe rồi tự gỡ

### Màn hình
![Màn hình](anh/man-hinh.png)

- Giao diện sáng, tối, theo xe; nhiều màu nút; tiếng Việt và tiếng Anh
- Nền trong suốt kiểu kính: sáu nền màu hoặc theo hình nền xe, chỉnh được độ trong
- Độ sáng theo đèn pha, tắt màn hình tạm thời, hình nền ảnh hoặc video từ USB
- Đèn viền theo đèn pha, chế độ lái, điều hòa
- 13 widget: điều hòa, quạt, âm lượng, nhạc, số và tốc độ, giờ, thời tiết, pin, độ sáng, chế độ lái, tái sinh, kính, nút nhanh; chỉnh độ trong suốt 0 tới 100%, kéo để dời, đổi cỡ, khóa vị trí
- Đổi cỡ giao diện (DPI) của app trên xe, tự về cũ sau 15 giây nếu không bấm Giữ
- **Thanh dưới tự chọn icon**; khi CarPlay đã nối, nút ngôi nhà chuyển qua lại giữa HUE-EX2 và CarPlay
- Thanh trên tự chọn icon
- Icon để chọn: tải CPU, RAM, nhiệt độ CPU, quãng đường và pin của chuyến đi, chế độ lái, phanh tái sinh, đóng hết kính, sạc không dây, Auto Hold, đèn viền, độ sáng, chuyển bài, CarPlay và mọi app

### Cài đặt
![Cài đặt](anh/cai-dat.png)

- Tự cập nhật từ GitHub, chọn lên ver 2 hoặc ở lại ver 1
- Bật, tắt khởi động cùng xe (tắt thì mạng và Bluetooth vẫn tự bật); mở app là thanh trên, thanh dưới tự hiện
- Gửi báo lỗi ẩn danh để cải tiến app: tắt sẵn, xem trước được nội dung
- **Chế độ xưởng: ẩn HUE-EX2 trước khi mang xe đi bảo dưỡng**
- Sao lưu và khôi phục mọi cài đặt qua USB
- Tìm chức năng bằng chữ không dấu
- Nhật ký để tìm lỗi, xem tín hiệu xe

Lưu ý: CarPlay không dây, camera từng bên, ghi hình cần ADB của xe đang bật. Kho app tải từ trang chính thức của từng app (GitHub, VideoLAN) hoặc từ [APKPure](https://apkpure.com), chỉ cài khi đúng chữ ký của hãng; HUE-EX2 không chứa APK của hãng nào.

## Quyền riêng tư
HUE-EX2 không bán dữ liệu, không quảng cáo, không theo dõi, không cần tài khoản. App chỉ đếm số xe đang dùng: chỉ gửi phiên bản app và lượt đếm theo ngày, tuần, tháng, không kèm thông tin người dùng hay mã nhận diện xe. Báo lỗi chỉ gửi khi bạn bật hoặc tự bấm. Báo lỗi ẩn danh: tắt sẵn. Khi bật, mỗi ngày tối đa một lần app gửi: phiên bản app, phần mềm và model đầu xe, tên lỗi và vị trí trong mã khi app bị dừng, số lần xe nhận hay từ chối từng lệnh, tên tín hiệu xe không có. Không gửi câu nói, vị trí, số khung, tên điện thoại, Wi-Fi, hình ảnh hay giá trị đọc từ xe, và không kèm mã nhận diện. Khi bạn tự bấm gửi, báo lỗi có thể kèm lời nhắn bạn tự gõ, và bạn xem trước toàn bộ nội dung trước khi gửi. Máy chủ đặt ở Cloudflare, không lưu địa chỉ IP, tự xóa sau 90 ngày. Tắt đi là xóa luôn phần chưa gửi. Trang web giới thiệu đếm số lượt mở trang, nguồn (ví dụ TikTok, Facebook), khu vực ước lượng (thành phố, quốc gia do Cloudflare đoán — không lưu địa chỉ IP), loại máy (điện thoại hay máy tính) và lượt bấm nút tải; chỉ là tổng theo ngày, không hồ sơ từng người. Không dùng cookie; trình duyệt chỉ ghi một dấu ngày để khỏi đếm trùng khi tải lại trang. Mã máy chủ ở thư mục [may-chu](may-chu/). Cài đặt, bản sao lưu và nhật ký chỉ nằm trên đầu xe và USB bạn cắm, gỡ app là xóa hết. App hỏi GitHub xem có bản mới (tắt được) và chỉ tải app khi bạn bấm. Khi mở Kho app, app lấy hình và số phiên bản từ CH Play, APKPure, GitHub và VideoLAN; chỉ gửi tên app cần tải, bản Android và loại chip. Giọng nói do dịch vụ nhận giọng nói có sẵn trên đầu xe xử lý; app không ghi âm. Câu hỏi không phải lệnh xe được tìm trên Google (tắt được ở Giọng nói › Giọng đọc). Tên bài hát, ca sĩ bạn nói được tìm trên YouTube.

## In English
HUE-EX2 is a free, unofficial app for the **Geely EX2** head unit (IHU629G, Android 9 / Flyme Auto, tested on software 1121): climate, windows, trunk, drive modes, dashcam, CarPlay helpers, EQ, steering wheel buttons, widgets and custom bars. Switch the app to English in **Cài đặt › Chung › Ngôn ngữ**. Voice commands are in Vietnamese only. Use at your own risk: vehicle commands are sent only while stopped in P, except climate, wireless charging, volume, windows, drive mode, regenerative braking and AEB.

## Cài lần đầu
**Cách 1: xe chưa mở khóa ADB (dùng USB).** Tải gói `HUE-EX2-cai-lan-dau-xe-xxxx.zip` đúng phiên bản phần mềm xe, chép vào USB rồi cài trên xe. Xem [hướng dẫn từng bước](HUONG-DAN-ADB.md#cách-1-xe-chưa-mở-khóa-adb-dùng-usb).

**Cách 2: xe đã mở khóa ADB.** Cần máy tính có `adb`, cùng Wi-Fi với xe. Xem [hướng dẫn từng bước](HUONG-DAN-ADB.md#cách-2-xe-đã-mở-khóa-adb).

```
adb connect <IP xe>:5555
adb install -r HUE-EX2.apk
```

Tải `HUE-EX2.apk` ở mục [Releases](https://github.com/shuchan/HUE-EX2/releases/latest). Từ lần sau app tự tải bản mới và cài khi xe ở số P (tắt được ở Cài đặt › Chung).

Gỡ: `adb uninstall com.thuattn.ex2`

## Ký app
App ký bằng khóa platform công khai của AOSP (`keys/`), vì đầu xe dùng khóa này cho các quyền hệ thống (đọc tín hiệu xe, cửa sổ, camera, cài cập nhật). Khóa này không bí mật. Vì vậy app không đưa lên CH Play được: CH Play ký lại bằng khóa khác và app sẽ mất các quyền trên.

## Build
Ubuntu 24.04 (hoặc WSL):

```
sudo apt install openjdk-21-jdk aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 junit4
./build.sh
```

Kết quả: `out/dist/HUE-EX2.apk`. Java 8, không lambda, biên dịch với android-23.

## Nguồn tham khảo
Mã tín hiệu và cách gọi dịch vụ của xe dựa trên các dự án mã nguồn mở, xem [NOTICE](NOTICE):
Ex2-Energia (Apache-2.0), jelly-open-source (MIT), EX2ToolsIV (MIT), meu-ex2 (MIT). Bộ nghe ngoại tuyến (gói cài thêm, xem [nghe/NGUON.txt](nghe/NGUON.txt)): sherpa-onnx (Apache-2.0) với mô hình [Zipformer-30M-RNNT-6000h](https://huggingface.co/hynt/Zipformer-30M-RNNT-6000h) của hynt (CC BY-NC-ND 4.0), Vosk và mô hình small-vn (Apache-2.0). Biểu tượng: Material Symbols của Google (Apache-2.0).

## Giấy phép
Giấy phép này áp dụng cho ver 1.

[PolyForm Noncommercial 1.0.0](LICENSE): được dùng, sửa và chia sẻ **miễn phí** cho mục đích phi thương mại. Nếu bạn chia sẻ lại hoặc làm bản phái sinh, bắt buộc:

- **Giữ nguyên giấy phép và dòng ghi nguồn** (`Required Notice`), không xóa hay che.
- **Ghi rõ nguồn** ở nơi người dùng thấy (màn hình Giới thiệu, mô tả bản phát hành): "Dựa trên HUE-EX2 của Thuat Ice Tea (Shuchan) — github.com/shuchan/HUE-EX2".
- **Không mạo danh**: bản sửa phải đổi rõ tên và biểu tượng, không trình bày như bản chính thức của HUE-EX2.
- **Không thương mại hóa** dưới mọi hình thức: bán app, thu tiền cài đặt, bán đầu xe kèm app, quảng cáo trả phí…

Vi phạm là chấm dứt giấy phép (xem mục Violations trong [LICENSE](LICENSE)). Các bản tới 0.23.3 theo giấy phép MIT.

Dev: Thuat Ice Tea (Shuchan)
