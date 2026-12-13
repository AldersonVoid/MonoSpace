package com.monospace.cloner.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.util.concurrent.ExecutorService

/**
 * Downsampled 44dp LRU bitmap cache decoded on a background ExecutorService
 * so GridView/ListView scrolling stays smooth on weak GPUs (e.g. PowerVR GE8320).
 */
class IconCache(
    context: Context,
    private val executor: ExecutorService
) {

    private val pm = context.applicationContext.packageManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val iconPx = (44f * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)

    private val cache = object : LruCache<String, Bitmap>(10 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun bindPackageIcon(imageView: ImageView, packageName: String) {
        imageView.tag = packageName
        cache.get(packageName)?.let {
            imageView.setImageBitmap(it)
            return
        }
        imageView.setImageDrawable(null)

        executor.execute {
            val drawable = runCatching { pm.getApplicationIcon(packageName) }.getOrNull() ?: return@execute
            val bmp = drawableToScaledBitmap(drawable, iconPx)
            cache.put(packageName, bmp)
            mainHandler.post {
                if (imageView.tag == packageName) {
                    imageView.setImageBitmap(bmp)
                }
            }
        }
    }

    private fun drawableToScaledBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            if (src.width <= sizePx && src.height <= sizePx) {
                return src
            }
            return Bitmap.createScaledBitmap(src, sizePx, sizePx, true)
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap
    }
}
