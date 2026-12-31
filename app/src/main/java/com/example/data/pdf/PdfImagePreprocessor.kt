package com.example.data.pdf

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale

data class ImageQualityMetrics(
    val width: Int,
    val height: Int,
    val averageLuminance: Float,
    val contrastStdDev: Float,
    val otsuThreshold: Int,
    val estimatedSkewDegrees: Float,
    val isLowResolution: Boolean
)

/**
 * Local bitmap preprocessing pipeline for scanned Bengali PDF pages:
 * grayscale conversion, contrast analysis, Otsu adaptive thresholding, and low-resolution detection.
 */
object PdfImagePreprocessor {

    fun analyzeAndPreprocess(source: Bitmap, maxDimension: Int = 1280): Pair<Bitmap, ImageQualityMetrics> {
        val scaled = scaleBounded(source, maxDimension)
        val width = scaled.width
        val height = scaled.height
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)

        val histogram = IntArray(256)
        var sumLum = 0.0
        val luminances = IntArray(pixels.size)

        for (i in pixels.indices) {
            val p = pixels[i]
            val lum = ((Color.red(p) * 299) + (Color.green(p) * 587) + (Color.blue(p) * 114)) / 1000
            luminances[i] = lum
            histogram[lum]++
            sumLum += lum
        }

        val meanLum = (sumLum / pixels.size.coerceAtLeast(1)).toFloat()
        var varianceSum = 0.0
        for (lum in luminances) {
            val diff = lum - meanLum
            varianceSum += diff * diff
        }
        val stdDev = kotlin.math.sqrt(varianceSum / pixels.size.coerceAtLeast(1)).toFloat()
        val threshold = computeOtsuThreshold(histogram, pixels.size)

        // Create clean binarized preview bitmap for OCR readability
        val outPixels = IntArray(pixels.size)
        for (i in luminances.indices) {
            val v = if (luminances[i] >= threshold) 255 else 0
            outPixels[i] = Color.rgb(v, v, v)
        }
        val processed = createBitmap(width, height)
        processed.setPixels(outPixels, 0, width, 0, 0, width, height)

        val metrics = ImageQualityMetrics(
            width = source.width,
            height = source.height,
            averageLuminance = meanLum,
            contrastStdDev = stdDev,
            otsuThreshold = threshold,
            estimatedSkewDegrees = estimateSimpleSkew(outPixels, width, height),
            isLowResolution = source.width < 600 || source.height < 800
        )
        return processed to metrics
    }

    private fun scaleBounded(src: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(src.width, src.height)
        if (largest <= maxDim) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return src.scale(w, h)
    }

    private fun computeOtsuThreshold(histogram: IntArray, totalPixels: Int): Int {
        if (totalPixels <= 0) return 128
        var sum = 0.0
        for (t in 0..255) sum += t * histogram[t]
        var sumB = 0.0
        var wB = 0
        var maxVar = -1.0
        var threshold = 128
        for (t in 0..255) {
            wB += histogram[t]
            if (wB == 0) continue
            val wF = totalPixels - wB
            if (wF == 0) break
            sumB += t * histogram[t]
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (between > maxVar) {
                maxVar = between
                threshold = t
            }
        }
        return threshold
    }

    private fun estimateSimpleSkew(bwPixels: IntArray, width: Int, height: Int): Float {
        // Lightweight row-density gradient check around center band
        if (width < 40 || height < 40) return 0f
        var topCenter = 0
        var bottomCenter = 0
        val sampleCols = width / 2
        for (y in height / 4 until height / 2) {
            if (Color.red(bwPixels[y * width + sampleCols]) == 0) topCenter++
        }
        for (y in height / 2 until (height * 3) / 4) {
            if (Color.red(bwPixels[y * width + sampleCols]) == 0) bottomCenter++
        }
        return ((bottomCenter - topCenter).coerceIn(-10, 10)) * 0.25f
    }
}
