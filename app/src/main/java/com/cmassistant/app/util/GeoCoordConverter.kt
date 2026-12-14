package com.cmassistant.app.util

import com.cmassistant.app.data.CustomerEntity
import kotlin.math.*

data class GeoPoint(val lat: Double, val lng: Double)

/**
 * 坐标系转换（WGS-84 -> 高德 GCJ-02）与最短路径规划算法（最近邻 + 2-opt TSP 优化）。
 */
object GeoCoordConverter {
    private const val PI = 3.1415926535897932384626
    private const val A = 6378245.0
    private const val EE = 0.00669342162296594323

    fun wgs84ToGcj02(wgsLat: Double, wgsLng: Double): GeoPoint {
        if (outOfChina(wgsLat, wgsLng)) return GeoPoint(wgsLat, wgsLng)
        var dLat = transformLat(wgsLng - 105.0, wgsLat - 35.0)
        var dLng = transformLng(wgsLng - 105.0, wgsLat - 35.0)
        val radLat = wgsLat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * PI)
        dLng = (dLng * 180.0) / (A / sqrtMagic * cos(radLat) * PI)
        return GeoPoint(wgsLat + dLat, wgsLng + dLng)
    }

    private fun outOfChina(lat: Double, lng: Double): Boolean {
        return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271
    }

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLng(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }

    /** Haversine 球面距离（公里） */
    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return r * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    /** 农网/城网综合道路折算系数（1.28x 估算真实驾车里程） */
    fun estimatedRoadKm(from: GeoPoint, to: GeoPoint): Double {
        return haversineKm(from.lat, from.lng, to.lat, to.lng) * 1.28
    }
}

object RouteOptimizer {

    fun totalRouteKm(start: GeoPoint, ordered: List<CustomerEntity>): Double {
        var sum = 0.0
        var prev = start
        for (c in ordered) {
            val pt = GeoPoint(c.gcjLat, c.gcjLng)
            sum += GeoCoordConverter.estimatedRoadKm(prev, pt)
            prev = pt
        }
        return sum
    }

    /**
     * 固定起点（客户经理当前位置）的开放式最短路径优化：
     * 1) 最近邻贪心生成初始路径
     * 2) 2-opt 局部反转迭代消除交叉绕路
     */
    fun optimize(start: GeoPoint, targets: List<CustomerEntity>): List<CustomerEntity> {
        val valid = targets.filter { it.hasValidCoord }
        val invalid = targets.filterNot { it.hasValidCoord }
        if (valid.size <= 1) return valid + invalid

        val remaining = valid.toMutableList()
        val path = mutableListOf<CustomerEntity>()
        var current = start

        while (remaining.isNotEmpty()) {
            var bestIdx = 0
            var bestDist = Double.MAX_VALUE
            for (i in remaining.indices) {
                val d = GeoCoordConverter.estimatedRoadKm(current, GeoPoint(remaining[i].gcjLat, remaining[i].gcjLng))
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = i
                }
            }
            val next = remaining.removeAt(bestIdx)
            path.add(next)
            current = GeoPoint(next.gcjLat, next.gcjLng)
        }

        // 2-opt 优化
        var improved = true
        var iter = 0
        while (improved && iter < 50) {
            improved = false
            iter++
            for (i in 0 until path.size - 1) {
                for (j in i + 1 until path.size) {
                    val candidate = path.subList(0, i) +
                        path.subList(i, j + 1).reversed() +
                        path.subList(j + 1, path.size)
                    if (totalRouteKm(start, candidate) + 0.01 < totalRouteKm(start, path)) {
                        path.clear()
                        path.addAll(candidate)
                        improved = true
                    }
                }
            }
        }
        return path + invalid
    }
}
