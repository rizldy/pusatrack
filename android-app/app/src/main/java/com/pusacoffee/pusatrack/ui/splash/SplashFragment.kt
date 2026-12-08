package com.pusacoffee.pusatrack.ui.splash

import android.animation.AnimatorSet
import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.transition.MaterialFadeThrough
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.databinding.FragmentSplashBinding
import com.pusacoffee.pusatrack.utils.navigateFade
import com.pusacoffee.pusatrack.utils.navigatePush
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SplashFragment : Fragment() {

    private var _binding: FragmentSplashBinding? = null
    private val binding get() = _binding!!

    private var splashAnimatorSet: AnimatorSet? = null
    private var navigationJob: Job? = null

    private val emphasizedDecelerate = PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        exitTransition = MaterialFadeThrough().apply { duration = EXIT_TRANSITION_MS }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSplashBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupEdgeToEdgeInsets()

        val animationsEnabled = isSystemAnimationEnabled()
        if (animationsEnabled) {
            playChoreographedEntrance()
        } else {
            showStaticFinalState()
        }

        scheduleNextDestination(
            delayMs = if (animationsEnabled) FULL_SPLASH_DURATION_MS else REDUCED_MOTION_DURATION_MS
        )
    }

    private fun setupEdgeToEdgeInsets() {
        val baseFooterBottom = binding.layoutSplashFooter.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.splashRoot) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.layoutSplashFooter.updatePadding(bottom = baseFooterBottom + systemBars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.splashRoot)
    }

    private fun isSystemAnimationEnabled(): Boolean {
        return try {
            val scale = Settings.Global.getFloat(
                requireContext().contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale > 0f
        } catch (_: Throwable) {
            true
        }
    }

    private fun showStaticFinalState() {
        binding.cardSplashLogo.apply {
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }
        binding.viewHaloRing.alpha = 0f
        binding.viewAccentDivider.apply {
            alpha = 1f
            scaleX = 1f
        }
        binding.tvSplashTitle.apply {
            alpha = 1f
            translationY = 0f
        }
        binding.tvSplashSubtitle.apply {
            alpha = 1f
            translationY = 0f
        }
        binding.layoutSplashFooter.apply {
            alpha = 1f
            translationY = 0f
        }
    }

    private fun playChoreographedEntrance() {
        val titleRisePx = dpToPx(16f)
        val subtitleRisePx = dpToPx(10f)

        // Initial GPU-only transform state
        binding.cardSplashLogo.apply {
            alpha = 0f
            scaleX = 0.82f
            scaleY = 0.82f
        }
        binding.viewHaloRing.apply {
            alpha = 0f
            scaleX = 0.92f
            scaleY = 0.92f
        }
        binding.viewAccentDivider.apply {
            alpha = 0f
            scaleX = 0f
        }
        binding.tvSplashTitle.apply {
            alpha = 0f
            translationY = titleRisePx
        }
        binding.tvSplashSubtitle.apply {
            alpha = 0f
            translationY = subtitleRisePx
        }
        binding.layoutSplashFooter.apply {
            alpha = 0f
            translationY = subtitleRisePx
        }

        // Stage 1 (100ms, 550ms): Circular PUSA logo scale 0.82 -> 1.0 + fade in
        val logoAnim = ObjectAnimator.ofPropertyValuesHolder(
            binding.cardSplashLogo,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.82f, 1.0f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.82f, 1.0f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f)
        ).apply {
            startDelay = 100L
            duration = 550L
            interpolator = emphasizedDecelerate
        }

        // Stage 2 (260ms, 700ms): Warm gold halo ring ripple 0.92 -> 1.38, alpha 0 -> 0.35 -> 0
        val haloAlphaKeyframes = PropertyValuesHolder.ofKeyframe(
            View.ALPHA,
            Keyframe.ofFloat(0f, 0f),
            Keyframe.ofFloat(0.35f, 0.35f),
            Keyframe.ofFloat(1f, 0f)
        )
        val haloAnim = ObjectAnimator.ofPropertyValuesHolder(
            binding.viewHaloRing,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.92f, 1.38f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.92f, 1.38f),
            haloAlphaKeyframes
        ).apply {
            startDelay = 260L
            duration = 700L
            interpolator = emphasizedDecelerate
        }

        // Stage 3 (420ms, 450ms): Gold divider extends 0 -> 1 & title rises 16dp -> 0dp
        val dividerAnim = ObjectAnimator.ofPropertyValuesHolder(
            binding.viewAccentDivider,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0f, 1f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f)
        ).apply {
            startDelay = 420L
            duration = 450L
            interpolator = emphasizedDecelerate
        }

        val titleAnim = ObjectAnimator.ofPropertyValuesHolder(
            binding.tvSplashTitle,
            PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, titleRisePx, 0f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f)
        ).apply {
            startDelay = 420L
            duration = 450L
            interpolator = emphasizedDecelerate
        }

        // Stage 4 (560ms, 420ms): Subtitle & branch footer fade in + rise 10dp -> 0dp
        val subtitleAnim = ObjectAnimator.ofPropertyValuesHolder(
            binding.tvSplashSubtitle,
            PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, subtitleRisePx, 0f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f)
        ).apply {
            startDelay = 560L
            duration = 420L
            interpolator = emphasizedDecelerate
        }

        val footerAnim = ObjectAnimator.ofPropertyValuesHolder(
            binding.layoutSplashFooter,
            PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, subtitleRisePx, 0f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f)
        ).apply {
            startDelay = 560L
            duration = 420L
            interpolator = emphasizedDecelerate
        }

        splashAnimatorSet?.cancel()
        splashAnimatorSet = AnimatorSet().apply {
            playTogether(logoAnim, haloAnim, dividerAnim, titleAnim, subtitleAnim, footerAnim)
            start()
        }
    }

    private fun scheduleNextDestination(delayMs: Long) {
        navigationJob?.cancel()
        navigationJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(delayMs)
            navigateNext()
        }
    }

    private fun navigateNext() {
        if (!isAdded || _binding == null) return
        val navController = findNavController()
        if (navController.currentDestination?.id != R.id.splashFragment) return

        val sessionManager = SessionManager(requireContext())
        if (sessionManager.isLoggedIn()) {
            val shouldOpenNotifications = sessionManager.consumePendingOpenNotifications()
            navController.navigateFade(
                destinationId = R.id.homeFragment,
                popUpToId = R.id.splashFragment,
                inclusive = true
            )
            if (shouldOpenNotifications && navController.currentDestination?.id == R.id.homeFragment) {
                navController.navigatePush(R.id.notificationsFragment)
            }
        } else {
            navController.navigateFade(
                destinationId = R.id.loginFragment,
                popUpToId = R.id.splashFragment,
                inclusive = true
            )
        }
    }

    private fun dpToPx(dp: Float): Float = dp * resources.displayMetrics.density

    override fun onDestroyView() {
        navigationJob?.cancel()
        navigationJob = null
        splashAnimatorSet?.cancel()
        splashAnimatorSet = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val EXIT_TRANSITION_MS = 260L
        private const val FULL_SPLASH_DURATION_MS = 1550L
        private const val REDUCED_MOTION_DURATION_MS = 300L
    }
}
