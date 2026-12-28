# HUE-EX2 0.17.0

App miễn phí cho đầu xe **Geely EX2** (IHU629G, Android 9 / Flyme Auto). Viết cho xe của vợ, chia sẻ để ai cần thì dùng, không thương mại hóa.

> App không chính thức, không liên quan tới Geely hay nhà phân phối. Được viết và thử nghiệm trên Geely EX2 Max, phần mềm đầu xe 1121; xe đời khác có thể không tương thích. Bạn tự chịu trách nhiệm khi cài và dùng. App không sửa phần mềm gốc: gỡ app là xe trở lại như cũ, cài đặt app đã đổi vẫn chỉnh lại được trong cài đặt gốc của xe. Trừ điều hòa, sạc không dây và âm lượng, mọi lệnh điều khiển chỉ được gửi khi xe ở số P và đứng yên; cốp, kính và rời xe luôn hỏi xác nhận.

## Tính năng
- Trang chủ: số P R N D, tốc độ, pin, quãng đường, nhiệt độ ngoài, ắc quy 12V, cửa và kính
- Điều hòa, hướng gió, sấy kính; chế độ lái và phanh tái sinh, nhớ chế độ mỗi lần bật xe
- Cửa, cốp, hạ hoặc đóng từng kính, "rời xe" một chạm
- Camera 360 khi vào số D, camera theo xi nhan, xem camera từng bên
- Ghi hình cả bốn camera vào bộ nhớ trong, thẻ nhớ hoặc USB, giới hạn 10 tới 40 GB, giữ đoạn quan trọng
- CarPlay và Android Auto: mở, khởi động lại khi bị đen màn hình, tự mở khi bật xe
- EQ cho nhạc CarPlay, giới hạn âm lượng khi khởi động, dừng nhạc khi mở cửa
- Nút vô lăng (bấm 1 lần, 2 lần, giữ), trợ lý giọng nói tiếng Việt, giọng đọc
- Hai app cạnh nhau, khóa màn hình cho trẻ em, widget nổi, thanh dưới, giao diện sáng tối
- Ba hồ sơ người lái
- Tìm chức năng bằng chữ không dấu, cài app từ file APK trên USB
- Tự cập nhật từ GitHub, chỉ cài khi xe ở số P
- Đổi màu nút; chế độ xưởng ẩn app trước khi mang xe đi bảo dưỡng

## Quyền riêng tư
HUE-EX2 không thu thập, không bán và không gửi dữ liệu xe hay thông tin người dùng cho bất kỳ ai, kể cả tác giả. Cài đặt, hồ sơ và nhật ký chỉ nằm trên đầu xe, gỡ app là xóa hết. Kết nối mạng duy nhất là hỏi GitHub xem có bản mới (tắt được). Giọng nói do dịch vụ nhận giọng nói có sẵn trên đầu xe xử lý; app không ghi âm.

## Ủng hộ
App miễn phí. Nếu thấy hữu ích, bạn có thể ủng hộ tác giả qua MB Bank, chủ tài khoản Tran Ngoc Thuat, số tài khoản 9699666666, hoặc quét mã QR ở Cài đặt › Ủng hộ trong app.

<img src="res/drawable-nodpi/donate_qr.png" width="260" alt="Mã QR ủng hộ">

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
Ex2-Energia (Apache-2.0), jelly-open-source (MIT), EX2ToolsIV (MIT), meu-ex2 (MIT).

## Giấy phép
[MIT](LICENSE) · Dev: Thuat IT
