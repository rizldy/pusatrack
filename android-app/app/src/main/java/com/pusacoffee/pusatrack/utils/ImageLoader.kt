package com.pusacoffee.pusatrack.utils

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.View
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import coil.dispose
import coil.load
import com.pusacoffee.pusatrack.R
import java.io.File

/**
 * Safe, recycling-aware image loader backed by Coil.
 *
 * Resolution priority:
 * 1. User-captured or gallery local photo (`content://`, `file://`, or existing local file path)
 *    or remote server URL (`http://` / `https://`)
 * 2. Bundled local drawable resource name (`img_menu_*` / `img_ing_*`)
 * 3. Clean fallback (hides ImageView and reveals fallback icon/initials view)
 */
object ImageLoader {

    private val bundledDrawables: Map<String, Int> = mapOf(
        "img_menu_kopi_susu" to R.drawable.img_menu_kopi_susu,
        "img_menu_strawberry" to R.drawable.img_menu_strawberry,
        "img_ing_bubuk_strawberry" to R.drawable.img_ing_bubuk_strawberry,
        "img_ing_bubuk_kopi" to R.drawable.img_ing_bubuk_kopi,
        "img_ing_susu_uht" to R.drawable.img_ing_susu_uht,
        "img_ing_cup_plastik" to R.drawable.img_ing_cup_plastik
    )

    /**
     * Resolves an image identifier into a Coil-compatible data source (`Uri`, `File`, `String` URL,
     * or `@DrawableRes Int`), or `null` when unavailable.
     */
    @SuppressLint("DiscouragedApi")
    fun resolveSource(context: Context, rawPath: String?): Any? {
        val value = rawPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null

        // 1. Remote server URL (future hosting integration)
        if (value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true)
        ) {
            return value
        }

        // 2. Content or file URI (Camera / Gallery picker)
        if (value.startsWith("content://", ignoreCase = true) ||
            value.startsWith("file://", ignoreCase = true)
        ) {
            return Uri.parse(value)
        }

        // 3. Local app-storage file path
        if (value.contains("/") || value.contains("\\")) {
            val file = File(value)
            return if (file.exists() && file.length() > 0L) file else null
        }

        // 4. Bundled local drawable resource name
        val resName = value
            .removePrefix("drawable://")
            .substringBeforeLast('.')
        bundledDrawables[resName]?.let { return it }

        @DrawableRes
        val dynamicId = context.resources.getIdentifier(resName, "drawable", context.packageName)
        return dynamicId.takeIf { it != 0 }
    }

    /** Returns true if [rawPath] resolves to a valid loadable image source. */
    fun hasValidPhoto(context: Context, rawPath: String?): Boolean =
        resolveSource(context, rawPath) != null

    /**
     * Loads [rawPath] into [imageView] with `CENTER_CROP` scaling and automatic view recycling safety.
     * Shows [fallbackView] (and hides [imageView]) whenever no valid image exists or loading fails.
     *
     * @return `true` when a valid photo source is bound, `false` when fallback is shown.
     */
    fun loadPhoto(
        imageView: ImageView,
        rawPath: String?,
        fallbackView: View? = null,
        enableCrossfade: Boolean = false
    ): Boolean {
        val source = resolveSource(imageView.context, rawPath)
        if (source == null) {
            imageView.dispose()
            imageView.setImageDrawable(null)
            imageView.isVisible = false
            fallbackView?.isVisible = true
            return false
        }

        imageView.scaleType = ImageView.ScaleType.CENTER_CROP
        imageView.isVisible = true
        fallbackView?.isVisible = false
        imageView.load(source) {
            crossfade(enableCrossfade)
            listener(
                onError = { _, _ ->
                    imageView.setImageDrawable(null)
                    imageView.isVisible = false
                    fallbackView?.isVisible = true
                }
            )
        }
        return true
    }
}
