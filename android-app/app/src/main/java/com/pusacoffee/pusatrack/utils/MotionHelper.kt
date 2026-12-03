package com.pusacoffee.pusatrack.utils

import android.annotation.SuppressLint
import android.app.Dialog
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.annotation.IdRes
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import com.pusacoffee.pusatrack.R

/**
 * GPU-friendly motion & transition helpers for PUSATRACK Design System v8.
 * Uses only alpha, translation, and scale properties to keep frame pacing smooth.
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
            .setEnterAnim(R.anim.nav_push_enter)
            .setExitAnim(R.anim.nav_push_exit)
            .setPopEnterAnim(R.anim.nav_pop_enter)
            .setPopExitAnim(R.anim.nav_pop_exit)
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
            .setEnterAnim(R.anim.nav_tab_enter)
            .setExitAnim(R.anim.nav_tab_exit)
            .setPopEnterAnim(R.anim.nav_tab_enter)
            .setPopExitAnim(R.anim.nav_tab_exit)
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
