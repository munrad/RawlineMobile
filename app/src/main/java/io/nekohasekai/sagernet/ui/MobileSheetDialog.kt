package app.rawline.mobile.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.graphics.Rect
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import com.google.android.material.bottomsheet.BottomSheetDialog

class MobileSheetDialog(context: Context) : BottomSheetDialog(context) {
    // The sheets drag from anywhere; their lists scroll through nested scrolling.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        window?.decorView?.let { MobileFeedback.onTouchDown(it, event) }
        return super.dispatchTouchEvent(event)
    }

    override fun dismiss() {
        closedAt = android.os.SystemClock.uptimeMillis()
        super.dismiss()
    }

    // Material 3's sheet draws in a little under the back gesture.
    private val backPreview = object : androidx.activity.OnBackPressedCallback(true) {
        private fun sheet() = findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        override fun handleOnBackProgressed(backEvent: androidx.activity.BackEventCompat) {
            if (!MobileStyle.material || !MobileMotion.enabled()) return
            sheet()?.apply {
                if (width == 0) return
                val amount = MobileMotion.screen.getInterpolation(backEvent.progress)
                pivotX = width / 2f; pivotY = height.toFloat()
                scaleX = 1f - 48 * resources.displayMetrics.density / width * amount
                scaleY = 1f - 24 * resources.displayMetrics.density / height * amount
            }
        }
        override fun handleOnBackCancelled() { sheet()?.animate()?.scaleX(1f)?.scaleY(1f)?.setDuration(200)?.start() }
        override fun handleOnBackPressed() {
            isEnabled = false
            onBackPressedDispatcher.onBackPressed()
            isEnabled = true
            // A sheet that Back cannot close stays, at its full size.
            if (isShowing) handleOnBackCancelled()
        }
    }
    init { onBackPressedDispatcher.addCallback(this, backPreview) }

    private fun scrollWithSheet(view: View) {
        if (view is android.widget.ScrollView || view is androidx.core.widget.NestedScrollView) {
            view.isNestedScrollingEnabled = true
            MobilePalette.showScrollIndicator(view)
        }
        if (view is android.view.ViewGroup) for (index in 0 until view.childCount) scrollWithSheet(view.getChildAt(index))
    }

    override fun onStart() {
        super.onStart()
        // AppCompat before 1.7 leaves the dialog's views without it.
        window?.decorView?.setViewTreeOnBackPressedDispatcherOwner(this)
        window?.let { MobileScreenMotion.fullFrameRate(it);MobileFocusRing.attach(it) }
        run {
            // Open or closed, nothing in between: a half-open sheet is what felt like it stopped short.
            behavior.skipCollapsed = true
            behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
            findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.let { scrollWithSheet(it) }
        }
        findViewById<android.view.View>(com.google.android.material.R.id.design_bottom_sheet)?.apply {
            background=GradientDrawable().apply {
                setColor(MobilePalette.frosted);cornerRadius=MobilePalette.cardDp*resources.displayMetrics.density
            }
            clipToOutline=true
            run {
                // Rounded on top only: the lower edge lies below the screen, with no line along it.
                val radius=MobilePalette.cardDp*resources.displayMetrics.density
                val frost=android.graphics.drawable.InsetDrawable(GradientDrawable().apply {
                    setColor(MobilePalette.frosted);cornerRadius=radius;if(!MobileStyle.material) setStroke(1,MobilePalette.outline)
                },0,0,0,-radius.toInt())
                // The behaviour puts its own grey, square-cornered shape back on every layout.
                addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                    if (view.background !== frost) { view.background=frost;view.backgroundTintList=null }
                }
            }
        }
        window?.let { window ->
            MobilePalette.veil(window)
            // Under the sheet: the theme's coloured bar would show as a stripe along the bottom.
            // Android 7 has only white buttons: on a light sheet they need a dark bar.
            window.navigationBarColor=when {
                android.os.Build.VERSION.SDK_INT < 26 && MobilePalette.light -> android.graphics.Color.BLACK
                MobileStyle.pastel || MobileStyle.material -> MobilePalette.frosted
                else -> MobilePalette.background
            }
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars=MobilePalette.light
            if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced=false
        }
        window?.setWindowAnimations(if (MobileStyle.material) app.rawline.mobile.R.style.MobileSheetMaterial else app.rawline.mobile.R.style.MobileSheetSoft)
    }

    companion object {
        /** When a sheet last closed: the tap that closes one must not also reach what lies under it. */
        var closedAt = 0L
            private set
    }
}
