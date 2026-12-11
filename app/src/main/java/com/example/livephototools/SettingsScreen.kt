package com.example.livephototools

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(settings: AppSettings) {
    val ctx = LocalContext.current
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "—"
    }
    val cs = MaterialTheme.colorScheme

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionCard("Tuỳ chọn tạo Live Photo", subtitle = "Áp dụng cho tab Video → Live Photo") {
            SwitchRow(
                "Tắt tiếng video", "Bỏ âm thanh khỏi đoạn video nhúng trong ảnh.",
                settings.removeAudio
            ) { settings.removeAudio = it; settings.save() }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Chất lượng ảnh bìa (JPEG)", style = MaterialTheme.typography.bodyLarge)
                    Text("${settings.jpegQuality}%", style = MaterialTheme.typography.bodyLarge, color = cs.primary)
                }
                Text(
                    "Cao hơn = ảnh nét hơn nhưng file nặng hơn.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
                )
                Slider(
                    value = settings.jpegQuality.toFloat(),
                    onValueChange = { settings.jpegQuality = it.toInt() },
                    onValueChangeFinished = { settings.save() },
                    valueRange = 70f..100f
                )
            }
        }

        SectionCard("Giao diện") {
            SwitchRow(
                "Màu động (Material You)", "Lấy màu theo hình nền — chỉ có trên Android 12 trở lên.",
                settings.dynamicColor
            ) { settings.dynamicColor = it; settings.save() }
        }

        SectionCard("Hỏi & đáp") {
            Faq(
                "Vì sao ảnh không chuyển động?",
                "Hãy mở ảnh bằng Google Photos hoặc Thư viện Samsung. Một số ứng dụng thư viện khác chỉ hiện ảnh tĩnh. " +
                    "Ảnh được ghi theo chuẩn Motion Photo (XMP) của Google."
            )
            Faq(
                "Live Photo của iPhone thì sao?",
                "iPhone lưu ảnh (HEIC/JPG) và video (.MOV) thành hai file riêng, nên không có video nhúng để tách. " +
                    "File .MOV chính là video. Muốn dùng trên Android, hãy ghép ở tab Video → Live Photo."
            )
            Faq(
                "Vì sao giới hạn 3 giây?",
                "Live Photo/Motion Photo thường chỉ dài khoảng 1–3 giây. Đoạn dài hơn làm file nặng và nhiều ứng dụng không phát được."
            )
            Faq(
                "File được lưu ở đâu?",
                "Ảnh: Pictures/LivePhotoTools. Video: Movies/LivePhotoTools. Bạn xem lại trong tab Thư viện."
            )
        }

        SectionCard("Về ứng dụng") {
            InfoRow("Phiên bản", version)
            InfoRow("Quyền riêng tư", "Không INTERNET, không theo dõi")
            InfoRow("Giới hạn lượt dùng", "Không")
            InfoRow("Yêu cầu", "Android 10 trở lên")
        }
    }
}

@Composable
private fun SwitchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Faq(question: String, answer: String) {
    var open by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clickable { open = !open }.animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(question, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(if (open) "−" else "+", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (open) {
            Text(answer, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
