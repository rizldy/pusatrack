package com.pusacoffee.pusatrack

import android.os.Bundle
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.pusacoffee.pusatrack.databinding.ActivityMainBinding
import com.pusacoffee.pusatrack.utils.MotionHelper
import com.pusacoffee.pusatrack.utils.NotificationHelper

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    private val rootTabDestinations = setOf(
        R.id.homeFragment,
        R.id.inventoryFragment,
        R.id.cashierFragment,
        R.id.ordersFragment,
        R.id.historyFragment
    )

    private var lastBottomNavState: Boolean? = null
    private var isRootTabVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        NotificationHelper.ensureChannel(this)
        setupWindowInsets()
        setupNavigation()
        setupBottomNavigation()
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

            binding.navHostFragment.updatePadding(top = systemBars.top)
            binding.bottomNavWrapper.updatePadding(bottom = systemBars.bottom)

            val navBottomPadding = if (isRootTabVisible) {
                if (ime.bottom > 0) {
                    (ime.bottom - binding.bottomNavWrapper.height).coerceAtLeast(0)
                } else {
                    0
                }
            } else {
                maxOf(systemBars.bottom, ime.bottom)
            }
            binding.navHostFragment.updatePadding(bottom = navBottomPadding)
            insets
        }
    }

    private fun setupNavigation() {
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.navHostFragment) as NavHostFragment
        navController = navHostFragment.navController

        navController.addOnDestinationChangedListener { _, destination, _ ->
            val isRootTab = destination.id in rootTabDestinations
            isRootTabVisible = isRootTab
            setBottomNavVisibility(isRootTab)
            if (isRootTab) {
                updateSelectedTabUi(destination.id)
            }
            ViewCompat.requestApplyInsets(binding.main)
        }
    }

    private fun setBottomNavVisibility(show: Boolean) {
        val wrapper = binding.bottomNavWrapper
        if (lastBottomNavState == null) {
            lastBottomNavState = show
            wrapper.isVisible = show
            wrapper.alpha = if (show) 1f else 0f
            wrapper.translationY = 0f
            return
        }
        if (lastBottomNavState == show) return
        lastBottomNavState = show

        wrapper.animate().cancel()
        if (show) {
            wrapper.isVisible = true
            wrapper.alpha = 0f
            wrapper.translationY = 24f
            wrapper.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(160L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            wrapper.animate()
                .alpha(0f)
                .translationY(24f)
                .setDuration(140L)
                .setInterpolator(AccelerateInterpolator())
                .withEndAction {
                    if (!isRootTabVisible) {
                        wrapper.isVisible = false
                        wrapper.translationY = 0f
                        ViewCompat.requestApplyInsets(binding.main)
                    }
                }
                .start()
        }
    }

    fun setStatusBarSurfaceDark(isDark: Boolean) {
        val bgColor = ContextCompat.getColor(
            this,
            if (isDark) R.color.primary_forest else R.color.bg_canvas
        )
        binding.main.setBackgroundColor(bgColor)
        @Suppress("DEPRECATION")
        window.statusBarColor = bgColor
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars =
            !isDark
    }

    private fun setupBottomNavigation() {
        binding.tabHome.setOnClickListener { navigateToTab(R.id.homeFragment) }
        binding.tabInventory.setOnClickListener { navigateToTab(R.id.inventoryFragment) }
        binding.tabCashierFab.setOnClickListener { navigateToTab(R.id.cashierFragment) }
        binding.tabCashierLabelArea.setOnClickListener { navigateToTab(R.id.cashierFragment) }
        binding.tabOrders.setOnClickListener { navigateToTab(R.id.ordersFragment) }
        binding.tabHistory.setOnClickListener { navigateToTab(R.id.historyFragment) }

        MotionHelper.attachPressScale(binding.tabCashierFab, scaleDown = 0.94f)
    }

    fun navigateToTab(destinationId: Int) {
        if (navController.currentDestination?.id == destinationId) return

        val navOptions = NavOptions.Builder()
            .setEnterAnim(R.anim.nav_tab_enter)
            .setExitAnim(R.anim.nav_tab_exit)
            .setPopEnterAnim(R.anim.nav_tab_enter)
            .setPopExitAnim(R.anim.nav_tab_exit)
            .setLaunchSingleTop(true)
            .setRestoreState(true)
            .setPopUpTo(R.id.homeFragment, inclusive = false, saveState = true)
            .build()

        navController.navigate(destinationId, null, navOptions)
    }

    private fun updateSelectedTabUi(activeId: Int) {
        val activeColor = ContextCompat.getColor(this, R.color.primary_forest)
        val inactiveColor = ContextCompat.getColor(this, R.color.nav_inactive)

        val homeActive = activeId == R.id.homeFragment
        binding.ivTabHome.setColorFilter(if (homeActive) activeColor else inactiveColor)
        binding.tvTabHome.setTextColor(if (homeActive) activeColor else inactiveColor)
        animateTabIndicator(binding.indicatorTabHome, homeActive)

        val inventoryActive = activeId == R.id.inventoryFragment
        binding.ivTabInventory.setColorFilter(if (inventoryActive) activeColor else inactiveColor)
        binding.tvTabInventory.setTextColor(if (inventoryActive) activeColor else inactiveColor)
        animateTabIndicator(binding.indicatorTabInventory, inventoryActive)

        val cashierActive = activeId == R.id.cashierFragment
        binding.tvTabCashier.setTextColor(if (cashierActive) activeColor else inactiveColor)

        val ordersActive = activeId == R.id.ordersFragment
        binding.ivTabOrders.setColorFilter(if (ordersActive) activeColor else inactiveColor)
        binding.tvTabOrders.setTextColor(if (ordersActive) activeColor else inactiveColor)
        animateTabIndicator(binding.indicatorTabOrders, ordersActive)

        val historyActive = activeId == R.id.historyFragment
        binding.ivTabHistory.setColorFilter(if (historyActive) activeColor else inactiveColor)
        binding.tvTabHistory.setTextColor(if (historyActive) activeColor else inactiveColor)
        animateTabIndicator(binding.indicatorTabHistory, historyActive)
    }

    private fun animateTabIndicator(indicator: View, active: Boolean) {
        indicator.animate().cancel()
        if (active) {
            if (indicator.visibility != View.VISIBLE) {
                indicator.visibility = View.VISIBLE
                indicator.alpha = 0f
                indicator.scaleX = 0.72f
            }
            indicator.animate()
                .alpha(1f)
                .scaleX(1f)
                .setDuration(150L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            if (indicator.visibility == View.VISIBLE) {
                indicator.animate()
                    .alpha(0f)
                    .scaleX(0.72f)
                    .setDuration(110L)
                    .withEndAction { indicator.visibility = View.INVISIBLE }
                    .start()
            } else {
                indicator.visibility = View.INVISIBLE
            }
        }
    }
}
