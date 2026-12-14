package com.cmassistant.app.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmassistant.app.data.CustomerEntity

@Composable
fun CustomerListScreen(
    state: UiState,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (List<String>) -> Unit,
    onClearSelection: () -> Unit,
    onOpenDetail: (CustomerEntity) -> Unit,
    onQuickPhoto: (CustomerEntity) -> Unit,
    onGoPlanRoute: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("全部") }

    val routeLines = remember(state.customers) {
        state.customers.map { it.routeLine }.filter { it.isNotBlank() }.distinct().take(3)
    }
    val filterOptions = remember(routeLines) {
        listOf("全部", "已选拜访") + routeLines + listOf("现代终端", "农网")
    }

    val filtered = remember(state.customers, state.selectedCodes, search, activeFilter) {
        val q = search.trim().lowercase()
        state.customers.filter { c ->
            val passFilter = when (activeFilter) {
                "全部" -> true
                "已选拜访" -> c.customerCode in state.selectedCodes
                "现代终端" -> c.terminalType == "现代终端"
                "农网" -> c.marketType == "农网"
                else -> c.routeLine == activeFilter
            }
            val passSearch = q.isEmpty() ||
                c.shopName.lowercase().contains(q) ||
                c.ownerName.lowercase().contains(q) ||
                c.licenseNo.lowercase().contains(q) ||
                c.address.lowercase().contains(q)
            passFilter && passSearch
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("搜索门头名、负责人、许可证号、地址...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filterOptions.forEach { label ->
                    FilterChip(
                        selected = activeFilter == label,
                        onClick = { activeFilter = label },
                        label = {
                            val text = if (label == "已选拜访") "$label (${state.selectedCodes.size})" else label
                            Text(text, fontSize = 12.sp)
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "显示 ${filtered.size} 户 · 已选 ${state.selectedCodes.size} 户",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(
                        onClick = { onSelectAll(filtered.map { it.customerCode }) },
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) { Text("全选当前", fontSize = 12.sp) }
                    TextButton(
                        onClick = onClearSelection,
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) { Text("清空勾选", fontSize = 12.sp, color = Color(0xFF64748B)) }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 84.dp)
            ) {
                items(filtered, key = { it.customerCode }) { customer ->
                    val checked = customer.customerCode in state.selectedCodes
                    val photoCount = state.photos.count { it.customerCode == customer.customerCode }
                    CustomerCard(
                        customer = customer,
                        checked = checked,
                        photoCount = photoCount,
                        onToggle = { onToggleSelect(customer.customerCode) },
                        onOpenDetail = { onOpenDetail(customer) },
                        onQuickPhoto = { onQuickPhoto(customer) }
                    )
                }
            }
        }

        // 底部浮动规划栏
        if (state.selectedCodes.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF0F172A),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "已选 ${state.selectedCodes.size} 家待拜访客户",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("自动按高德最短路径排序", color = Color(0xFF94A3B8), fontSize = 11.sp)
                    }
                    Button(
                        onClick = onGoPlanRoute,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("规划路线", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerCard(
    customer: CustomerEntity,
    checked: Boolean,
    photoCount: Int,
    onToggle: () -> Unit,
    onOpenDetail: () -> Unit,
    onQuickPhoto: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, if (checked) Color(0xFF1677FF) else Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Checkbox(checked = checked, onCheckedChange = { onToggle() })
                Column(modifier = Modifier.weight(1f).padding(top = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            customer.shopName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (customer.tierName.isNotBlank()) {
                            Surface(
                                color = Color(0xFFFEF3C7),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    customer.tierName,
                                    color = Color(0xFF92400E),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        "${customer.ownerName} · ${customer.terminalType} · ${customer.routeLine}",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        customer.address,
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFFF1F5F9))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (photoCount > 0) "已存 $photoCount 张照片" else "暂无照片",
                    fontSize = 12.sp,
                    color = if (photoCount > 0) Color(0xFF1677FF) else Color(0xFF94A3B8)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onQuickPhoto,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("拍照", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenDetail,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("档案", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
