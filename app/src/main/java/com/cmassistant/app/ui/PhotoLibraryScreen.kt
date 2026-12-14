package com.cmassistant.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cmassistant.app.data.CustomerEntity
import com.cmassistant.app.data.PhotoCategories
import com.cmassistant.app.data.PhotoEntity
import java.io.File

@Composable
fun PhotoLibraryScreen(
    state: UiState,
    onToggleWatermark: (Boolean) -> Unit,
    onQuickPhoto: (CustomerEntity?) -> Unit,
    onRecategorize: (PhotoEntity, String) -> Unit,
    onDeletePhoto: (PhotoEntity) -> Unit,
    onExportZip: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf("全部") }
    var previewPhoto by remember { mutableStateOf<PhotoEntity?>(null) }

    val customerMap = remember(state.customers) {
        state.customers.associateBy { it.customerCode }
    }
    val filteredPhotos = remember(state.photos, selectedCategory) {
        if (selectedCategory == "全部") state.photos
        else state.photos.filter { it.category == selectedCategory }
    }
    val grouped = remember(filteredPhotos) {
        filteredPhotos.groupBy { it.customerCode }.entries.toList()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("自动业务水印", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("拍摄时自动打上：企业字号 + 许可证号 + 时间", fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                        Switch(checked = state.watermarkEnabled, onCheckedChange = onToggleWatermark)
                    }
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("共归档 ${state.photos.size} 张照片", fontSize = 12.sp, color = Color(0xFF475569))
                        FilledTonalButton(
                            onClick = onExportZip,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("打包导出 ZIP", fontSize = 12.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (listOf("全部") + PhotoCategories.ALL).forEach { cat ->
                    val cnt = if (cat == "全部") state.photos.size else state.photos.count { it.category == cat }
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text("$cat ($cnt)", fontSize = 12.sp) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (grouped.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无照片，点击右下角「拍照归档」开始整理", color = Color(0xFF94A3B8), fontSize = 13.sp)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(grouped, key = { it.key }) { (code, list) ->
                        val customer = customerMap[code]
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            customer?.displayName ?: code,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            listOfNotNull(
                                                customer?.displayShopSubtitle?.takeIf { it.isNotBlank() },
                                                "${customer?.licenseNo ?: code} · ${list.size} 张"
                                            ).joinToString(" · "),
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(onClick = { onQuickPhoto(customer) }) {
                                        Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("补拍", fontSize = 12.sp)
                                    }
                                }

                                list.chunked(2).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { photo ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(4f / 3f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFFE2E8F0))
                                                    .clickable { previewPhoto = photo }
                                            ) {
                                                AsyncImage(
                                                    model = File(photo.filePath),
                                                    contentDescription = photo.category,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Surface(
                                                    color = Color(0xBF0F172A),
                                                    shape = RoundedCornerShape(6.dp),
                                                    modifier = Modifier.padding(6.dp).align(Alignment.TopStart)
                                                ) {
                                                    Text(
                                                        photo.category,
                                                        color = Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { onQuickPhoto(null) },
            containerColor = Color(0xFF1677FF),
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("拍照归档", fontWeight = FontWeight.Bold)
        }
    }

    previewPhoto?.let { photo ->
        AlertDialog(
            onDismissRequest = { previewPhoto = null },
            title = { Text("${customerMap[photo.customerCode]?.displayName ?: ""} · ${photo.category}", fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AsyncImage(
                        model = File(photo.filePath),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Text("归档路径：${photo.relativePath}", fontSize = 11.sp, color = Color(0xFF64748B))
                    if (photo.note.isNotBlank()) {
                        Text("备注：${photo.note}", fontSize = 12.sp)
                    }
                    Text("调整分类：", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PhotoCategories.ALL.forEach { cat ->
                            FilterChip(
                                selected = photo.category == cat,
                                onClick = {
                                    onRecategorize(photo, cat)
                                    previewPhoto = null
                                },
                                label = { Text(cat, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewPhoto = null }) { Text("关闭") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDeletePhoto(photo)
                        previewPhoto = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFDC2626))
                ) { Text("删除照片") }
            }
        )
    }
}
