# Live Photo Tools (Kotlin / Jetpack Compose)

- **Live Photo → Video**: chọn ảnh Motion Photo (JPEG/HEIC có video nhúng) → tách MP4 → lưu `Movies/LivePhotoTools`.
- **Video → Live Photo**: chọn video → kéo cắt đoạn (≤ 3s) → chọn ảnh bìa (hoặc dùng khung đầu) → ghép Motion Photo → lưu `Pictures/LivePhotoTools`.
- Không giới hạn lượt dùng, không quảng cáo, không có quyền INTERNET, không xin quyền lưu trữ.

## Build
1. Mở thư mục này bằng Android Studio (Koala 2024.1.1+ trở lên), chờ Gradle Sync.
2. Build > Build APK(s)  → `app/build/outputs/apk/debug/app-debug.apk`.
   (Dòng lệnh: cài Gradle 8.7+, chạy `gradle wrapper` một lần rồi `./gradlew assembleDebug`.)

## Tài nguyên cần tải
- Android Studio (bản mới nhất, kèm JDK 17 và Gradle 8.7+ tự động)
- Android SDK Platform 34 + Build-Tools 34 (tải trong SDK Manager)
- Thư viện Maven (Gradle tự tải): Compose BOM 2024.09.02, Material3, Activity-Compose 1.9.2, Media3 Transformer 1.4.1, Coroutines 1.8.1
- Điện thoại Android 10+ (API 29+) hoặc máy ảo để thử
- Google Photos hoặc Thư viện Samsung để kiểm tra kết quả
- (Tuỳ chọn) Icon app: Android Studio > New > Image Asset
