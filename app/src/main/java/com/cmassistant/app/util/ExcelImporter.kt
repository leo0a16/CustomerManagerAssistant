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
 * 轻量级纯 Kotlin Excel (.xlsx) & CSV 导入器：
 * 1) parseFromUri：完整导入/更新客户档案表（支持 44 列模板）。
 * 2) parseVisitPlanFromUri：批量导入今日拜访计划（支持完整客户表，也支持仅含客户编码/许可证号/企业字号名称的精简名单表）。
 */
data class VisitPlanImportRow(
    val customerCode: String,
    val licenseNo: String,
    val companyName: String,
    val shopName: String,
    val fullCustomer: CustomerEntity?
)

object ExcelImporter {

    fun parseFromUri(context: Context, uri: Uri, fileNameHint: String = ""): List<CustomerEntity> {
        val rows = readRawRows(context, uri, fileNameHint)
        return mapRowsToCustomers(rows)
    }

    fun parseVisitPlanFromUri(context: Context, uri: Uri, fileNameHint: String = ""): List<VisitPlanImportRow> {
        val rows = readRawRows(context, uri, fileNameHint)
        if (rows.isEmpty()) return emptyList()

        // 兼容无表头的单列名单（直接每行写许可证号或企业字号名称）
        val firstRow = rows.first().map { it.trim() }
        val looksLikeHeader = firstRow.any { h ->
            h.contains("编码") || h.contains("许可") || h.contains("企业") ||
                h.contains("字号") || h.contains("门头") || h.contains("客户") || h.contains("名称")
        }

        if (!looksLikeHeader) {
            return rows.mapNotNull { r ->
                val v = r.firstOrNull()?.trim().orEmpty()
                if (v.isBlank()) null
                else VisitPlanImportRow(
                    customerCode = v,
                    licenseNo = v,
                    companyName = v,
                    shopName = v,
                    fullCustomer = null
                )
            }
        }

        val fullMap = mapRowsToCustomers(rows).associateBy { it.customerCode }
        val header = firstRow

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

        val idxCode = findCol("客户编码", "零售许可证号", "许可证号")
        val idxLic = findCol("零售许可证号", "许可证号", "客户编码")
        val idxCompany = findCol("企业（字号）名称", "企业(字号)名称", "企业名称", "字号名称", "客户名称")
        val idxShop = findCol("店铺门头名称", "门头名称")

        fun List<String>.col(i: Int): String = if (i in indices) this[i].trim() else ""

        return rows.drop(1).mapNotNull { r ->
            val code = r.col(idxCode).ifBlank { r.col(idxLic) }
            val lic = r.col(idxLic).ifBlank { code }
            val company = r.col(idxCompany)
            val shop = r.col(idxShop)
            if (code.isBlank() && company.isBlank() && shop.isBlank()) return@mapNotNull null

            val candidate = fullMap[code]
            val validFull = candidate?.takeIf { it.hasValidCoord || it.address.isNotBlank() }

            VisitPlanImportRow(
                customerCode = code,
                licenseNo = lic,
                companyName = company,
                shopName = shop,
                fullCustomer = validFull
            )
        }
    }

    private fun readRawRows(context: Context, uri: Uri, fileNameHint: String): List<List<String>> {
        val lower = (fileNameHint.ifBlank { uri.lastPathSegment ?: "" }).lowercase()
        return if (lower.endsWith(".csv") || lower.endsWith(".txt")) {
            readCsvRows(context, uri)
        } else {
            val xlsx = readXlsxRows(context, uri)
            if (xlsx.isNotEmpty()) xlsx else readCsvRows(context, uri)
        }
    }

    private fun readCsvRows(context: Context, uri: Uri): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).useLines { lines ->
                lines.forEach { line ->
                    val cleaned = line.removePrefix("﻿")
                    if (cleaned.isNotBlank()) {
                        rows.add(cleaned.split(",").map { it.trim().trim('"') })
                    }
                }
            }
        }
        return rows
    }

    private fun readXlsxRows(context: Context, uri: Uri): List<List<String>> {
        var sharedStringsXml: ByteArray? = null
        var sheet1Xml: ByteArray? = null

        try {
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
        } catch (_: Exception) {
            return emptyList()
        }

        val sharedStrings = sharedStringsXml?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetBytes = sheet1Xml ?: return emptyList()
        return parseSheetRows(sheetBytes, sharedStrings)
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
        val idxCompany = findCol("企业（字号）名称", "企业(字号)名称", "企业名称", "字号名称")
        val idxShop = findCol("店铺门头名称", "门头名称")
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
            val company = r.col(idxCompany)
            val shop = r.col(idxShop)
            if (code.isBlank() && company.isBlank() && shop.isBlank()) return@mapNotNull null

            val wgsLng = r.col(idxLng).toDoubleOrNull() ?: 0.0
            val wgsLat = r.col(idxLat).toDoubleOrNull() ?: 0.0
            val gcj = if (wgsLat != 0.0 && wgsLng != 0.0) {
                GeoCoordConverter.wgs84ToGcj02(wgsLat, wgsLng)
            } else {
                GeoPoint(0.0, 0.0)
            }

            val finalCompany = company.ifBlank { shop.ifBlank { code } }
            val finalShop = shop.ifBlank { finalCompany }

            CustomerEntity(
                customerCode = code.ifBlank { "AUTO_${finalCompany.hashCode()}" },
                licenseNo = r.col(idxLic).ifBlank { code },
                companyName = finalCompany,
                shopName = finalShop,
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
