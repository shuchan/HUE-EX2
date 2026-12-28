# HUE-EX2 0.22.4

App miễn phí cho đầu xe **Geely EX2** (IHU629G, Android 9 / Flyme Auto). Viết cho xe của vợ, chia sẻ để ai cần thì dùng, không thương mại hóa.

> App không chính thức, không liên quan tới Geely hay nhà phân phối. Được viết và thử nghiệm trên Geely EX2 Max, phần mềm đầu xe 1121; xe đời khác có thể không tương thích. Bạn tự chịu trách nhiệm khi cài và dùng. App không sửa phần mềm gốc: gỡ app là xe trở lại như cũ, cài đặt app đã đổi vẫn chỉnh lại được trong cài đặt gốc của xe. Trừ điều hòa, sạc không dây và âm lượng, mọi lệnh điều khiển chỉ được gửi khi xe ở số P và đứng yên; cốp, kính và rời xe luôn hỏi xác nhận.

## Tính năng
- Trang chủ: số P R N D, tốc độ, pin, quãng đường, nhiệt độ ngoài, ắc quy 12V, hình xe báo cửa, kính, cốp đang mở, chạm vào nắp trước hoặc cốp sau trên hình để mở; phím tắt tự thêm, xóa, xếp
- Giao diện tiếng Việt và tiếng Anh (Màn hình › Giao diện); lệnh giọng nói bằng tiếng Việt
- Điều hòa, hướng gió, sấy kính, tự bật khi lên xe với mức riêng cho trời nóng và trời lạnh; chế độ lái và phanh tái sinh, nhớ chế độ mỗi lần bật xe
- Cửa, cốp, hạ hoặc đóng từng kính, "rời xe" một chạm
- Camera 360 khi vào số D, camera theo xi nhan, xem camera từng bên
- Ghi hình cả bốn camera vào bộ nhớ trong, thẻ nhớ hoặc USB, giới hạn 10 tới 40 GB, giữ đoạn quan trọng, kèm ngày giờ và tốc độ, xem lại có ảnh xem trước
- CarPlay và Android Auto: mở, khởi động lại khi bị đen màn hình, tự mở khi bật xe; CarPlay không dây (thử nghiệm, tắt sẵn, cần ADB của xe đang bật)
- EQ cho nhạc CarPlay, giới hạn âm lượng khi khởi động, dừng nhạc khi mở cửa
- Nút vô lăng (bấm 1 lần, 2 lần, giữ), trợ lý giọng nói tiếng Việt, giọng đọc
- Hai app cạnh nhau (lưu 6 cặp, chỉnh tỉ lệ, dùng được với SmartTube), tự mở app khi bật xe, mở, dừng, gỡ app cài thêm
- Độ sáng theo đèn pha, tắt màn hình tạm thời, hình nền từ USB, khóa màn hình cho trẻ em, widget điều hòa, tốc độ gió, âm lượng, phát nhạc trên màn hình chính, thanh trên và thanh dưới tự chọn icon (thay thanh gốc của xe, tắt được), giao diện sáng và tối (đen hẳn kiểu OLED)
- Tìm chức năng bằng chữ không dấu, cài app từ file APK trên USB
- Tự cập nhật từ GitHub, chỉ cài khi xe ở số P
- Sao lưu mọi cài đặt ra USB, lấy lại sau khi khôi phục xuất xưởng
- Màu nút theo màu xe: xám, be, hồng, ghi, đen, trắng, xanh lá, xanh dương; chế độ xưởng ẩn app trước khi mang xe đi bảo dưỡng

## Quyền riêng tư
HUE-EX2 không thu thập, không bán và không gửi dữ liệu xe hay thông tin người dùng cho bất kỳ ai, kể cả tác giả. Cài đặt, bản sao lưu và nhật ký chỉ nằm trên đầu xe và USB bạn cắm, gỡ app là xóa hết. Kết nối mạng duy nhất là hỏi GitHub xem có bản mới (tắt được). Giọng nói do dịch vụ nhận giọng nói có sẵn trên đầu xe xử lý; app không ghi âm.

## In English
HUE-EX2 is a free, unofficial app for the **Geely EX2** head unit (IHU629G, Android 9 / Flyme Auto, tested on software 1121): climate, windows, trunk, drive modes, dashcam, CarPlay helpers, EQ, steering wheel buttons, widgets and custom bars. Switch the app to English in **Màn hình › Giao diện** (the gear tab, first item). Voice commands are in Vietnamese only. Use at your own risk: vehicle commands are sent only while stopped in P, except climate, wireless charging and volume.

## Cài lần đầu
Cần máy tính có `adb` và đầu xe đã bật ADB qua Wi-Fi, cùng mạng với máy tính. Chưa bật ADB? Làm theo [hướng dẫn mở khóa ADB](HUONG-DAN-ADB.md).

```
adb connect <IP xe>:5555
adb install -r HUE-EX2.apk
```

Tải `HUE-EX2.apk` ở mục [Releases](https://github.com/shuchan/HUE-EX2/releases/latest). Từ lần sau app tự tải bản mới và cài khi xe ở số P (tắt được ở Cài đặt › Cập nhật).

Gỡ: `adb uninstall com.thuattn.ex2`

## Ký app
App ký bằng khóa platform thử nghiệm công khai của AOSP (`keys/`), vì đầu xe dùng khóa này cho các quyền hệ thống (đọc tín hiệu xe, cửa sổ, camera, cài cập nhật). Khóa này không bí mật. Vì vậy app không đưa lên CH Play được: CH Play ký lại bằng khóa khác và app sẽ mất các quyền trên.

## Build
Ubuntu 24.04 (hoặc WSL):

```
sudo apt install openjdk-21-jdk aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 junit4
./build.sh
```

Kết quả: `out/dist/HUE-EX2.apk`. Java 8, không lambda, biên dịch với android-23.

## Nguồn tham khảo
Mã tín hiệu và cách gọi dịch vụ của xe dựa trên các dự án mã nguồn mở, xem [NOTICE](NOTICE):
Ex2-Energia (Apache-2.0), jelly-open-source (MIT), EX2ToolsIV (MIT), meu-ex2 (MIT). Biểu tượng: Material Symbols của Google (Apache-2.0).

## Giấy phép
[MIT](LICENSE) · Dev: Thuat IT
