package com.cmassistant.app.util

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.content.FileProvider
import com.cmassistant.app.data.CustomerEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 客户专属照片归档引擎：
 * 目录规范：filesDir/CustomerPhotos/<门头名>_<客户编码>/<分类>/<yyyyMMdd_HHmmss>.jpg
 * 支持自动叠加业务水印（店名 + 许可证号 + 分类 + 拍摄时间 + 地址）以及一键打包 ZIP 分享。
 */
object PhotoStorageManager {

    private fun sanitize(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|\s]+"""), "_").take(32)

    fun rootPhotoDir(context: Context): File =
        File(context.filesDir, "CustomerPhotos").apply { if (!exists()) mkdirs() }

    fun createTempCameraUri(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "camera").apply { if (!exists()) mkdirs() }
        val tempFile = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
        return tempFile to uri
    }

    /**
     * 将拍摄或相册选中的图片压缩、可选打业务水印，并保存到规范目录。
     * 返回 Pair(绝对路径, 相对归档路径)。
     */
    fun saveCustomerPhoto(
        context: Context,
        sourceUri: Uri,
        customer: CustomerEntity,
        category: String,
        addWatermark: Boolean
    ): Pair<String, String> {
        val customerFolder = "${sanitize(customer.shopName)}_${sanitize(customer.licenseNo)}"
        val catFolder = sanitize(category)
        val targetDir = File(File(rootPhotoDir(context), customerFolder), catFolder).apply {
            if (!exists()) mkdirs()
        }
        val tsName = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
        val targetFile = File(targetDir, "$tsName.jpg")

        val decoded = decodeSampledBitmap(context, sourceUri, 1600)
            ?: throw IllegalStateException("无法读取图片文件")

        val finalBitmap = if (addWatermark) {
            drawBusinessWatermark(decoded, customer, category)
        } else {
            decoded
        }

        FileOutputStream(targetFile).use { out ->
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        if (finalBitmap !== decoded) decoded.recycle()
        finalBitmap.recycle()

        val relPath = "$customerFolder/$catFolder/$tsName.jpg"
        return targetFile.absolutePath to relPath
    }

    fun movePhotoCategory(
        context: Context,
        oldFilePath: String,
        customer: CustomerEntity,
        newCategory: String
    ): Pair<String, String> {
        val oldFile = File(oldFilePath)
        val customerFolder = "${sanitize(customer.shopName)}_${sanitize(customer.licenseNo)}"
        val catFolder = sanitize(newCategory)
        val targetDir = File(File(rootPhotoDir(context), customerFolder), catFolder).apply {
            if (!exists()) mkdirs()
        }
        val newFile = File(targetDir, oldFile.name)
        if (oldFile.exists() && oldFile.absolutePath != newFile.absolutePath) {
            oldFile.copyTo(newFile, overwrite = true)
            oldFile.delete()
        }
        return newFile.absolutePath to "$customerFolder/$catFolder/${newFile.name}"
    }

    /** 一键将所有归档照片按“客户/分类”目录树打包为 ZIP 并返回可分享 Uri */
    fun exportAllPhotosToZip(context: Context): Uri? {
        val root = rootPhotoDir(context)
        val files = root.walkTopDown().filter { it.isFile }.toList()
        if (files.isEmpty()) return null

        val exportDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA).format(Date())
        val zipFile = File(exportDir, "客户照片归档_$ts.zip")

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            files.forEach { file ->
                val rel = file.relativeTo(root).path
                zos.putNextEntry(ZipEntry(rel))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zipFile)
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val realOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, realOpts)
        }
    }

    private fun drawBusinessWatermark(src: Bitmap, customer: CustomerEntity, category: String): Bitmap {
        val mutable = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val w = mutable.width.toFloat()
        val h = mutable.height.toFloat()

        val barHeight = (h * 0.14f).coerceIn(96f, 220f)
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, h - barHeight, 0f, h,
                Color.argb(30, 15, 23, 42),
                Color.argb(215, 15, 23, 42),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, h - barHeight, w, h, bgPaint)

        val textSizeMain = (w * 0.032f).coerceIn(26f, 44f)
        val textSizeSub = textSizeMain * 0.78f
        val pad = w * 0.03f

        val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = textSizeMain
            typeface = Typeface.DEFAULT_BOLD
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 226, 232, 240)
            textSize = textSizeSub
        }

        val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date())
        val line1 = "${customer.shopName}（${customer.licenseNo}）· $category"
        val line2 = "$timeStr  ${customer.address}"

        canvas.drawText(line1, pad, h - barHeight * 0.48f, mainPaint)
        canvas.drawText(line2, pad, h - barHeight * 0.16f, subPaint)
        return mutable
    }
}
