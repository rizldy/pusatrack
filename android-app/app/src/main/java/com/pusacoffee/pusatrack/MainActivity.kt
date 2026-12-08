package com.pusacoffee.pusatrack

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.databinding.ActivityMainBinding
import com.pusacoffee.pusatrack.utils.MotionHelper
import com.pusacoffee.pusatrack.utils.NotificationHelper
import com.pusacoffee.pusatrack.utils.performLightHaptic

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private lateinit var sessionManager: SessionManager

    private enum class CanvasTheme { NONE, WAVE, BOTANICAL }

    private val fastOutSlowIn = FastOutSlowInInterpolator()

    private val rootTabDestinations = setOf(
        R.id.homeFragment,
        R.id.inventoryFragment,
        R.id.cashierFragment,
        R.id.ordersFragment,
        R.id.historyFragment
    )

    // Public destinations allowed without an active in-memory session
    private val publicAuthDestinations = setOf(
        R.id.splashFragment,
        R.id.loginFragment
    )

    // Screens with dark forest top areas needing light (white) status bar icons
    private val darkStatusBarDestinations = setOf(
        R.id.splashFragment,
        R.id.loginFragment,
        R.id.accountDetailFragment
    )

    // Screens with dark forest bottom areas needing light (white) navigation gesture bar
    private val darkNavigationBarDestinations = setOf(
        R.id.splashFragment
    )

    // Screens whose own top visual extends full-bleed behind the status bar (they pad their own header)
    private val fullBleedTopDestinations = setOf(
        R.id.splashFragment,
        R.id.loginFragment,
        R.id.accountDetailFragment
    )

    // Screens whose own bottom sheet extends full-bleed behind the gesture bar (they pad their own footer & IME)
    private val fullBleedBottomDestinations = setOf(
        R.id.splashFragment,
        R.id.loginFragment
    )

    // Wave canvas group: Dashboard, Kasir, Riwayat, Notifikasi, Keuangan, Pengeluaran & Laporan
    private val waveDestinations = setOf(
        R.id.homeFragment,
        R.id.cashierFragment,
        R.id.paymentFragment,
        R.id.transactionSuccessFragment,
        R.id.historyFragment,
        R.id.transactionDetailFragment,
        R.id.notificationsFragment,
        R.id.financeFragment,
        R.id.expensesFragment,
        R.id.reportsFragment
    )

    // Botanical canvas group: Inventori, Cek Fisik, Pesanan Stok, Produk & Resep, Manajemen Akun
    private val botanicalDestinations = setOf(
        R.id.inventoryFragment,
        R.id.ingredientDetailFragment,
        R.id.addStockFragment,
        R.id.addIngredientFragment,
        R.id.editIngredientFragment,
        R.id.stockCheckFragment,
        R.id.ordersFragment,
        R.id.receiveOrderFragment,
        R.id.createOrderFragment,
        R.id.orderCreatedFragment,
        R.id.whatsAppOrderFragment,
        R.id.productsFragment,
        R.id.productDetailFragment,
        R.id.editRecipeFragment,
        R.id.addProductFragment,
        R.id.accountsFragment,
        R.id.accountDetailFragment,
        R.id.editAccountFragment,
        R.id.addAccountFragment,
        R.id.resetPasswordFragment
    )

    private var currentDestinationId: Int = R.id.splashFragment
    private var currentCanvasTheme: CanvasTheme? = null
    private var lastBottomNavState: Boolean? = null
    private var isRootTabVisible = false
    private var isRedirectingToLogin = false
    private var lastBackPressedAt: Long = 0L
    private var exitToast: Toast? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // True Edge-to-Edge: draw backgrounds full-bleed behind status bar & gesture navigation bar
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)
        NotificationHelper.ensureChannel(this)
        setupWindowInsets()
        setupNavigation()
        setupBottomNavigation()
        setupBackNavigation()
    }

    override fun onResume() {
        super.onResume()
        ensureAuthenticatedOrRedirect(navController.currentDestination?.id)
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

            // Background layers (ivBgWave, ivBgBotanical) stay unpadded full-bleed behind system bars.
            // Content container (navHostFragment) receives top inset except on full-bleed dark-header screens
            // that apply top inset inside their own header.
            val navTopPadding = if (currentDestinationId in fullBleedTopDestinations) {
                0
            } else {
                systemBars.top
            }

            // Bottom Navigation bar keeps its white surface full-bleed to the bottom edge while
            // padding its tab row cleanly above the gesture bar.
            binding.bottomNavWrapper.updatePadding(bottom = systemBars.bottom)

            val navBottomPadding = when {
                currentDestinationId in fullBleedBottomDestinations -> 0
                isRootTabVisible -> {
                    if (ime.bottom > 0) {
                        (ime.bottom - binding.bottomNavWrapper.height).coerceAtLeast(0)
                    } else {
                        0
                    }
                }

                else -> maxOf(systemBars.bottom, ime.bottom)
            }

            binding.navHostFragment.updatePadding(
                top = navTopPadding,
                bottom = navBottomPadding
            )
            insets
        }
    }

    private fun setupNavigation() {
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.navHostFragment) as NavHostFragment
        navController = navHostFragment.navController

        navController.addOnDestinationChangedListener { _, destination, _ ->
            hideCurrentKeyboard()
            if (!ensureAuthenticatedOrRedirect(destination.id)) {
                return@addOnDestinationChangedListener
            }

            currentDestinationId = destination.id

            updateSystemBarAppearance(
                isDarkStatusBar = destination.id in darkStatusBarDestinations,
                isDarkNavBar = destination.id in darkNavigationBarDestinations
            )
            updateCanvasBackground(destination.id)

            val isRootTab = destination.id in rootTabDestinations
            isRootTabVisible = isRootTab
            setBottomNavVisibility(isRootTab)
            if (isRootTab) {
                updateSelectedTabUi(destination.id)
            }
            ViewCompat.requestApplyInsets(binding.main)
        }

        // Session Guard: block restored back stack from savedInstanceState after process death
        ensureAuthenticatedOrRedirect(navController.currentDestination?.id)
    }

    private fun ensureAuthenticatedOrRedirect(destinationId: Int?): Boolean {
        if (destinationId == null || destinationId in publicAuthDestinations) return true
        if (sessionManager.isLoggedIn()) return true
        if (isRedirectingToLogin) return false

        isRedirectingToLogin = true
        try {
            isRootTabVisible = false
            setBottomNavVisibility(false)

            val navOptions = NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setPopUpTo(R.id.nav_graph, inclusive = true)
                .build()
            navController.navigate(R.id.loginFragment, null, navOptions)
        } finally {
            isRedirectingToLogin = false
        }
        return false
    }

    private fun updateSystemBarAppearance(
        isDarkStatusBar: Boolean,
        isDarkNavBar: Boolean = false
    ) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isDarkStatusBar
        controller.isAppearanceLightNavigationBars = !isDarkNavBar
    }

    /**
     * Background Hoisting: keeps static background bitmaps pinned in MainActivity.
     * - Same theme group: no animation or reload (zero overdraw / zero stutter).
     * - Different theme group (Wave <-> Botanical / Splash / Login): smooth 220ms FastOutSlowIn cross-fade.
     */
    private fun updateCanvasBackground(destinationId: Int) {
        val targetTheme = when (destinationId) {
            R.id.splashFragment, R.id.loginFragment -> CanvasTheme.NONE
            in waveDestinations -> CanvasTheme.WAVE
            in botanicalDestinations -> CanvasTheme.BOTANICAL
            else -> CanvasTheme.WAVE
        }

        val previousTheme = currentCanvasTheme
        if (previousTheme == targetTheme) return
        currentCanvasTheme = targetTheme

        val rootBgRes = if (targetTheme == CanvasTheme.NONE) {
            R.color.primary_forest
        } else {
            R.color.bg_canvas
        }
        binding.main.setBackgroundColor(ContextCompat.getColor(this, rootBgRes))

        val waveView = binding.ivBgWave
        val botanicalView = binding.ivBgBotanical

        waveView.animate().cancel()
        botanicalView.animate().cancel()

        // First destination render: snap cleanly without transition flicker
        if (previousTheme == null) {
            waveView.isVisible = targetTheme == CanvasTheme.WAVE
            waveView.alpha = if (targetTheme == CanvasTheme.WAVE) 1f else 0f

            botanicalView.isVisible = targetTheme == CanvasTheme.BOTANICAL
            botanicalView.alpha = if (targetTheme == CanvasTheme.BOTANICAL) 1f else 0f
            return
        }

        // Cross-fade Wave layer
        if (targetTheme == CanvasTheme.WAVE) {
            waveView.isVisible = true
            waveView.animate()
                .alpha(1f)
                .setDuration(220L)
                .setInterpolator(fastOutSlowIn)
                .start()
        } else if (waveView.isVisible) {
            waveView.animate()
                .alpha(0f)
                .setDuration(220L)
                .setInterpolator(fastOutSlowIn)
                .withEndAction {
                    if (currentCanvasTheme != CanvasTheme.WAVE) {
                        waveView.isVisible = false
                    }
                }
                .start()
        }

        // Cross-fade Botanical layer
        if (targetTheme == CanvasTheme.BOTANICAL) {
            botanicalView.isVisible = true
            botanicalView.animate()
                .alpha(1f)
                .setDuration(220L)
                .setInterpolator(fastOutSlowIn)
                .start()
        } else if (botanicalView.isVisible) {
            botanicalView.animate()
                .alpha(0f)
                .setDuration(220L)
                .setInterpolator(fastOutSlowIn)
                .withEndAction {
                    if (currentCanvasTheme != CanvasTheme.BOTANICAL) {
                        botanicalView.isVisible = false
                    }
                }
                .start()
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
            wrapper.translationY = 28f
            wrapper.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(200L)
                .setInterpolator(fastOutSlowIn)
                .start()
        } else {
            wrapper.animate()
                .alpha(0f)
                .translationY(28f)
                .setDuration(200L)
                .setInterpolator(fastOutSlowIn)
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

    private fun setupBottomNavigation() {
        binding.tabHome.setOnClickListener {
            it.performLightHaptic()
            navigateToTab(R.id.homeFragment)
        }
        binding.tabInventory.setOnClickListener {
            it.performLightHaptic()
            navigateToTab(R.id.inventoryFragment)
        }
        binding.tabCashierFab.setOnClickListener {
            it.performLightHaptic()
            navigateToTab(R.id.cashierFragment)
        }
        binding.tabCashierLabelArea.setOnClickListener {
            it.performLightHaptic()
            navigateToTab(R.id.cashierFragment)
        }
        binding.tabOrders.setOnClickListener {
            it.performLightHaptic()
            navigateToTab(R.id.ordersFragment)
        }
        binding.tabHistory.setOnClickListener {
            it.performLightHaptic()
            navigateToTab(R.id.historyFragment)
        }

        MotionHelper.attachPressScale(binding.tabCashierFab, scaleDown = 0.94f)
    }

    /**
     * Tab navigation driven by MaterialFadeThrough in each root Fragment.
     * Deliberately omits XML enter/exit anims to avoid double-animation clashes.
     */
    fun navigateToTab(destinationId: Int) {
        if (navController.currentDestination?.id == destinationId) return

        val navOptions = NavOptions.Builder()
            .setLaunchSingleTop(true)
            .setRestoreState(true)
            .setPopUpTo(R.id.homeFragment, inclusive = false, saveState = true)
            .build()

        navController.navigate(destinationId, null, navOptions)
    }

    private fun updateSelectedTabUi(activeId: Int) {
        val activeColor = ContextCompat.getColor(this, R.color.primary_forest)
        val inactiveColor = ContextCompat.getColor(this, R.color.nav_inactive)
        val activeFont = ResourcesCompat.getFont(this, R.font.plus_jakarta_sans_bold)
        val inactiveFont = ResourcesCompat.getFont(this, R.font.plus_jakarta_sans_semibold)

        val homeActive = activeId == R.id.homeFragment
        binding.ivTabHome.isSelected = homeActive
        binding.ivTabHome.setColorFilter(if (homeActive) activeColor else inactiveColor)
        binding.tvTabHome.setTextColor(if (homeActive) activeColor else inactiveColor)
        binding.tvTabHome.typeface = if (homeActive) activeFont else inactiveFont
        animateTabIndicator(binding.indicatorTabHome, homeActive)

        val inventoryActive = activeId == R.id.inventoryFragment
        binding.ivTabInventory.isSelected = inventoryActive
        binding.ivTabInventory.setColorFilter(if (inventoryActive) activeColor else inactiveColor)
        binding.tvTabInventory.setTextColor(if (inventoryActive) activeColor else inactiveColor)
        binding.tvTabInventory.typeface = if (inventoryActive) activeFont else inactiveFont
        animateTabIndicator(binding.indicatorTabInventory, inventoryActive)

        val cashierActive = activeId == R.id.cashierFragment
        binding.ivTabCashier.isSelected = cashierActive
        binding.tvTabCashier.setTextColor(if (cashierActive) activeColor else inactiveColor)
        binding.tvTabCashier.typeface = activeFont

        val ordersActive = activeId == R.id.ordersFragment
        binding.ivTabOrders.isSelected = ordersActive
        binding.ivTabOrders.setColorFilter(if (ordersActive) activeColor else inactiveColor)
        binding.tvTabOrders.setTextColor(if (ordersActive) activeColor else inactiveColor)
        binding.tvTabOrders.typeface = if (ordersActive) activeFont else inactiveFont
        animateTabIndicator(binding.indicatorTabOrders, ordersActive)

        val historyActive = activeId == R.id.historyFragment
        binding.ivTabHistory.isSelected = historyActive
        binding.ivTabHistory.setColorFilter(if (historyActive) activeColor else inactiveColor)
        binding.tvTabHistory.setTextColor(if (historyActive) activeColor else inactiveColor)
        binding.tvTabHistory.typeface = if (historyActive) activeFont else inactiveFont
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
                .setDuration(180L)
                .setInterpolator(fastOutSlowIn)
                .start()
        } else {
            if (indicator.visibility == View.VISIBLE) {
                indicator.animate()
                    .alpha(0f)
                    .scaleX(0.72f)
                    .setDuration(140L)
                    .setInterpolator(fastOutSlowIn)
                    .withEndAction { indicator.visibility = View.INVISIBLE }
                    .start()
            } else {
                indicator.visibility = View.INVISIBLE
            }
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (navController.currentDestination?.id) {
                    R.id.homeFragment -> {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastBackPressedAt <= DOUBLE_BACK_EXIT_WINDOW_MS) {
                            exitToast?.cancel()
                            finish()
                        } else {
                            lastBackPressedAt = now
                            exitToast?.cancel()
                            exitToast = Toast.makeText(
                                this@MainActivity,
                                R.string.back_press_exit_prompt,
                                Toast.LENGTH_SHORT
                            ).also { it.show() }
                        }
                    }

                    R.id.loginFragment, R.id.splashFragment -> {
                        finish()
                    }

                    else -> {
                        if (!navController.navigateUp()) {
                            finish()
                        }
                    }
                }
            }
        })
    }

    private fun hideCurrentKeyboard() {
        val focused = currentFocus ?: window.decorView
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(focused.windowToken, 0)
        currentFocus?.clearFocus()
    }

    override fun onDestroy() {
        exitToast?.cancel()
        exitToast = null
        super.onDestroy()
    }

    companion object {
        private const val DOUBLE_BACK_EXIT_WINDOW_MS = 2000L
    }
}
