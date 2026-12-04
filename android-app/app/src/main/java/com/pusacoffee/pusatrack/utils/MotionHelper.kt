package com.pusacoffee.pusatrack.utils

import android.annotation.SuppressLint
import android.app.Dialog
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.annotation.IdRes
import androidx.fragment.app.Fragment
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.transition.MaterialFadeThrough
import com.google.android.material.transition.MaterialSharedAxis
import com.pusacoffee.pusatrack.R

/**
 * Material 3 Motion, Haptic Feedback & Dialog animation helpers for PUSATRACK v8.1.
 *
 * Fragment transitions are driven natively by MaterialFadeThrough and MaterialSharedAxis
 * (respecting Android system animator duration scale), while NavOptions intentionally avoid
 * legacy XML enter/exit anims to prevent double-animation clashes.
 */
object MotionHelper {

    private val pressInterpolator = DecelerateInterpolator()

    fun applyDialogAnimation(dialog: Dialog?) {
        dialog?.window?.setWindowAnimations(R.style.PusaDialogAnimation)
    }

    fun pushNavOptions(
        @IdRes popUpToId: Int? = null,
        inclusive: Boolean = false
    ): NavOptions {
        val builder = NavOptions.Builder()
        if (popUpToId != null) {
            builder.setPopUpTo(popUpToId, inclusive)
        }
        return builder.build()
    }

    fun fadeNavOptions(
        @IdRes popUpToId: Int? = null,
        inclusive: Boolean = false,
        launchSingleTop: Boolean = false,
        restoreState: Boolean = false,
        saveState: Boolean = false
    ): NavOptions {
        val builder = NavOptions.Builder()
            .setLaunchSingleTop(launchSingleTop)
            .setRestoreState(restoreState)
        if (popUpToId != null) {
            builder.setPopUpTo(popUpToId, inclusive, saveState)
        }
        return builder.build()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachPressScale(view: View, scaleDown: Float = 0.97f) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(scaleDown)
                        .scaleY(scaleDown)
                        .setDuration(90L)
                        .setInterpolator(pressInterpolator)
                        .start()
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(110L)
                        .setInterpolator(pressInterpolator)
                        .start()
                }
            }
            false
        }
    }
}

/** Top-level tab & session swap transition (MaterialFadeThrough). */
fun Fragment.setupTabTransition() {
    enterTransition = MaterialFadeThrough().apply { duration = 220L }
    exitTransition = MaterialFadeThrough().apply { duration = 180L }
    reenterTransition = MaterialFadeThrough().apply { duration = 220L }
    returnTransition = MaterialFadeThrough().apply { duration = 180L }
}

/** Horizontal step-by-step & List -> Detail transition (MaterialSharedAxis.X). */
fun Fragment.setupAxisXTransition() {
    enterTransition = MaterialSharedAxis(MaterialSharedAxis.X, true).apply { duration = 260L }
    returnTransition = MaterialSharedAxis(MaterialSharedAxis.X, false).apply { duration = 220L }
    exitTransition = MaterialSharedAxis(MaterialSharedAxis.X, true).apply { duration = 220L }
    reenterTransition = MaterialSharedAxis(MaterialSharedAxis.X, false).apply { duration = 240L }
}

/** Vertical modal/form entry transition (MaterialSharedAxis.Y). */
fun Fragment.setupAxisYTransition() {
    enterTransition = MaterialSharedAxis(MaterialSharedAxis.Y, true).apply { duration = 260L }
    returnTransition = MaterialSharedAxis(MaterialSharedAxis.Y, false).apply { duration = 210L }
    exitTransition = MaterialSharedAxis(MaterialSharedAxis.Y, true).apply { duration = 210L }
    reenterTransition = MaterialSharedAxis(MaterialSharedAxis.Y, false).apply { duration = 240L }
}

/** Subtle permission-free tactile feedback on key interactive controls. */
fun View.performLightHaptic() {
    val performed = performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    if (!performed) {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }
}

/**
 * Applies Warm Boutique Coffee pull-to-refresh styling to SwipeRefreshLayout:
 * - Indicator colors: Deep Forest (#153D2C) & Warm Gold (#C89B54)
 * - Spinner background circle: Warm Alabaster Cream (#F9F8F4)
 * - Progress offset respects [topInsetPx] so spinner clears Edge-to-Edge status bar
 * - Triggers subtle haptic feedback when pull-to-refresh fires
 */
fun SwipeRefreshLayout.applyPusaTheme(
    topInsetPx: Int = 0,
    onRefresh: (() -> Unit)? = null
) {
    setColorSchemeResources(R.color.primary_forest, R.color.accent_warm_gold)
    setProgressBackgroundColorSchemeResource(R.color.bg_canvas)

    val density = resources.displayMetrics.density
    val startOffset = topInsetPx + (8f * density).toInt()
    val endOffset = topInsetPx + (64f * density).toInt()
    setProgressViewOffset(true, startOffset, endOffset)

    if (onRefresh != null) {
        setOnRefreshListener {
            performLightHaptic()
            onRefresh()
        }
    }
}

fun NavController.navigatePush(
    @IdRes destinationId: Int,
    args: Bundle? = null,
    @IdRes popUpToId: Int? = null,
    inclusive: Boolean = false
) {
    navigate(destinationId, args, MotionHelper.pushNavOptions(popUpToId, inclusive))
}

fun NavController.navigateFade(
    @IdRes destinationId: Int,
    args: Bundle? = null,
    @IdRes popUpToId: Int? = null,
    inclusive: Boolean = false
) {
    navigate(destinationId, args, MotionHelper.fadeNavOptions(popUpToId, inclusive))
}
