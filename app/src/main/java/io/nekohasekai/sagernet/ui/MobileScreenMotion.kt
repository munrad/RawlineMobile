package app.rawline.mobile.ui

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.Activity
import android.content.Context
import android.os.Build
import android.transition.TransitionInflater
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.PopupWindow
import androidx.fragment.app.Fragment
import app.rawline.mobile.R

/** Screen changes: a soft rise, screens and windows alike. Material You moves as Android itself does. */
object MobileScreenMotion {
    /** Some phones hold an app at 60 Hz unless its window asks for the fastest mode of the screen. */
    fun fullFrameRate(window: android.view.Window) {
        @Suppress("DEPRECATION") val display = window.windowManager.defaultDisplay ?: return
        val mode = display.mode
        val fastest = display.supportedModes.filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }.maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = fastest.modeId }
    }

    /** For a popup window made in code. Material You opens it as its menus: out of the anchor. */
    fun animate(popup: PopupWindow, context: Context) {
        if (!MobileStyle.material) { popup.animationStyle = R.style.PopupMenuAnimation; return }
        popup.animationStyle = 0
        val inflater = TransitionInflater.from(context)
        popup.enterTransition = inflater.inflateTransition(R.transition.m3_menu_enter)
        popup.exitTransition = inflater.inflateTransition(R.transition.m3_menu_exit)
    }

    private var themeShot: android.graphics.Bitmap? = null
    /** A theme change recreates the whole screen: the old picture stays on top until the new one is ready, then fades. */
    fun holdForRecreate(activity: Activity, recreate: () -> Unit) {
        val window = activity.window
        val decor = window.decorView
        if (Build.VERSION.SDK_INT < 26 || decor.width == 0 || decor.height == 0) return recreate()
        val shot = android.graphics.Bitmap.createBitmap(decor.width, decor.height, android.graphics.Bitmap.Config.ARGB_8888)
        // The screen's real pixels: a software redraw fails on hardware bitmaps and misses what is mid-animation.
        android.view.PixelCopy.request(window, shot, { result ->
            if (result == android.view.PixelCopy.SUCCESS) themeShot = shot
            recreate()
        }, android.os.Handler(android.os.Looper.getMainLooper()))
    }
    fun fadeAfterRecreate(activity: Activity) {
        val shot = themeShot ?: return
        themeShot = null
        // The same screen comes back: no rise or scale over it.
        if (Build.VERSION.SDK_INT >= 34) activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
        else @Suppress("DEPRECATION") activity.overridePendingTransition(0, 0)
        val decor = activity.window.decorView as android.view.ViewGroup
        val cover = android.widget.ImageView(activity).apply { setImageBitmap(shot); scaleType = android.widget.ImageView.ScaleType.FIT_XY }
        decor.addView(cover, android.view.ViewGroup.LayoutParams(-1, -1))
        cover.postDelayed({ cover.animate().alpha(0f).setDuration(220).withEndAction { decor.removeView(cover) }.start() }, 260)
    }

    /** A screen inside the window moves as a new window does (the screen_soft animations), so every screen opens alike. */
    fun create(fragment: Fragment, nextAnim: Int): Animator? {
        val view = fragment.view ?: return null
        if (nextAnim !in listOf(R.anim.settings_enter, R.anim.settings_exit, R.anim.settings_pop_enter, R.anim.settings_pop_exit)) return null
        val dp = view.resources.displayMetrics.density
        if (MobileStyle.material) return systemMotion(view, nextAnim)
        fun alpha(from: Float, to: Float, ms: Long) = ObjectAnimator.ofFloat(view, View.ALPHA, from, to).setDuration(ms)
        fun scale(from: Float, to: Float, ms: Long) = listOf(ObjectAnimator.ofFloat(view, View.SCALE_X, from, to).setDuration(ms), ObjectAnimator.ofFloat(view, View.SCALE_Y, from, to).setDuration(ms))
        fun rise(from: Float, to: Float, ms: Long) = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, from * dp, to * dp).setDuration(ms)
        val parts: List<Animator> = when (nextAnim) {
            R.anim.settings_enter -> {
                view.alpha = 0f
                listOf(
                    alpha(0f, 1f, 160).apply { startDelay = 70 },
                    rise(16f, 0f, 200).apply { startDelay = 70 },
                ) + scale(.985f, 1f, 200).onEach { it.startDelay = 70 }
            }
            R.anim.settings_exit -> listOf(alpha(1f, 0f, 70))
            R.anim.settings_pop_enter -> {
                view.alpha = 0f
                listOf(alpha(0f, 1f, 160).apply { startDelay = 70 })
            }
            else -> listOf(alpha(1f, 0f, 70), rise(0f, 16f, 90))
        }
        parts.forEach { it.interpolator = AnimationUtils.loadInterpolator(view.context, android.R.interpolator.fast_out_slow_in) }
        return together(view, parts)
    }

    /** Android's activity_open_enter and its three siblings, for a screen inside a window: a 96 dp step sideways. */
    private fun systemMotion(view: View, nextAnim: Int): Animator {
        val step = 96 * view.resources.displayMetrics.density * if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1
        val entering = nextAnim == R.anim.settings_enter || nextAnim == R.anim.settings_pop_enter
        val aside = if (nextAnim == R.anim.settings_enter || nextAnim == R.anim.settings_pop_exit) step else -step
        // Already in sight under the back gesture.
        val shown = entering && view.getTag(R.id.back_preview) != null
        view.setTag(R.id.back_preview, null)
        val move = ObjectAnimator.ofFloat(view, View.TRANSLATION_X, if (entering && !shown) aside else view.translationX, if (entering) 0f else aside)
            .setDuration(450).apply { interpolator = MobileMotion.screen }
        // The windows of the system cover each other; these screens are see-through, so the old one leaves as the new one shows.
        val fade = ObjectAnimator.ofFloat(view, View.ALPHA, if (entering && !shown) 0f else 1f, if (entering) 1f else 0f)
            .setDuration(83).apply { interpolator = android.view.animation.LinearInterpolator(); startDelay = if (entering) 50 else 35 }
        if (entering && !shown) { view.alpha = 0f; view.translationX = aside }
        return together(view, listOf(move, fade))
    }

    private var titleMotion: android.animation.ValueAnimator? = null
    private var titleTarget: CharSequence? = null

    /** The title over a screen of [systemMotion] steps aside and changes with it, as if it were on that screen. */
    fun title(toolbar: androidx.appcompat.widget.Toolbar, text: CharSequence, forward: Boolean) {
        if (titleMotion != null && titleTarget == text) return
        titleMotion?.end()
        val label = (0 until toolbar.childCount).map(toolbar::getChildAt).firstOrNull { it is android.widget.TextView }
        if (!MobileStyle.material || !MobileMotion.enabled() || !toolbar.isLaidOut || label == null ||
            toolbar.title.isNullOrEmpty() || toolbar.title == text) { toolbar.title = text; return }
        val rtl = toolbar.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val step = 96 * toolbar.resources.displayMetrics.density * if (forward == rtl) -1 else 1
        titleTarget = text
        titleMotion = android.animation.ValueAnimator.ofFloat(0f, 450f).setDuration(450).apply {
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener {
                val ms = it.animatedValue as Float
                val moved = MobileMotion.screen.getInterpolation(ms / 450f)
                if (ms < 80f) {
                    label.alpha = 1f - ((ms - 35f) / 45f).coerceIn(0f, 1f); label.translationX = -step * moved
                } else {
                    if (toolbar.title != text) toolbar.title = text
                    label.alpha = ((ms - 80f) / 53f).coerceIn(0f, 1f); label.translationX = step * (1f - moved)
                }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    toolbar.title = text; label.alpha = 1f; label.translationX = 0f
                    titleMotion = null; titleTarget = null
                }
            })
            start()
        }
    }

    private fun together(view: View, parts: List<Animator>): Animator {
        MobileOrbArtwork.frozen = true
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        return AnimatorSet().apply {
            playTogether(parts)
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    MobileOrbArtwork.frozen = false
                    view.translationX = 0f; view.translationY = 0f; view.scaleX = 1f; view.scaleY = 1f; view.alpha = 1f
                    view.setLayerType(View.LAYER_TYPE_NONE, null)
                }
            })
        }
    }

    @Suppress("DEPRECATION")
    fun open(activity: Activity) {
        // Without an override the system moves the windows itself.
        if (MobileStyle.material) return
        val enter = R.anim.screen_soft_enter
        val exit = R.anim.screen_soft_exit
        val popEnter = R.anim.screen_soft_pop_enter
        val popExit = R.anim.screen_soft_pop_exit
        if (Build.VERSION.SDK_INT >= 34) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, enter, exit)
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, popEnter, popExit)
        } else activity.overridePendingTransition(enter, exit)
    }

    @Suppress("DEPRECATION")
    fun close(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 34 || MobileStyle.material) return
        activity.overridePendingTransition(R.anim.screen_soft_pop_enter, R.anim.screen_soft_pop_exit)
    }

    /**
     * Back from a screen inside a window. In Material You the screen follows the gesture as the system's windows do: it
     * shrinks to a rounded card over the one it returns to. [screens] gives both, or null for what has no preview.
     */
    class BackPreview(enabled: Boolean, private val screens: () -> Pair<View?, View?>, private val back: () -> Unit) :
        androidx.activity.OnBackPressedCallback(enabled) {
        private var top: View? = null
        private var under: View? = null
        private var plain: android.graphics.drawable.Drawable? = null
        private var amount = 0f

        override fun handleOnBackStarted(backEvent: androidx.activity.BackEventCompat) {
            if (!MobileStyle.material || !MobileMotion.enabled()) return
            clear()
            val (top, under) = screens()
            if (top == null || top.width == 0) return
            this.top = top; this.under = under; plain = top.background
            under?.visibility = View.VISIBLE
            if (under != null) top.background = android.graphics.drawable.ColorDrawable(MobilePalette.background)
            top.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, MobilePalette.cardDp * view.resources.displayMetrics.density * amount)
            }
            top.clipToOutline = true
        }

        override fun handleOnBackProgressed(backEvent: androidx.activity.BackEventCompat) {
            val top = top ?: return
            amount = MobileMotion.screen.getInterpolation(backEvent.progress)
            val away = if (backEvent.swipeEdge == androidx.activity.BackEventCompat.EDGE_LEFT) 1 else -1
            top.scaleX = 1f - .1f * amount; top.scaleY = top.scaleX
            // The card ends 8 dp from the edge it moves to.
            top.translationX = away * amount * (top.width * .05f - 8 * top.resources.displayMetrics.density)
            top.invalidateOutline()
        }

        override fun handleOnBackCancelled() {
            val top = top ?: return
            top.animate().scaleX(1f).scaleY(1f).translationX(0f).setDuration(200).withEndAction { clear() }.start()
        }

        override fun handleOnBackPressed() {
            // The screen leaves from where the finger let it go.
            under?.setTag(R.id.back_preview, true)
            top = null; under = null; plain = null; amount = 0f
            back()
        }

        private fun clear() {
            top?.apply {
                animate().cancel()
                scaleX = 1f; scaleY = 1f; translationX = 0f
                background = plain
                clipToOutline = false; outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            }
            // Hidden again only while it still lies behind another screen.
            under?.let { if (runCatching { androidx.fragment.app.FragmentManager.findFragment<Fragment>(it).isHidden }.getOrDefault(false)) it.visibility = View.GONE }
            top = null; under = null; plain = null; amount = 0f
        }
    }
}
