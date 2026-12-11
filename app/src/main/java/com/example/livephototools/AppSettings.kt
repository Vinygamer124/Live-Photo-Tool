package com.example.livephototools

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Cài đặt người dùng, lưu bằng SharedPreferences. */
class AppSettings(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var jpegQuality by mutableIntStateOf(sp.getInt("jpegQuality", 95))
    var removeAudio by mutableStateOf(sp.getBoolean("removeAudio", false))
    var dynamicColor by mutableStateOf(sp.getBoolean("dynamicColor", false))

    fun save() {
        sp.edit()
            .putInt("jpegQuality", jpegQuality)
            .putBoolean("removeAudio", removeAudio)
            .putBoolean("dynamicColor", dynamicColor)
            .apply()
    }
}
