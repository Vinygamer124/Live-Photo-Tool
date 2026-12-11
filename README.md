# Live Photo Tools (Kotlin / Jetpack Compose) — v2.0

Giao diện 4 tab:
- **Live → Video**: chọn ảnh Motion Photo → phân tích (dung lượng, thời lượng, độ phân giải, fps, bitrate) → xem thử video nhúng → lưu `Movies/LivePhotoTools`, mở / chia sẻ.
- **Video → Live**: chọn video (xem thông tin chi tiết) → kéo cắt trên dải khung hình, chọn nhanh 1 / 1,5 / 2 / 3s, dịch đoạn ±0,1s / ±0,5s → chọn khung ảnh bìa ngay trong video (hoặc ảnh riêng) → ghép Motion Photo → lưu `Pictures/LivePhotoTools`.
- **Thư viện**: danh sách mọi file đã tạo (thumbnail, dung lượng, ngày), lọc Ảnh/Video, mở / chia sẻ / xoá.
- **Cài đặt**: tắt tiếng video, chất lượng JPEG ảnh bìa, màu động Material You, hỏi & đáp, thông tin ứng dụng.

Không giới hạn lượt dùng, không quảng cáo, không có quyền INTERNET, không xin quyền lưu trữ.

## Chữ ký cố định
`app/livephototools.jks` (alias `livephototools`, mật khẩu `livephototools`) được dùng để ký **cả debug và release**,
nên mọi bản build — kể cả từ GitHub Actions — đều có cùng chữ ký và cài đè lên nhau được, không cần gỡ app cũ.
Lưu ý: keystore nằm trong repo nên chỉ phù hợp để tự phát hành/cài thủ công; nếu đưa lên Google Play hãy dùng keystore riêng tư.

SHA-256: `02:82:AD:D7:05:02:6B:7F:1C:D2:6D:E5:B2:5D:1D:D4:AB:25:9C:CB:D6:FD:71:AF:26:75:9E:43:62:4E:37:89`

## Build
1. Đẩy lên GitHub → Actions tự build, tải artifact `LivePhotoTools-apk` (có `app-release.apk` và `app-debug.apk`).
2. Hoặc mở bằng Android Studio (Koala 2024.1.1+), Build > Build APK(s). Dòng lệnh: `gradle assembleRelease`.

## Tài nguyên
- Android Studio + JDK 17, Android SDK Platform 34
- Thư viện Maven (Gradle tự tải): Compose BOM 2024.09.02, Material3, Material Icons Core, Activity-Compose 1.9.2, Media3 Transformer 1.4.1, Coroutines 1.8.1
- Điện thoại Android 10+ (API 29+); Google Photos hoặc Thư viện Samsung để xem chuyển động
