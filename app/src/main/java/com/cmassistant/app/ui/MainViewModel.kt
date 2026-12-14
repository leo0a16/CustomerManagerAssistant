package com.cmassistant.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cmassistant.app.data.*
import com.cmassistant.app.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class UiState(
    val customers: List<CustomerEntity> = emptyList(),
    val photos: List<PhotoEntity> = emptyList(),
    val selectedCodes: List<String> = emptyList(),
    val visitedCodes: Set<String> = emptySet(),
    val routeOptimizedMode: Boolean = true,
    val manualRouteOrder: List<String>? = null,
    val currentLocation: GeoPoint = GeoPoint(32.1395, 120.5080),
    val watermarkEnabled: Boolean = true,
    val toastMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val customerDao = db.customerDao()
    private val photoDao = db.photoDao()

    private val _selectedCodes = MutableStateFlow<List<String>>(emptyList())
    private val _visitedCodes = MutableStateFlow<Set<String>>(emptySet())
    private val _routeOptimizedMode = MutableStateFlow(true)
    private val _manualRouteOrder = MutableStateFlow<List<String>?>(null)
    private val _currentLocation = MutableStateFlow(GeoPoint(32.1395, 120.5080))
    private val _watermarkEnabled = MutableStateFlow(true)
    private val _toastMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<UiState> = combine(
        customerDao.observeAll(),
        photoDao.observeAll(),
        _selectedCodes,
        _visitedCodes,
        _routeOptimizedMode,
        _manualRouteOrder,
        _currentLocation,
        _watermarkEnabled,
        _toastMessage
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        UiState(
            customers = arr[0] as List<CustomerEntity>,
            photos = arr[1] as List<PhotoEntity>,
            selectedCodes = arr[2] as List<String>,
            visitedCodes = arr[3] as Set<String>,
            routeOptimizedMode = arr[4] as Boolean,
            manualRouteOrder = arr[5] as List<String>?,
            currentLocation = arr[6] as GeoPoint,
            watermarkEnabled = arr[7] as Boolean,
            toastMessage = arr[8] as String?
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    init {
        seedInitialTemplateIfEmpty()
    }

    private fun seedInitialTemplateIfEmpty() {
        viewModelScope.launch(Dispatchers.IO) {
            if (customerDao.count() == 0) {
                val sampleGcj = GeoCoordConverter.wgs84ToGcj02(32.131231, 120.464307)
                customerDao.upsertAll(
                    listOf(
                        CustomerEntity(
                            customerCode = "320682100006",
                            licenseNo = "320682100006",
                            companyName = "徐永明商店",
                            shopName = "徐永明超市",
                            ownerName = "徐永明",
                            maskedPhone = "*******9234",
                            address = "江安镇新建村24组50号",
                            tierCode = "D015",
                            tierName = "16档",
                            terminalType = "普通终端",
                            marketType = "农网",
                            businessType = "便利店",
                            routeLine = "营销线-如皋20",
                            orderBatch = "每周一（二批次）",
                            creditLevel = "A",
                            creditScore = "128.00",
                            licenseStatus = "有效",
                            wgsLng = 120.464307,
                            wgsLat = 32.131231,
                            gcjLng = sampleGcj.lng,
                            gcjLat = sampleGcj.lat
                        )
                    )
                )
            }
        }
    }

    fun clearToast() { _toastMessage.value = null }
    fun showToast(msg: String) { _toastMessage.value = msg }

    fun updateCurrentLocation(lat: Double, lng: Double) {
        if (lat in 3.0..54.0 && lng in 73.0..136.0) {
            _currentLocation.value = GeoPoint(lat, lng)
        }
    }

    fun toggleSelect(code: String) {
        val curr = _selectedCodes.value.toMutableList()
        if (curr.contains(code)) curr.remove(code) else curr.add(code)
        _selectedCodes.value = curr
        _manualRouteOrder.value = null
    }

    fun selectAll(codes: List<String>) {
        _selectedCodes.value = (_selectedCodes.value + codes).distinct()
        _manualRouteOrder.value = null
        showToast("已勾选 ${codes.size} 户加入今日拜访")
    }

    fun clearSelection() {
        _selectedCodes.value = emptyList()
        _manualRouteOrder.value = null
    }

    fun setRouteOptimizedMode(optimized: Boolean) {
        _routeOptimizedMode.value = optimized
        _manualRouteOrder.value = null
    }

    fun moveRouteStop(orderedCodes: List<String>, code: String, delta: Int) {
        val list = orderedCodes.toMutableList()
        val idx = list.indexOf(code)
        val target = idx + delta
        if (idx in list.indices && target in list.indices) {
            val item = list.removeAt(idx)
            list.add(target, item)
            _manualRouteOrder.value = list
        }
    }

    fun toggleVisited(code: String) {
        val set = _visitedCodes.value.toMutableSet()
        if (set.contains(code)) set.remove(code) else set.add(code)
        _visitedCodes.value = set
    }

    fun toggleWatermark(enabled: Boolean) {
        _watermarkEnabled.value = enabled
    }

    /** 导入完整客户档案库 */
    fun importExcel(uri: Uri, fileName: String) {
        viewModelScope.launch {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    ExcelImporter.parseFromUri(getApplication(), uri, fileName)
                }
                if (parsed.isEmpty()) {
                    showToast("未解析到有效客户行，请确认表格为 .xlsx 或 .csv")
                    return@launch
                }
                val (added, updated) = withContext(Dispatchers.IO) {
                    customerDao.mergeImported(parsed)
                }
                showToast("客户库导入完成：新增 $added 户，更新 $updated 户")
            } catch (e: Exception) {
                showToast("导入失败：${e.localizedMessage ?: "格式不支持"}")
            }
        }
    }

    /**
     * 导入 Excel 批量添加今日拜访计划：
     * - 优先按 客户编码 / 零售许可证号 匹配本地客户库，其次按 企业字号名称 / 门头名称 匹配；
     * - 若表格本身含完整客户信息且本地库尚无此户，则自动顺带入库；
     * - replaceExisting = true 时覆盖今日计划，false 时追加到今日计划。
     */
    fun importVisitPlanExcel(
        uri: Uri,
        fileName: String,
        replaceExisting: Boolean,
        onComplete: (Int) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val planRows = withContext(Dispatchers.IO) {
                    ExcelImporter.parseVisitPlanFromUri(getApplication(), uri, fileName)
                }
                if (planRows.isEmpty()) {
                    showToast("未从拜访计划表中解析到有效客户")
                    return@launch
                }

                val existingList = withContext(Dispatchers.IO) { customerDao.getAllOnce() }
                val byCode = existingList.associateBy { it.customerCode }.toMutableMap()
                val byLic = existingList.associateBy { it.licenseNo }.toMutableMap()
                val byCompany = existingList.associateBy { it.companyName }.toMutableMap()
                val byShop = existingList.associateBy { it.shopName }.toMutableMap()

                val newToInsert = mutableListOf<CustomerEntity>()
                val matchedCodes = mutableListOf<String>()
                var unmatched = 0

                for (row in planRows) {
                    val existing = byCode[row.customerCode]
                        ?: byLic[row.licenseNo]
                        ?: byCompany[row.companyName]
                        ?: byShop[row.shopName]

                    if (existing != null) {
                        matchedCodes.add(existing.customerCode)
                    } else if (row.fullCustomer != null) {
                        newToInsert.add(row.fullCustomer)
                        byCode[row.fullCustomer.customerCode] = row.fullCustomer
                        matchedCodes.add(row.fullCustomer.customerCode)
                    } else {
                        unmatched++
                    }
                }

                if (newToInsert.isNotEmpty()) {
                    withContext(Dispatchers.IO) { customerDao.mergeImported(newToInsert) }
                }

                val distinctMatched = matchedCodes.distinct()
                if (distinctMatched.isEmpty()) {
                    showToast("未匹配到任何本地客户，请先导入完整客户库或检查表头")
                    return@launch
                }

                _selectedCodes.value = if (replaceExisting) {
                    distinctMatched
                } else {
                    (_selectedCodes.value + distinctMatched).distinct()
                }
                _routeOptimizedMode.value = true
                _manualRouteOrder.value = null

                val extra = buildString {
                    if (newToInsert.isNotEmpty()) append("（自动入库 ${newToInsert.size} 新户）")
                    if (unmatched > 0) append("，另有 $unmatched 条未匹配")
                }
                showToast("已批量添加 ${distinctMatched.size} 户到今日拜访计划$extra")
                onComplete(distinctMatched.size)
            } catch (e: Exception) {
                showToast("导入今日计划失败：${e.localizedMessage ?: "格式不支持"}")
            }
        }
    }

    /** 客户管理：删除单个或多个客户（同步清理本地照片文件） */
    fun deleteCustomers(codes: List<String>) {
        if (codes.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val linkedPhotos = photoDao.getByCustomerCodes(codes)
            linkedPhotos.forEach { photo ->
                runCatching { File(photo.filePath).delete() }
            }
            customerDao.deleteByCodes(codes)
            val codeSet = codes.toSet()
            _selectedCodes.value = _selectedCodes.value.filterNot { it in codeSet }
            _visitedCodes.value = _visitedCodes.value - codeSet
            _manualRouteOrder.value = _manualRouteOrder.value?.filterNot { it in codeSet }
            showToast("已删除 ${codes.size} 位客户及其关联照片")
        }
    }

    fun savePatchedPhone(code: String, phone: String) {
        viewModelScope.launch(Dispatchers.IO) {
            customerDao.updatePatchedPhone(code, phone.trim())
            showToast("真实手机号已本地保存，重导 Excel 不会覆盖")
        }
    }

    fun calibrateCustomerCoord(code: String) {
        val loc = _currentLocation.value
        viewModelScope.launch(Dispatchers.IO) {
            customerDao.updateCalibratedCoord(code, loc.lng, loc.lat)
            showToast("已用当前高德定位校准该门店坐标")
        }
    }

    fun savePhoto(customer: CustomerEntity, sourceUri: Uri, category: String, note: String) {
        viewModelScope.launch {
            try {
                val watermark = _watermarkEnabled.value
                val (absPath, relPath) = withContext(Dispatchers.IO) {
                    PhotoStorageManager.saveCustomerPhoto(
                        getApplication(), sourceUri, customer, category, watermark
                    )
                }
                withContext(Dispatchers.IO) {
                    photoDao.insert(
                        PhotoEntity(
                            customerCode = customer.customerCode,
                            category = category,
                            filePath = absPath,
                            relativePath = relPath,
                            note = note.trim(),
                            hasWatermark = watermark
                        )
                    )
                }
                showToast("已归档至 ${customer.displayName} / $category")
            } catch (e: Exception) {
                showToast("保存照片失败：${e.localizedMessage}")
            }
        }
    }

    fun recategorizePhoto(photo: PhotoEntity, customer: CustomerEntity, newCategory: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val (newAbs, newRel) = PhotoStorageManager.movePhotoCategory(
                getApplication(), photo.filePath, customer, newCategory
            )
            photoDao.updateCategoryAndPath(photo.id, newCategory, newAbs, newRel)
            showToast("已移动到「$newCategory」目录")
        }
    }

    fun deletePhoto(photo: PhotoEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            File(photo.filePath).delete()
            photoDao.deleteById(photo.id)
            showToast("照片已删除")
        }
    }

    fun exportPhotosZip(onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                PhotoStorageManager.exportAllPhotosToZip(getApplication())
            }
            if (uri != null) onReady(uri) else showToast("当前暂无可导出的照片")
        }
    }

    fun getOrderedRoute(state: UiState): List<CustomerEntity> {
        val map = state.customers.associateBy { it.customerCode }
        val selected = state.selectedCodes.mapNotNull { map[it] }
        state.manualRouteOrder?.let { manual ->
            val valid = manual.filter { it in state.selectedCodes }.mapNotNull { map[it] }
            val missing = selected.filter { c -> valid.none { it.customerCode == c.customerCode } }
            return valid + missing
        }
        return if (state.routeOptimizedMode) {
            RouteOptimizer.optimize(state.currentLocation, selected)
        } else {
            selected
        }
    }
}
