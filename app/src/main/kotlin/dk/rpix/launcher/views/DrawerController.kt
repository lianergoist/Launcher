package dk.rpix.launcher.views

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator
import dk.rpix.launcher.helpers.DrawerMotion
import dk.rpix.launcher.helpers.DrawerState

/**
 * Owns one drawer that slides up over the home screen: its state (closed, dragging or open) and
 * the one animator that moves it. A new gesture or a new open or close cancels the running
 * animation, so two animations can never fight over the drawer, and a drawer let go half way
 * always comes to rest ([settle]).
 *
 * Before, "open" meant "its y is not the screen height", every open and close started another
 * animator that nobody cancelled, and closing without animation set y while one could still run,
 * which left drawers stuck half way or invisible (#105). Step 3.3 of the plan.
 */
class DrawerController(private val view: View, height: Int) {
    var state: DrawerState = DrawerState.Closed
        private set

    /** Open, opening, or under the finger: anything but closed. */
    val isExpanded: Boolean
        get() = state != DrawerState.Closed

    private var height = height
    private var animator: ValueAnimator? = null
    private var gestureStartY = 0f

    init {
        view.y = DrawerMotion.y(state, height)
    }

    /** Animates to open; [onEnd] runs once it is there, unless another move cancelled it. */
    fun open(duration: Long, onEnd: () -> Unit = {}) = animateTo(DrawerState.Open, duration, onEnd)

    fun close(duration: Long, onEnd: () -> Unit = {}) = animateTo(DrawerState.Closed, duration, onEnd)

    /** A finger went down. A tap leaves a running animation alone; only a drag takes over. */
    fun gestureStarted() {
        gestureStartY = view.y
    }

    /** The finger moved [dy] pixels from where the gesture started (down is positive). */
    fun dragBy(dy: Float) {
        if (animator?.isRunning == true) {
            // take the drawer over where the animation has brought it, without a jump
            animator?.cancel()
            gestureStartY = view.y - dy
        }
        state = DrawerMotion.dragged(gestureStartY, dy, height)
        view.y = DrawerMotion.y(state, height)
    }

    /** Where a drawer under the finger comes to rest, or null if it is not under the finger. */
    fun settleTarget(): DrawerState? =
        (state as? DrawerState.Dragging)?.let { DrawerMotion.settle(it) }

    /** The screen height changed, e.g. on rotation: the drawer keeps its state. */
    fun heightChanged(newHeight: Int) {
        if (newHeight == height) return
        height = newHeight
        animator?.cancel()
        view.y = DrawerMotion.y(state, height)
    }

    private fun animateTo(target: DrawerState, duration: Long, onEnd: () -> Unit) {
        animator?.cancel()
        state = target
        val endY = DrawerMotion.y(target, height)
        if (duration <= 0L || view.y == endY) {
            view.y = endY
            onEnd()
            return
        }

        animator = ValueAnimator.ofFloat(view.y, endY).apply {
            this.duration = duration
            interpolator = DecelerateInterpolator()
            addUpdateListener { view.y = it.animatedValue as Float }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) onEnd()
                }
            })
            start()
        }
    }
}
