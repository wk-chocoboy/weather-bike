package fr.bikeweather

import androidx.core.graphics.createBitmap
import android.content.Context
import android.graphics.*
import androidx.exifinterface.media.ExifInterface
import android.net.Uri

// Rééchantillonner avant de décoder, appliquer l’orientation sans copier les métadonnées.
internal fun storyPhoto(context: Context, uri: Uri): Bitmap {
    fun stream() = requireNotNull(context.contentResolver.openInputStream(uri))
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    stream().use { BitmapFactory.decodeStream(it,null,opts) }
    require(opts.outWidth > 0 && opts.outHeight > 0)
    val rotation = runCatching {
        stream().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1) }
    }.getOrDefault(1)
    val longest = maxOf(opts.outWidth,opts.outHeight)
    while (longest / opts.inSampleSize.coerceAtLeast(1) > 3072) {
        opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1)*2
    }
    opts.inJustDecodeBounds = false
    val src = requireNotNull(stream().use { BitmapFactory.decodeStream(it,null,opts) })
    val target = createBitmap(720,1280,Bitmap.Config.ARGB_8888)
    val c = Canvas(target)
    c.drawColor(Color.BLACK)
    c.translate(360f,640f)
    val sideways = rotation in 5..8
    val scale = if (sideways) maxOf(1280f/src.width,720f/src.height)
        else maxOf(720f/src.width,1280f/src.height)
    c.scale(scale,scale)
    if (rotation in listOf(2,4,5,7)) c.scale(-1f,1f)
    c.rotate(when (rotation) { 3,4 -> 180f; 5,6 -> 90f; 7,8 -> -90f; else -> 0f })
    c.drawBitmap(src,-src.width/2f,-src.height/2f,Paint(Paint.FILTER_BITMAP_FLAG))
    src.recycle()
    return target
}
