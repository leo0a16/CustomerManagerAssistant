package com.cmassistant.app.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cmassistant.app.data.CustomerEntity
import com.cmassistant.app.data.PhotoCategories
import com.cmassistant.app.data.PhotoEntity
import com.cmassistant.app.util.AmapNavigator
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDetailSheet(
    customer: CustomerEntity,
    photos: List<PhotoEntity>,
    onDismiss: () -> Unit,
    onSavePhone: (String) -> Unit,
    onCalibrateCoord: () -> Unit,
    onQuickPhoto: () -> Unit,
    onDeleteCustomer: () -> Unit
) {
    val context = LocalContext.current
    var phoneInput by remember(customer.customerCode, customer.displayPhone) {
        mutableStateOf(customer.displayPhone)
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(customer.displayName, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (customer.displayShopSubtitle.isNotBlank()) {
                Text(customer.displayShopSubtitle, fontSize = 13.sp, color = Color(0xFF1E40AF), fontWeight = FontWeight.Medium)
            }
            Text(
                "许可证号：${customer.licenseNo} · ${customer.tierName} · ${customer.terminalType}",
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { AmapNavigator.navigateTo(context, customer) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("高德导航", fontSize = 12.sp)
                }
                FilledTonalButton(
                    onClick = onQuickPhoto,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("拍照归档", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        if (!customer.hasRealPhone) {
                            Toast.makeText(context, "请先在下方补全真实手机号", Toast.LENGTH_SHORT).show()
                        } else {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.displayPhone}")))
                        }
                    },
                    modifier = Modifier.weight(0.9f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("拨号", fontSize = 12.sp)
                }
            }

            Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (customer.hasRealPhone) "联系电话（已本地补全 · 重导Excel不覆盖）"
                        else "联系电话（Excel脱敏，建议补全真实号码）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF92400E)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("输入11位手机号", fontSize = 12.sp) }
                        )
                        Button(onClick = { onSavePhone(phoneInput) }) { Text("保存") }
                    }
                }
            }

            Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("高德坐标 (GCJ-02)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "%.6f, %.6f %s".format(
                                customer.gcjLng, customer.gcjLat,
                                if (customer.coordCalibrated) "(已现场校准)" else "(表格转换)"
                            ),
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    OutlinedButton(onClick = onCalibrateCoord) { Text("现场校准", fontSize = 12.sp) }
                }
            }

            Text("该客户专属照片 (${photos.size} 张)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (photos.isEmpty()) {
                Text("暂无照片，点击上方「拍照归档」添加", fontSize = 12.sp, color = Color(0xFF94A3B8))
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    photos.forEach { p ->
                        Box(
                            modifier = Modifier
                                .size(width = 112.dp, height = 84.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFE2E8F0))
                        ) {
                            AsyncImage(
                                model = File(p.filePath),
                                contentDescription = p.category,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                color = Color(0xBF0F172A),
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.padding(4.dp).align(Alignment.BottomStart)
                            ) {
                                Text(p.category, color = Color.White, fontSize = 9.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                            }
                        }
                    }
                }
            }

            Text("完整业务档案", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            InfoRow("企业字号", customer.companyName)
            InfoRow("店铺门头", customer.shopName)
            InfoRow("负责人", customer.ownerName)
            InfoRow("经营场所", customer.address)
            InfoRow("营销线路", customer.routeLine)
            InfoRow("订货批次", customer.orderBatch)
            InfoRow("市场/业态", "${customer.marketType} · ${customer.businessType}")
            InfoRow("信用等级", "${customer.creditLevel}级 (${customer.creditScore})")

            HorizontalDivider(color = Color(0xFFF1F5F9))

            // 客户管理：删除该客户
            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("删除该客户及关联照片", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除「${customer.displayName}」？", fontWeight = FontWeight.Bold) },
            text = { Text("删除后将同步清理该客户的 ${photos.size} 张本地照片，且无法恢复。") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteCustomer()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = Color(0xFF64748B))
        Text(value.ifBlank { "-" }, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun CapturePhotoDialog(
    customers: List<CustomerEntity>,
    initialCustomer: CustomerEntity,
    selectedCategory: String,
    note: String,
    onCustomerChange: (CustomerEntity) -> Unit,
    onCategoryChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onLaunchCamera: () -> Unit,
    onLaunchGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    var dropdownExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("拍照 / 上传并自动归档", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1. 归属客户", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Box {
                    OutlinedButton(
                        onClick = { dropdownExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("${initialCustomer.displayName} (${initialCustomer.ownerName})", maxLines = 1)
                    }
                    DropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }) {
                        customers.forEach { c ->
                            DropdownMenuItem(
                                text = { Text("${c.displayName} · ${c.tierName}") },
                                onClick = {
                                    onCustomerChange(c)
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("2. 照片分类", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PhotoCategories.ALL.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onCategoryChange(cat) },
                            label = { Text(cat, fontSize = 12.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChange,
                    label = { Text("备注（选填）", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "归档目录：${initialCustomer.displayName}_${initialCustomer.licenseNo}/$selectedCategory/",
                    fontSize = 11.sp,
                    color = Color(0xFF1677FF)
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onLaunchGallery) { Text("相册上传") }
                Button(onClick = onLaunchCamera) { Text("立即拍照") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
