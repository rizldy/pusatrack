package com.pusacoffee.pusatrack.utils

import android.content.Context
import android.os.SystemClock
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import com.pusacoffee.pusatrack.R

/**
 * Prevents accidental rapid double-taps / double-submits on critical action buttons.
 * Uses [SystemClock.elapsedRealtime] so monotonic clock jumps cannot break debouncing.
 */
fun View.setOnSafeClickListener(
    debounceMs: Long = 600L,
    action: (View) -> Unit
) {
    var lastClickElapsed = 0L
    setOnClickListener { clickedView ->
        val now = SystemClock.elapsedRealtime()
        if (now - lastClickElapsed >= debounceMs) {
            lastClickElapsed = now
            action(clickedView)
        }
    }
}

/**
 * Safely hides the soft keyboard from the Fragment's active focus or root view.
 */
fun Fragment.hideKeyboard() {
    val ctx = context ?: return
    val targetView = activity?.currentFocus ?: view ?: return
    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    imm?.hideSoftInputFromWindow(targetView.windowToken, 0)
    targetView.clearFocus()
}

/**
 * Applies the local Plus Jakarta Sans typeface to dynamically created TextViews,
 * optionally enabling tabular figures (`tnum`) for aligned currency, stock, and code columns.
 */
fun TextView.applyPusaFont(
    @FontRes fontRes: Int = R.font.plus_jakarta_sans,
    tabularNumbers: Boolean = false
) {
    typeface = ResourcesCompat.getFont(context, fontRes)
    if (tabularNumbers) {
        fontFeatureSettings = "tnum"
    }
}
