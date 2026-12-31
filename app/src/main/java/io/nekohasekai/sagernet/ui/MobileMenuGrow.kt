package app.rawline.mobile.ui

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.transition.TransitionValues
import android.transition.Visibility
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/** Grows a popup out of its anchor, wherever that is: a window animation can only grow from a fixed corner. */
class MobileMenuGrow(context: Context, attrs: AttributeSet) : Visibility(context, attrs) {
    override fun onAppear(root: ViewGroup, view: View, start: TransitionValues?, end: TransitionValues?): Animator {
        // PopupWindow gives the anchor's place within the popup; without an anchor it grows from its top edge.
        val from = epicenter
        view.pivotX = if (from == null) view.width / 2f else (from.exactCenterX() - view.left).coerceIn(0f, view.width.toFloat())
        view.pivotY = if (from == null) 0f else (from.exactCenterY() - view.top).coerceIn(0f, view.height.toFloat())
        return ObjectAnimator.ofPropertyValuesHolder(view,
            PropertyValuesHolder.ofFloat(View.SCALE_X, .8f, 1f), PropertyValuesHolder.ofFloat(View.SCALE_Y, .8f, 1f))
    }
}
