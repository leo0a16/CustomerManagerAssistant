package com.cmassistant.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amap.api.maps.MapsInitializer
import com.cmassistant.app.data.CustomerEntity
import com.cmassistant.app.data.PhotoCategories
import com.cmassistant.app.ui.*
import com.cmassistant.app.util.PhotoStorageManager

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        MapsInitializer.updatePrivacyShow(this, true, true)
        MapsInitializer.updatePrivacyAgree(this, true)

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF1677FF),
                    secondary = Color(0xFF10B981),
                    background = Color(0xFFF4F6F9),
                    surface = Color.White
                )
            ) {
                CustomerManagerApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerManagerApp(vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsState()

    var activeTab by remember { mutableIntStateOf(0) }
    var detailCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var captureTarget by remember { mutableStateOf<CustomerEntity?>(null) }
    var pendingCategory by remember { mutableStateOf(PhotoCategories.COUNTER) }
    var pendingNote by remember { mutableStateOf("") }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var importMenuExpanded by remember { mutableStateOf(false) }
    var showVisitPlanModeDialog by remember { mutableStateOf(false) }
    var replaceVisitPlanOnImport by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }
    LaunchedEffect(Unit) {
        permLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.CAMERA
            )
        )
    }

    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.clearToast()
        }
    }

    val excelMimeTypes = arrayOf(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "text/csv",
        "text/comma-separated-values",
        "*/*"
    )

    // 导入客户档案库
    val importLibraryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { vm.importExcel(it, it.lastPathSegment ?: "customers.xlsx") }
    }

    // 导入今日拜访计划
    val importVisitPlanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            vm.importVisitPlanExcel(
                uri = it,
                fileName = it.lastPathSegment ?: "visit_plan.xlsx",
                replaceExisting = replaceVisitPlanOnImport,
                onComplete = { count -> if (count > 0) activeTab = 1 }
            )
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = tempCameraUri
        val target = captureTarget
        if (success && uri != null && target != null) {
            vm.savePhoto(target, uri, pendingCategory, pendingNote)
            captureTarget = null
            pendingNote = ""
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val target = captureTarget
        if (uri != null && target != null) {
            vm.savePhoto(target, uri, pendingCategory, pendingNote)
            captureTarget = null
            pendingNote = ""
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1677FF),
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                title = {
                    Column {
                        Text("客户经理助手", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "本地离线库 · 共 ${state.customers.size} 户 · 高德导航版",
                            fontSize = 11.sp,
                            color = Color(0xFFDBEAFE)
                        )
                    }
                },
                actions = {
                    Box {
                        TextButton(onClick = { importMenuExpanded = true }) {
                            Icon(Icons.Default.UploadFile, contentDescription = "导入Excel", tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text("导入Excel", color = Color.White, fontSize = 12.sp)
                        }
                        DropdownMenu(
                            expanded = importMenuExpanded,
                            onDismissRequest = { importMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.PlaylistAddCheck, contentDescription = null) },
                                text = { Text("导入今日拜访计划（批量勾选）") },
                                onClick = {
                                    importMenuExpanded = false
                                    showVisitPlanModeDialog = true
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.TableChart, contentDescription = null) },
                                text = { Text("导入/更新客户档案库") },
                                onClick = {
                                    importMenuExpanded = false
                                    importLibraryLauncher.launch(excelMimeTypes)
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    icon = { Icon(Icons.Default.People, contentDescription = "客户") },
                    label = { Text("客户") }
                )
                NavigationBarItem(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    icon = {
                        BadgedBox(badge = {
                            if (state.selectedCodes.isNotEmpty()) {
                                Badge { Text("${state.selectedCodes.size}") }
                            }
                        }) {
                            Icon(Icons.Default.Map, contentDescription = "高德路线")
                        }
                    },
                    label = { Text("高德路线") }
                )
                NavigationBarItem(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    icon = {
                        BadgedBox(badge = {
                            if (state.photos.isNotEmpty()) {
                                Badge(containerColor = Color(0xFF64748B)) { Text("${state.photos.size}") }
                            }
                        }) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = "照片库")
                        }
                    },
                    label = { Text("照片库") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF4F6F9))
                .padding(padding)
        ) {
            when (activeTab) {
                0 -> CustomerListScreen(
                    state = state,
                    onToggleSelect = vm::toggleSelect,
                    onSelectAll = vm::selectAll,
                    onClearSelection = vm::clearSelection,
                    onDeleteCustomers = vm::deleteCustomers,
                    onOpenDetail = { detailCustomer = it },
                    onQuickPhoto = { captureTarget = it },
                    onImportVisitPlan = { showVisitPlanModeDialog = true },
                    onGoPlanRoute = {
                        vm.setRouteOptimizedMode(true)
                        activeTab = 1
                    }
                )
                1 -> RoutePlanScreen(
                    state = state,
                    orderedStops = vm.getOrderedRoute(state),
                    onSetOptimizedMode = vm::setRouteOptimizedMode,
                    onMoveStop = { code, delta ->
                        val curr = vm.getOrderedRoute(state).map { it.customerCode }
                        vm.moveRouteStop(curr, code, delta)
                    },
                    onToggleVisited = vm::toggleVisited,
                    onQuickPhoto = { captureTarget = it },
                    onOpenDetail = { detailCustomer = it },
                    onGoPickCustomers = { activeTab = 0 },
                    onImportVisitPlan = { showVisitPlanModeDialog = true },
                    onLocationUpdated = vm::updateCurrentLocation
                )
                2 -> PhotoLibraryScreen(
                    state = state,
                    onToggleWatermark = vm::toggleWatermark,
                    onQuickPhoto = { target ->
                        captureTarget = target ?: state.customers.firstOrNull()
                    },
                    onRecategorize = { photo, newCat ->
                        val c = state.customers.find { it.customerCode == photo.customerCode }
                        if (c != null) vm.recategorizePhoto(photo, c, newCat)
                    },
                    onDeletePhoto = vm::deletePhoto,
                    onExportZip = {
                        vm.exportPhotosZip { zipUri ->
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "application/zip"
                                putExtra(Intent.EXTRA_STREAM, zipUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, "分享/导出客户照片归档包"))
                        }
                    }
                )
            }
        }
    }

    // 选择导入今日拜访计划的方式（追加 / 覆盖）
    if (showVisitPlanModeDialog) {
        AlertDialog(
            onDismissRequest = { showVisitPlanModeDialog = false },
            title = { Text("导入 Excel 批量添加今日拜访计划", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "支持直接导入完整客户表，或仅包含「客户编码 / 零售许可证号 / 企业字号名称」的 Excel(.xlsx) 或 CSV 名单。导入后自动勾选并跳转到高德最短路线规划。",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(onClick = {
                    replaceVisitPlanOnImport = false
                    showVisitPlanModeDialog = false
                    importVisitPlanLauncher.launch(excelMimeTypes)
                }) { Text("追加到今日计划") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showVisitPlanModeDialog = false }) { Text("取消") }
                    OutlinedButton(onClick = {
                        replaceVisitPlanOnImport = true
                        showVisitPlanModeDialog = false
                        importVisitPlanLauncher.launch(excelMimeTypes)
                    }) { Text("覆盖今日计划") }
                }
            }
        )
    }

    // 客户档案详情弹窗（含删除单个客户）
    detailCustomer?.let { current ->
        val fresh = state.customers.find { it.customerCode == current.customerCode } ?: current
        CustomerDetailSheet(
            customer = fresh,
            photos = state.photos.filter { it.customerCode == fresh.customerCode },
            onDismiss = { detailCustomer = null },
            onSavePhone = { vm.savePatchedPhone(fresh.customerCode, it) },
            onCalibrateCoord = { vm.calibrateCustomerCoord(fresh.customerCode) },
            onQuickPhoto = { captureTarget = fresh },
            onDeleteCustomer = {
                vm.deleteCustomers(listOf(fresh.customerCode))
                detailCustomer = null
            }
        )
    }

    // 拍照 / 相册归档弹窗
    captureTarget?.let { target ->
        CapturePhotoDialog(
            customers = state.customers,
            initialCustomer = target,
            selectedCategory = pendingCategory,
            note = pendingNote,
            onCustomerChange = { captureTarget = it },
            onCategoryChange = { pendingCategory = it },
            onNoteChange = { pendingNote = it },
            onLaunchCamera = {
                val (_, uri) = PhotoStorageManager.createTempCameraUri(context)
                tempCameraUri = uri
                cameraLauncher.launch(uri)
            },
            onLaunchGallery = {
                galleryLauncher.launch("image/*")
            },
            onDismiss = { captureTarget = null }
        )
    }
}
