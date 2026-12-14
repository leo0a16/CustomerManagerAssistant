package com.cmassistant.app.util

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.cmassistant.app.data.CustomerEntity
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStreamReader
import java.util.zip.ZipInputStream

/**
 * 轻量级纯 Kotlin Excel (.xlsx) & CSV 导入器（零第三方庞大依赖，避免 Android POI 崩溃）。
 * 直接识别《客户信息模板.xlsx》中的 44 个标准字段并自动将 WGS-84 经纬度转为高德 GCJ-02。
 */
object ExcelImporter {

    fun parseFromUri(context: Context, uri: Uri, fileNameHint: String = ""): List<CustomerEntity> {
        val lower = (fileNameHint.ifBlank { uri.lastPathSegment ?: "" }).lowercase()
        return if (lower.endsWith(".csv") || lower.endsWith(".txt")) {
            parseCsv(context, uri)
        } else {
            parseXlsx(context, uri)
        }
    }

    private fun parseCsv(context: Context, uri: Uri): List<CustomerEntity> {
        val rows = mutableListOf<List<String>>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).useLines { lines ->
                lines.forEach { line ->
                    if (line.isNotBlank()) {
                        rows.add(line.split(",").map { it.trim().trim('"') })
                    }
                }
            }
        }
        return mapRowsToCustomers(rows)
    }

    private fun parseXlsx(context: Context, uri: Uri): List<CustomerEntity> {
        var sharedStringsXml: ByteArray? = null
        var sheet1Xml: ByteArray? = null

        context.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(raw).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    when (entry.name) {
                        "xl/sharedStrings.xml" -> sharedStringsXml = zis.readBytes()
                        "xl/worksheets/sheet1.xml" -> sheet1Xml = zis.readBytes()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        val sharedStrings = sharedStringsXml?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetBytes = sheet1Xml ?: return emptyList()
        val rows = parseSheetRows(sheetBytes, sharedStrings)
        return mapRowsToCustomers(rows)
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        var inSi = false
        val sb = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        sb.clear()
                    } else if (inSi && parser.name == "t") {
                        sb.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        inSi = false
                        result.add(sb.toString())
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseSheetRows(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        var event = parser.eventType
        var currentRow = mutableMapOf<Int, String>()
        var cellType = ""
        var cellColIdx = 0

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableMapOf()
                        "c" -> {
                            val ref = parser.getAttributeValue(null, "r") ?: ""
                            cellColIdx = colRefToIndex(ref)
                            cellType = parser.getAttributeValue(null, "t") ?: ""
                        }
                        "v" -> {
                            val rawVal = parser.nextText()
                            val value = if (cellType == "s") {
                                rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: ""
                            } else {
                                rawVal
                            }
                            currentRow[cellColIdx] = value.trim()
                        }
                        "t" -> {
                            if (cellType == "inlineStr") {
                                currentRow[cellColIdx] = parser.nextText().trim()
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "row" && currentRow.isNotEmpty()) {
                        val maxCol = currentRow.keys.maxOrNull() ?: 0
                        val rowList = (0..maxCol).map { currentRow[it].orEmpty() }
                        if (rowList.any { it.isNotBlank() }) {
                            rows.add(rowList)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun colRefToIndex(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                idx = idx * 26 + (ch - 'A' + 1)
            } else {
                break
            }
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun mapRowsToCustomers(rows: List<List<String>>): List<CustomerEntity> {
        if (rows.size < 2) return emptyList()
        val header = rows.first().map { it.trim() }

        fun findCol(vararg keywords: String): Int {
            for (kw in keywords) {
                val exact = header.indexOfFirst { it == kw }
                if (exact >= 0) return exact
            }
            for (kw in keywords) {
                val partial = header.indexOfFirst { it.contains(kw) }
                if (partial >= 0) return partial
            }
            return -1
        }

        val idxCode = findCol("客户编码", "零售许可证号")
        val idxLic = findCol("零售许可证号", "客户编码")
        val idxCompany = findCol("企业（字号）名称", "企业名称")
        val idxShop = findCol("店铺门头名称", "门头名称", "企业（字号）名称")
        val idxOwner = findCol("实际经营者姓名", "负责人(经营者)姓名", "负责人")
        val idxPhone = findCol("实际经营者联系电话", "负责人(经营者)联系电话", "订货电话")
        val idxAddr = findCol("经营场所", "地址")
        val idxTierCode = findCol("卷烟客户档位编码")
        val idxTier = findCol("卷烟客户档位", "档位")
        val idxTerminal = findCol("现代终端细分", "终端")
        val idxMarket = findCol("市场类型")
        val idxBiz = findCol("业态类型")
        val idxRoute = findCol("营销线路", "送货线路")
        val idxBatch = findCol("订货批次")
        val idxCreditLv = findCol("信用等级")
        val idxCreditScore = findCol("信用分")
        val idxStatus = findCol("零售许可证状态")
        val idxInactive = findCol("是否长期不要货")
        val idxLng = findCol("GIS经度", "经度")
        val idxLat = findCol("GIS纬度", "纬度")

        fun List<String>.col(i: Int): String = if (i in indices) this[i].trim() else ""

        return rows.drop(1).mapNotNull { r ->
            val code = r.col(idxCode).ifBlank { r.col(idxLic) }
            val shop = r.col(idxShop).ifBlank { r.col(idxCompany) }
            if (code.isBlank() && shop.isBlank()) return@mapNotNull null

            val wgsLng = r.col(idxLng).toDoubleOrNull() ?: 0.0
            val wgsLat = r.col(idxLat).toDoubleOrNull() ?: 0.0
            val gcj = if (wgsLat != 0.0 && wgsLng != 0.0) {
                GeoCoordConverter.wgs84ToGcj02(wgsLat, wgsLng)
            } else {
                GeoPoint(0.0, 0.0)
            }

            CustomerEntity(
                customerCode = code.ifBlank { "AUTO_${shop.hashCode()}" },
                licenseNo = r.col(idxLic).ifBlank { code },
                companyName = r.col(idxCompany).ifBlank { shop },
                shopName = shop.ifBlank { code },
                ownerName = r.col(idxOwner),
                maskedPhone = r.col(idxPhone),
                address = r.col(idxAddr),
                tierCode = r.col(idxTierCode),
                tierName = r.col(idxTier),
                terminalType = r.col(idxTerminal).ifBlank { "普通终端" },
                marketType = r.col(idxMarket).ifBlank { "农网" },
                businessType = r.col(idxBiz),
                routeLine = r.col(idxRoute),
                orderBatch = r.col(idxBatch),
                creditLevel = r.col(idxCreditLv),
                creditScore = r.col(idxCreditScore),
                licenseStatus = r.col(idxStatus).ifBlank { "有效" },
                longTermInactive = r.col(idxInactive) == "是",
                wgsLng = wgsLng,
                wgsLat = wgsLat,
                gcjLng = gcj.lng,
                gcjLat = gcj.lat
            )
        }
    }
}
