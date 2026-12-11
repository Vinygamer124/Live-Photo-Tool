package com.example.livephototools

import android.graphics.Bitmap
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(refreshKey: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    var items by remember { mutableStateOf<List<LibItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var filter by remember { mutableIntStateOf(0) }            // 0 tất cả, 1 ảnh, 2 video
    var toDelete by remember { mutableStateOf<LibItem?>(null) }
    var localKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey, localKey) {
        loading = true
        items = withContext(Dispatchers.IO) { MediaSaver.list(ctx) }
        loading = false
    }

    val shown = when (filter) { 1 -> items.filter { !it.isVideo }; 2 -> items.filter { it.isVideo }; else -> items }
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi")) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = filter == 0, onClick = { filter = 0 }, label = { Text("Tất cả (${items.size})") })
            FilterChip(selected = filter == 1, onClick = { filter = 1 }, label = { Text("Ảnh (${items.count { !it.isVideo }})") })
            FilterChip(selected = filter == 2, onClick = { filter = 2 }, label = { Text("Video (${items.count { it.isVideo }})") })
        }

        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (loading) "Đang tải…" else "Chưa có file nào.\nCác Live Photo và video bạn tạo sẽ hiện ở đây.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 4.dp, 16.dp, 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(shown, key = { it.uri.toString() }) { it ->
                    LibRow(
                        it, fmt.format(Date(it.dateSec * 1000)),
                        onOpen = { openUri(ctx, it.uri, if (it.isVideo) "video/mp4" else "image/jpeg") },
                        onShare = { shareUri(ctx, it.uri, if (it.isVideo) "video/mp4" else "image/jpeg") },
                        onDelete = { toDelete = it }
                    )
                }
            }
        }
    }

    toDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Xoá file này?") },
            text = { Text(item.name) },
            confirmButton = {
                TextButton(onClick = {
                    MediaSaver.delete(ctx, item.uri)
                    toDelete = null
                    localKey++
                    onChanged()
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Huỷ") } }
        )
    }
}

@Composable
private fun LibRow(item: LibItem, date: String, onOpen: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val thumb by produceState<Bitmap?>(null, item.uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { ctx.contentResolver.loadThumbnail(item.uri, Size(256, 256), null) }.getOrNull()
        }
    }
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
    ) {
        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(cs.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                if (item.isVideo) Icon(Icons.Rounded.PlayArrow, null, tint = cs.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    (if (item.isVideo) "Video" else "Live Photo") + " · " + formatBytes(item.size),
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
                )
                Text(date, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Column {
                Row {
                    IconButton(onClick = onOpen) { Icon(Icons.Rounded.PlayArrow, "Mở") }
                    IconButton(onClick = onShare) { Icon(Icons.Rounded.Share, "Chia sẻ") }
                    IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "Xoá", tint = cs.error) }
                }
            }
        }
    }
}
