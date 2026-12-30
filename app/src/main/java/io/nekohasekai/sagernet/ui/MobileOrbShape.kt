package app.rawline.mobile.ui

import android.graphics.Matrix
import android.graphics.Path
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import androidx.graphics.shapes.transformed

/**
 * The outline of the Material You connect button, from androidx's MaterialShapes: a circle while off, the loading
 * indicator's row of shapes while connecting, a slowly turning cookie once connected.
 */
class MobileOrbShape(changed: () -> Unit) {
    private var from = CIRCLE
    private var to = CIRCLE
    private var morph = Morph(CIRCLE, CIRCLE)
    private val progress = MobileMotion.shape(1f, changed)
    private var step = 0
    private var stepAge = 0f
    private var angle = 0f
    private val matrix = Matrix()

    /** Moves on by [dt] ms; true while there is more to draw. */
    fun advance(dt: Float, connected: Boolean, connecting: Boolean): Boolean {
        if (connecting) {
            stepAge += dt
            if (to === CIRCLE || stepAge >= STEP_MS) aim(LOADING[step % LOADING.size]) { step++; stepAge = 0f }
            angle = (angle + dt * 360f / LOADING_TURN_MS) % 360f
        } else {
            aim(if (connected) COOKIE else CIRCLE) { }
            if (connected) angle = (angle + dt * 360f / CONNECTED_TURN_MS) % 360f
        }
        return connected || connecting || progress.running
    }

    /** Without animations. */
    fun settle(connected: Boolean, connecting: Boolean) {
        from = if (connected || connecting) COOKIE else CIRCLE
        to = from
        morph = Morph(from, to)
        progress.jump(1f)
    }

    private inline fun aim(shape: RoundedPolygon, then: () -> Unit) {
        // A morph starts only from a finished shape: the one on the way is let through first.
        if (shape === to || progress.running && progress.value < .97f) return
        from = to; to = shape
        morph = Morph(from, to)
        progress.jump(0f); progress.to(1f)
        then()
    }

    fun outline(out: Path, cx: Float, cy: Float, radius: Float) {
        out.rewind()
        morph.toPath(progress.value, out)
        matrix.setScale(radius, radius)
        matrix.postRotate(angle)
        matrix.postTranslate(cx, cy)
        out.transform(matrix)
    }

    private companion object {
        const val STEP_MS = 650f
        const val LOADING_TURN_MS = 4666f
        const val CONNECTED_TURN_MS = 24_000f

        /** Centred on zero and reaching 1 from it, so that every shape turns round its middle at one size. */
        fun RoundedPolygon.fit(): RoundedPolygon {
            val reach = calculateBounds().maxOf { kotlin.math.abs(it) }
            return transformed(Matrix().apply { setScale(1f / reach, 1f / reach) })
        }
        fun star(points: Int, inner: Float, outerRounding: Float, innerRounding: Float = outerRounding) = RoundedPolygon.star(
            points, 1f, inner, CornerRounding(outerRounding), CornerRounding(innerRounding)).fit()
        fun oval(height: Float) = RoundedPolygon.circle(8)
            .transformed(Matrix().apply { setScale(1f, height); postRotate(-45f) }).fit()

        val CIRCLE = RoundedPolygon.circle(8)
        val COOKIE = star(9, .8f, .5f)
        val LOADING = listOf(
            star(10, .69f, .1f), // SoftBurst
            COOKIE,
            RoundedPolygon(5, 1f, 0f, 0f, CornerRounding(.34f)).fit(), // Pentagon
            oval(.8f), // Pill
            star(8, .8f, .15f), // Sunny
            star(4, .4f, .25f, .22f), // Cookie4Sided
            oval(.64f), // Oval
        )
    }
}
