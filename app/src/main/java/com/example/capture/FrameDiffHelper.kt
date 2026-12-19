package com.example.capture

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Lightweight 9x8 horizontal-gradient perceptual hash (dHash) used to skip
 * duplicate Gemini Vision requests when the blocks on screen haven't changed.
 */
object FrameDiffHelper {

    fun computeDHash(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bitIndex = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val leftLum = luminance(scaled.getPixel(x, y))
                val rightLum = luminance(scaled.getPixel(x + 1, y))
                if (leftLum > rightLum) {
                    hash = hash or (1L shl bitIndex)
                }
                bitIndex++
            }
        }
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun isSignificantlyDifferent(previousHash: Long?, newHash: Long, thresholdBits: Int = 5): Boolean {
        if (previousHash == null) return true
        return hammingDistance(previousHash, newHash) >= thresholdBits
    }

    private fun luminance(pixel: Int): Int {
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        return (r * 299 + g * 587 + b * 114) / 1000
    }
}
