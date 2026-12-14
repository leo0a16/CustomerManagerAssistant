package com.cmassistant.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.cmassistant.app.data.CustomerEntity

/**
 * 唤起手机本地高德地图 App 开始驾车导航。
 * dev=0 表示传入的经纬度已是高德坐标系（GCJ-02），无需二次偏移。
 */
object AmapNavigator {

    fun navigateTo(context: Context, customer: CustomerEntity) {
        if (!customer.hasValidCoord) {
            Toast.makeText(context, "该客户缺少有效经纬度，请先校准坐标", Toast.LENGTH_SHORT).show()
            return
        }
        val poiName = Uri.encode(customer.shopName)
        val amapUri = Uri.parse(
            "androidamap://navi?sourceApplication=客户经理助手" +
                "&poiname=$poiName" +
                "&lat=${customer.gcjLat}&lon=${customer.gcjLng}&dev=0&style=2"
        )
        val intent = Intent(Intent.ACTION_VIEW, amapUri).apply {
            setPackage("com.autonavi.minimap")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // 未安装高德 App 时降级打开高德网页版导航
            val webUri = Uri.parse(
                "https://uri.amap.com/navigation?to=${customer.gcjLng},${customer.gcjLat},$poiName&mode=car&callnative=1"
            )
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                Toast.makeText(context, "未检测到高德地图或浏览器", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
