package hu.zsmessage.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream

/** Kiválasztott kép betöltése, négyzetre vágása és kicsinyítése (max. 512 px) JPEG-be. */
fun readSquarePhoto(context: Context, uri: Uri, maxSide: Int = 512): ByteArray? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxSide && bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
    val bmp = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val side = minOf(bmp.width, bmp.height)
    val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
    val scaled = if (side > maxSide) Bitmap.createScaledBitmap(square, maxSide, maxSide, true) else square
    ByteArrayOutputStream().use { out -> scaled.compress(Bitmap.CompressFormat.JPEG, 90, out); out.toByteArray() }
}.getOrNull()
