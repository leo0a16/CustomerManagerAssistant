package com.cmassistant.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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

data class CustomerFilterState(
    val onlySelected: Boolean = false,
    val onlyWithPhotos: Boolean = false,
    val onlyMissingCoord: Boolean = false,
    val routeLines: Set<String> = emptySet(),
    val orderBatches: Set<String> = emptySet(),
    val tiers: Set<String> = emptySet(),
    val terminalTypes: Set<String> = emptySet(),
    val marketTypes: Set<String> = emptySet(),
    val businessTypes: Set<String> = emptySet()
) {
    val activeDimensionCount: Int
        get() = (if (onlySelected) 1 else 0) +
            (if (onlyWithPhotos) 1 else 0) +
            (if (onlyMissingCoord) 1 else 0) +
            routeLines.size + orderBatches.size + tiers.size +
            terminalTypes.size + marketTypes.size + businessTypes.size

    fun isEmpty(): Boolean = activeDimensionCount == 0
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomerListScreen(
    state: UiState,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (List<String>) -> Unit,
    onClearSelection: () -> Unit,
    onDeleteCustomers: (List<String>) -> Unit,
    onOpenDetail: (CustomerEntity) -> Unit,
    onQuickPhoto: (CustomerEntity) -> Unit,
    onImportVisitPlan: () -> Unit,
    onGoPlanRoute: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(CustomerFilterState()) }
    var showFilterSheet by remember { mutableStateOf(false) }

    // 客户管理（批量删除模式）
    var manageMode by remember { mutableStateOf(false) }
    var deleteSelectedCodes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val photoCounts = remember(state.photos) {
        state.photos.groupingBy { it.customerCode }.eachCount()
    }

    val filtered = remember(state.customers, state.selectedCodes, photoCounts, search, filter) {
        val q = search.trim().lowercase()
        state.customers.filter { c ->
            if (filter.onlySelected && c.customerCode !in state.selectedCodes) return@filter false
            if (filter.onlyWithPhotos && (photoCounts[c.customerCode] ?: 0) == 0) return@filter false
            if (filter.onlyMissingCoord && c.hasValidCoord) return@filter false
            if (filter.routeLines.isNotEmpty() && c.routeLine !in filter.routeLines) return@filter false
            if (filter.orderBatches.isNotEmpty() && c.orderBatch !in filter.orderBatches) return@filter false
            if (filter.tiers.isNotEmpty() && c.tierName !in filter.tiers) return@filter false
            if (filter.terminalTypes.isNotEmpty() && c.terminalType !in filter.terminalTypes) return@filter false
            if (filter.marketTypes.isNotEmpty() && c.marketType !in filter.marketTypes) return@filter false
            if (filter.businessTypes.isNotEmpty() && c.businessType !in filter.businessTypes) return@filter false

            if (q.isNotEmpty()) {
                val hit = c.companyName.lowercase().contains(q) ||
                    c.shopName.lowercase().contains(q) ||
                    c.ownerName.lowercase().contains(q) ||
                    c.licenseNo.lowercase().contains(q) ||
                    c.address.lowercase().contains(q) ||
                    c.routeLine.lowercase().contains(q)
                if (!hit) return@filter false
            }
            true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            // 搜索栏 + 高级筛选按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("搜索企业字号、门头、负责人、地址...", fontSize = 13.sp) },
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
                    modifier = Modifier.weight(1f)
                )

                FilledTonalButton(
                    onClick = { showFilterSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (filter.isEmpty()) Color.White else Color(0xFFDBEAFE),
                        contentColor = if (filter.isEmpty()) Color(0xFF334155) else Color(0xFF1677FF)
                    )
                ) {
                    Icon(Icons.Default.FilterList, contentDescription = "筛选", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (filter.isEmpty()) "筛选" else "筛选(${filter.activeDimensionCount})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // 快捷状态条 + 导入今日计划 + 客户管理切换
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = filter.onlySelected,
                    onClick = { filter = filter.copy(onlySelected = !filter.onlySelected) },
                    label = { Text("已选拜访 (${state.selectedCodes.size})", fontSize = 12.sp) }
                )
                FilterChip(
                    selected = filter.onlyWithPhotos,
                    onClick = { filter = filter.copy(onlyWithPhotos = !filter.onlyWithPhotos) },
                    label = { Text("有照片", fontSize = 12.sp) }
                )
                AssistChip(
                    onClick = onImportVisitPlan,
                    leadingIcon = { Icon(Icons.Default.PlaylistAdd, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("导入今日计划", fontSize = 12.sp) }
                )
                FilterChip(
                    selected = manageMode,
                    onClick = {
                        manageMode = !manageMode
                        deleteSelectedCodes = emptySet()
                    },
                    leadingIcon = { Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text(if (manageMode) "退出管理" else "客户管理", fontSize = 12.sp) }
                )
                if (!filter.isEmpty()) {
                    TextButton(onClick = { filter = CustomerFilterState() }) {
                        Text("重置筛选", fontSize = 12.sp, color = Color(0xFFDC2626))
                    }
                }
            }

            // 当前生效的多维筛选标签摘要
            if (filter.routeLines.isNotEmpty() || filter.orderBatches.isNotEmpty() ||
                filter.tiers.isNotEmpty() || filter.terminalTypes.isNotEmpty() ||
                filter.marketTypes.isNotEmpty() || filter.businessTypes.isNotEmpty() || filter.onlyMissingCoord
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 2.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    filter.routeLines.forEach { v ->
                        InputChip(
                            selected = true,
                            onClick = { filter = filter.copy(routeLines = filter.routeLines - v) },
                            label = { Text(v, fontSize = 11.sp) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp)) }
                        )
                    }
                    filter.orderBatches.forEach { v ->
                        InputChip(
                            selected = true,
                            onClick = { filter = filter.copy(orderBatches = filter.orderBatches - v) },
                            label = { Text(v, fontSize = 11.sp) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp)) }
                        )
                    }
                    filter.tiers.forEach { v ->
                        InputChip(
                            selected = true,
                            onClick = { filter = filter.copy(tiers = filter.tiers - v) },
                            label = { Text(v, fontSize = 11.sp) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp)) }
                        )
                    }
                    filter.terminalTypes.forEach { v ->
                        InputChip(
                            selected = true,
                            onClick = { filter = filter.copy(terminalTypes = filter.terminalTypes - v) },
                            label = { Text(v, fontSize = 11.sp) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp)) }
                        )
                    }
                    filter.marketTypes.forEach { v ->
                        InputChip(
                            selected = true,
                            onClick = { filter = filter.copy(marketTypes = filter.marketTypes - v) },
                            label = { Text(v, fontSize = 11.sp) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp)) }
                        )
                    }
                    filter.businessTypes.forEach { v ->
                        InputChip(
                            selected = true,
                            onClick = { filter = filter.copy(businessTypes = filter.businessTypes - v) },
                            label = { Text(v, fontSize = 11.sp) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp)) }
                        )
                    }
                }
            }

            // 计数与批量操作行
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (manageMode) "管理模式：已勾选 ${deleteSelectedCodes.size} 户待删除"
                    else "匹配 ${filtered.size} / ${state.customers.size} 户 · 今日计划 ${state.selectedCodes.size} 户",
                    fontSize = 12.sp,
                    color = if (manageMode) Color(0xFFDC2626) else Color(0xFF64748B),
                    fontWeight = if (manageMode) FontWeight.Bold else FontWeight.Normal
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (manageMode) {
                        TextButton(
                            onClick = { deleteSelectedCodes = filtered.map { it.customerCode }.toSet() },
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { Text("全选当前", fontSize = 12.sp, color = Color(0xFFDC2626)) }
                        TextButton(
                            onClick = { deleteSelectedCodes = emptySet() },
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { Text("取消勾选", fontSize = 12.sp, color = Color(0xFF64748B)) }
                    } else {
                        TextButton(
                            onClick = { onSelectAll(filtered.map { it.customerCode }) },
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { Text("全选当前", fontSize = 12.sp) }
                        TextButton(
                            onClick = onClearSelection,
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { Text("清空计划", fontSize = 12.sp, color = Color(0xFF64748B)) }
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("当前筛选条件下暂无客户", color = Color(0xFF64748B), fontSize = 14.sp)
                        if (!filter.isEmpty() || search.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = {
                                search = ""
                                filter = CustomerFilterState()
                            }) { Text("清空搜索和筛选") }
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(filtered, key = { it.customerCode }) { customer ->
                        val checked = if (manageMode) {
                            customer.customerCode in deleteSelectedCodes
                        } else {
                            customer.customerCode in state.selectedCodes
                        }
                        val photoCount = photoCounts[customer.customerCode] ?: 0
                        CustomerCard(
                            customer = customer,
                            checked = checked,
                            manageMode = manageMode,
                            photoCount = photoCount,
                            onToggle = {
                                if (manageMode) {
                                    deleteSelectedCodes = if (customer.customerCode in deleteSelectedCodes) {
                                        deleteSelectedCodes - customer.customerCode
                                    } else {
                                        deleteSelectedCodes + customer.customerCode
                                    }
                                } else {
                                    onToggleSelect(customer.customerCode)
                                }
                            },
                            onOpenDetail = { onOpenDetail(customer) },
                            onQuickPhoto = { onQuickPhoto(customer) }
                        )
                    }
                }
            }
        }

        // 底部浮动栏：管理模式显示批量删除；普通模式显示规划路线
        if (manageMode && deleteSelectedCodes.isNotEmpty()) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF7F1D1D),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "已选 ${deleteSelectedCodes.size} 位客户",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = { showBatchDeleteConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("批量删除", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (!manageMode && state.selectedCodes.isNotEmpty()) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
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
                            "已选 ${state.selectedCodes.size} 家今日拜访客户",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("自动按高德最短路径排序", color = Color(0xFF94A3B8), fontSize = 11.sp)
                    }
                    Button(onClick = onGoPlanRoute, shape = RoundedCornerShape(12.dp)) {
                        Text("规划路线", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }

    // 多维度完整筛选抽屉（展示所有选项，绝不截断）
    if (showFilterSheet) {
        val allRoutes = remember(state.customers) { state.customers.map { it.routeLine }.filter { it.isNotBlank() }.distinct().sorted() }
        val allBatches = remember(state.customers) { state.customers.map { it.orderBatch }.filter { it.isNotBlank() }.distinct().sorted() }
        val allTiers = remember(state.customers) { state.customers.map { it.tierName }.filter { it.isNotBlank() }.distinct().sorted() }
        val allTerminals = remember(state.customers) { state.customers.map { it.terminalType }.filter { it.isNotBlank() }.distinct().sorted() }
        val allMarkets = remember(state.customers) { state.customers.map { it.marketType }.filter { it.isNotBlank() }.distinct().sorted() }
        val allBiz = remember(state.customers) { state.customers.map { it.businessType }.filter { it.isNotBlank() }.distinct().sorted() }

        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }, containerColor = Color.White) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("全维度筛选（支持多选组合）", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { filter = CustomerFilterState() }) {
                        Text("重置全部", color = Color(0xFFDC2626))
                    }
                }

                // 状态筛选项
                FilterSection("状态筛选", listOf("仅看已选拜访", "仅看有照片", "仅看缺少坐标")) { label ->
                    val selected = when (label) {
                        "仅看已选拜访" -> filter.onlySelected
                        "仅看有照片" -> filter.onlyWithPhotos
                        else -> filter.onlyMissingCoord
                    }
                    FilterChip(
                        selected = selected,
                        onClick = {
                            filter = when (label) {
                                "仅看已选拜访" -> filter.copy(onlySelected = !filter.onlySelected)
                                "仅看有照片" -> filter.copy(onlyWithPhotos = !filter.onlyWithPhotos)
                                else -> filter.copy(onlyMissingCoord = !filter.onlyMissingCoord)
                            }
                        },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }

                if (allRoutes.isNotEmpty()) {
                    MultiSelectFilterSection("营销线路 (${allRoutes.size})", allRoutes, filter.routeLines) {
                        filter = filter.copy(routeLines = it)
                    }
                }
                if (allBatches.isNotEmpty()) {
                    MultiSelectFilterSection("订货批次 (${allBatches.size})", allBatches, filter.orderBatches) {
                        filter = filter.copy(orderBatches = it)
                    }
                }
                if (allTiers.isNotEmpty()) {
                    MultiSelectFilterSection("客户档位 (${allTiers.size})", allTiers, filter.tiers) {
                        filter = filter.copy(tiers = it)
                    }
                }
                if (allTerminals.isNotEmpty()) {
                    MultiSelectFilterSection("现代终端细分 (${allTerminals.size})", allTerminals, filter.terminalTypes) {
                        filter = filter.copy(terminalTypes = it)
                    }
                }
                if (allMarkets.isNotEmpty()) {
                    MultiSelectFilterSection("市场类型 (${allMarkets.size})", allMarkets, filter.marketTypes) {
                        filter = filter.copy(marketTypes = it)
                    }
                }
                if (allBiz.isNotEmpty()) {
                    MultiSelectFilterSection("业态类型 (${allBiz.size})", allBiz, filter.businessTypes) {
                        filter = filter.copy(businessTypes = it)
                    }
                }

                Button(
                    onClick = { showFilterSheet = false },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("查看符合条件的 ${filtered.size} 位客户", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // 批量删除二次确认
    if (showBatchDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text("确认删除所选客户？", fontWeight = FontWeight.Bold) },
            text = { Text("即将永久删除选中的 ${deleteSelectedCodes.size} 位客户及其关联的本地照片，操作不可恢复。") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCustomers(deleteSelectedCodes.toList())
                        deleteSelectedCodes = emptySet()
                        manageMode = false
                        showBatchDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSection(
    title: String,
    options: List<String>,
    chipContent: @Composable (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { chipContent(it) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiSelectFilterSection(
    title: String,
    options: List<String>,
    selectedSet: Set<String>,
    onChange: (Set<String>) -> Unit
) {
    FilterSection(title, options) { item ->
        val selected = item in selectedSet
        FilterChip(
            selected = selected,
            onClick = { onChange(if (selected) selectedSet - item else selectedSet + item) },
            label = { Text(item, fontSize = 12.sp) }
        )
    }
}

@Composable
private fun CustomerCard(
    customer: CustomerEntity,
    checked: Boolean,
    manageMode: Boolean,
    photoCount: Int,
    onToggle: () -> Unit,
    onOpenDetail: () -> Unit,
    onQuickPhoto: () -> Unit
) {
    val borderColor = when {
        manageMode && checked -> Color(0xFFEF4444)
        checked -> Color(0xFF1677FF)
        else -> Color(0xFFE2E8F0)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggle() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = if (manageMode) Color(0xFFDC2626) else Color(0xFF1677FF)
                    )
                )
                Column(modifier = Modifier.weight(1f).padding(top = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 主标题：企业（字号）名称
                        Text(
                            customer.displayName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (customer.tierName.isNotBlank()) {
                            Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(6.dp)) {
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

                    // 副标题：店铺门头名称
                    if (customer.displayShopSubtitle.isNotBlank()) {
                        Text(
                            customer.displayShopSubtitle,
                            fontSize = 12.sp,
                            color = Color(0xFF1E40AF),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    Text(
                        "${customer.ownerName} · ${customer.terminalType} · ${customer.routeLine}",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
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

            if (!manageMode) {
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
}
