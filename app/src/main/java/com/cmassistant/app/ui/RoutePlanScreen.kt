package com.cmassistant.app.ui

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.*
import com.cmassistant.app.data.CustomerEntity
import com.cmassistant.app.util.AmapNavigator
import com.cmassistant.app.util.GeoCoordConverter
import com.cmassistant.app.util.GeoPoint
import com.cmassistant.app.util.RouteOptimizer
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun RoutePlanScreen(
    state: UiState,
    orderedStops: List<CustomerEntity>,
    onSetOptimizedMode: (Boolean) -> Unit,
    onMoveStop: (String, Int) -> Unit,
    onToggleVisited: (String) -> Unit,
    onQuickPhoto: (CustomerEntity) -> Unit,
    onOpenDetail: (CustomerEntity) -> Unit,
    onGoPickCustomers: () -> Unit,
    onImportVisitPlan: () -> Unit,
    onLocationUpdated: (Double, Double) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val selectedRaw = remember(state.customers, state.selectedCodes) {
        val m = state.customers.associateBy { it.customerCode }
        state.selectedCodes.mapNotNull { m[it] }
    }
    val origKm = remember(state.currentLocation, selectedRaw) {
        RouteOptimizer.totalRouteKm(state.currentLocation, selectedRaw)
    }
    val optKm = remember(state.currentLocation, selectedRaw) {
        RouteOptimizer.totalRouteKm(state.currentLocation, RouteOptimizer.optimize(state.currentLocation, selectedRaw))
    }
    val currKm = remember(state.currentLocation, orderedStops) {
        RouteOptimizer.totalRouteKm(state.currentLocation, orderedStops)
    }
    val savedKm = max(0.0, origKm - optKm)
    val estMinutes = ((currKm / 38.0) * 60 + orderedStops.size * 6).roundToInt()
    val doneCount = orderedStops.count { it.customerCode in state.visitedCodes }

    val mapView = remember {
        MapView(context).apply { onCreate(Bundle()) }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    LaunchedEffect(orderedStops, state.visitedCodes, state.currentLocation) {
        val aMap = mapView.map ?: return@LaunchedEffect
        aMap.clear()
        aMap.isMyLocationEnabled = true
        aMap.setOnMyLocationChangeListener { loc ->
            if (loc != null && loc.latitude != 0.0 && loc.longitude != 0.0) {
                onLocationUpdated(loc.latitude, loc.longitude)
            }
        }

        val startLatLng = LatLng(state.currentLocation.lat, state.currentLocation.lng)
        aMap.addMarker(
            MarkerOptions()
                .position(startLatLng)
                .title("起点：当前位置")
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE))
        )

        val linePoints = mutableListOf(startLatLng)
        val boundsBuilder = LatLngBounds.Builder().include(startLatLng)

        orderedStops.forEachIndexed { idx, stop ->
            if (stop.hasValidCoord) {
                val pt = LatLng(stop.gcjLat, stop.gcjLng)
                linePoints.add(pt)
                boundsBuilder.include(pt)
                val visited = stop.customerCode in state.visitedCodes
                aMap.addMarker(
                    MarkerOptions()
                        .position(pt)
                        .title("第 ${idx + 1} 站：${stop.displayName}")
                        .snippet(stop.displayShopSubtitle.ifBlank { stop.address })
                        .icon(
                            BitmapDescriptorFactory.defaultMarker(
                                if (visited) BitmapDescriptorFactory.HUE_GREEN
                                else BitmapDescriptorFactory.HUE_RED
                            )
                        )
                )
            }
        }

        if (linePoints.size > 1) {
            aMap.addPolyline(
                PolylineOptions()
                    .addAll(linePoints)
                    .width(12f)
                    .color(AndroidColor.parseColor("#1677FF"))
            )
            aMap.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 110))
        } else {
            aMap.animateCamera(CameraUpdateFactory.newLatLngZoom(startLatLng, 13f))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxWidth().height(250.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = state.routeOptimizedMode && state.manualRouteOrder == null,
                            onClick = { onSetOptimizedMode(true) },
                            label = { Text("最短路线", fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = !state.routeOptimizedMode && state.manualRouteOrder == null,
                            onClick = { onSetOptimizedMode(false) },
                            label = { Text("原勾选序", fontSize = 12.sp) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (savedKm > 0.2) {
                            Surface(color = Color(0xFFECFDF5), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    "省 %.1f km".format(savedKm),
                                    color = Color(0xFF047857),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        TextButton(
                            onClick = onImportVisitPlan,
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text("导入计划表", fontSize = 12.sp)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    KpiCell("拜访家数", "${orderedStops.size}")
                    KpiCell("预估里程", "%.1f km".format(currKm), Color(0xFF1677FF))
                    KpiCell("预计耗时", "${estMinutes}分")
                    KpiCell("已打卡", "$doneCount/${orderedStops.size}", Color(0xFF10B981))
                }
            }
        }

        if (orderedStops.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("尚未添加今日拜访计划", fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onImportVisitPlan) { Text("导入今日计划表") }
                        OutlinedButton(onClick = onGoPickCustomers) { Text("手动勾选客户") }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(orderedStops, key = { _, c -> c.customerCode }) { index, stop ->
                    val prevPt = if (index == 0) state.currentLocation
                    else GeoPoint(orderedStops[index - 1].gcjLat, orderedStops[index - 1].gcjLng)
                    val legKm = GeoCoordConverter.estimatedRoadKm(prevPt, GeoPoint(stop.gcjLat, stop.gcjLng))
                    val visited = stop.customerCode in state.visitedCodes
                    val photoCount = state.photos.count { it.customerCode == stop.customerCode }

                    RouteStopCard(
                        index = index,
                        total = orderedStops.size,
                        customer = stop,
                        legKm = legKm,
                        visited = visited,
                        photoCount = photoCount,
                        onMoveUp = { onMoveStop(stop.customerCode, -1) },
                        onMoveDown = { onMoveStop(stop.customerCode, 1) },
                        onNavigate = { AmapNavigator.navigateTo(context, stop) },
                        onQuickPhoto = { onQuickPhoto(stop) },
                        onToggleVisited = { onToggleVisited(stop.customerCode) },
                        onOpenDetail = { onOpenDetail(stop) }
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiCell(label: String, value: String, color: Color = Color(0xFF0F172A)) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = color)
        Text(label, fontSize = 11.sp, color = Color(0xFF64748B))
    }
}

@Composable
private fun RouteStopCard(
    index: Int,
    total: Int,
    customer: CustomerEntity,
    legKm: Double,
    visited: Boolean,
    photoCount: Int,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onNavigate: () -> Unit,
    onQuickPhoto: () -> Unit,
    onToggleVisited: () -> Unit,
    onOpenDetail: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (visited) Color(0xFFF0FDF4) else Color.White),
        border = BorderStroke(1.dp, if (visited) Color(0xFFBBF7D0) else Color(0xFFE2E8F0))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = if (visited) Color(0xFF10B981) else Color(0xFF1677FF),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("${index + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    TextButton(onClick = onOpenDetail, contentPadding = PaddingValues(0.dp)) {
                        Text(
                            customer.displayName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            textDecoration = if (visited) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (customer.displayShopSubtitle.isNotBlank()) {
                        Text(
                            customer.displayShopSubtitle,
                            fontSize = 11.sp,
                            color = Color(0xFF1E40AF),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        "距上站 %.1f km · ${customer.address}".format(legKm),
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column {
                    IconButton(onClick = onMoveUp, enabled = index > 0, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "上移")
                    }
                    IconButton(onClick = onMoveDown, enabled = index < total - 1, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "下移")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onNavigate,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("高德导航", fontSize = 12.sp)
                }
                FilledTonalButton(
                    onClick = onQuickPhoto,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("拍照($photoCount)", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onToggleVisited,
                    modifier = Modifier.weight(0.85f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Text(if (visited) "已打卡" else "打卡", fontSize = 12.sp)
                }
            }
        }
    }
}
