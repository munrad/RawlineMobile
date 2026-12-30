package app.rawline.mobile.ui

import android.animation.ValueAnimator
import android.graphics.Path
import android.os.Build
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/** Material 3 Expressive motion, with the values of androidx's ExpressiveMotionTokens. */
object MobileMotion {
    /** For a duration instead of a spring: what moves or changes size, slightly past its place and back. */
    const val SPATIAL_MS = 500L
    val spatial: Interpolator = PathInterpolator(.38f, 1.21f, .22f, 1f)
    /** Android's own curve of a screen change (fast_out_extra_slow_in). */
    val screen: Interpolator = PathInterpolator(Path().apply {
        cubicTo(.05f, 0f, .133333f, .06f, .166666f, .4f)
        cubicTo(.208333f, .82f, .25f, 1f, 1f, 1f)
    })

    fun enabled() = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()

    /** The spring of buttons and rows under the finger. */
    fun fast(start: Float, onChange: () -> Unit) = Spring(start, .6f, 800f, onChange)
    /** The spring of a shape that turns into another, as in the system's loading indicator. */
    fun shape(start: Float, onChange: () -> Unit) = Spring(start, .6f, 200f, onChange)

    /** A number that springs to its target and keeps its speed when the target changes on the way. */
    class Spring(start: Float, damping: Float, stiffness: Float, private val onChange: () -> Unit) {
        var value = start
            private set
        private val animation = SpringAnimation(FloatValueHolder(start)).apply {
            spring = SpringForce(start).setDampingRatio(damping).setStiffness(stiffness)
            minimumVisibleChange = .004f
            addUpdateListener { _, now, _ -> value = now; onChange() }
        }
        val running get() = animation.isRunning

        fun to(target: Float) {
            if (enabled()) return animation.animateToFinalPosition(target)
            jump(target); onChange()
        }

        fun jump(target: Float) {
            animation.cancel()
            animation.setStartValue(target)
            value = target
        }
    }
}
