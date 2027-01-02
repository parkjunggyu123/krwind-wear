package com.krwind.wear.phone

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build

/** 고른 사진을 바로 세우고 긴 쪽이 max 를 넘지 않게 줄인다 */
object Photos {
    fun small(cr: ContentResolver, uri: Uri, max: Int): Bitmap {
        val b = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetSampleSize(sample(info.size.width, info.size.height, max))
        } else old(cr, uri, max)
        val k = max.toFloat() / maxOf(b.width, b.height)
        return if (k >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
    }

    /** 공지 그림: 길쭉한 안내 그림도 글자가 읽히게 너비를 기준으로 줄인다 */
    fun wide(cr: ContentResolver, uri: Uri, maxW: Int, maxH: Int): Bitmap {
        val b = small(cr, uri, maxH)
        val k = minOf(maxW.toFloat() / b.width, maxH.toFloat() / b.height)
        return if (k >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
    }

    /** 큰 사진을 통째로 메모리에 올리지 않도록 처음부터 줄여 읽는다 */
    fun sample(w: Int, h: Int, max: Int): Int {
        var s = 1
        while (maxOf(w, h) / (s * 2) >= max) s *= 2
        return s
    }

    /** 안드로이드 8 */
    private fun old(cr: ContentResolver, uri: Uri, max: Int): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        val b = cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight, max) })!! }
        val turn = when (cr.openInputStream(uri)!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }) {
            3 -> 180f
            6 -> 90f
            8 -> 270f
            else -> return b
        }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(turn) }, true)
    }
}
