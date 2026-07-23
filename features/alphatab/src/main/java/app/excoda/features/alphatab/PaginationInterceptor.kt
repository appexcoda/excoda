package app.excoda.features.alphatab

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

class PagingScrollViewWrapper @JvmOverloads constructor(
    context: Context,
    private val onLongPress: () -> Unit = {},
    private val onSwipe: (SwipeDirection) -> Unit = {},
) : FrameLayout(context) {

    var isAnnotationMode: Boolean = false
    var isPlaybackActive: Boolean = false

    @Suppress("RedundantOverride")
    override fun performClick(): Boolean {
        return super.performClick()
    }

    private var downX = 0f
    private var downY = 0f
    private val handler = Handler(Looper.getMainLooper())
    private var isLongPress = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val longPressRunnable = Runnable {
        isLongPress = true
        onLongPress()
    }

    companion object {
        private const val SWIPE_THRESHOLD = 100f
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (isAnnotationMode || isPlaybackActive) return false
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                isLongPress = false
                handler.postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (isLongPress) {
                    return true
                }
                val dx = abs(ev.x - downX)
                val dy = abs(ev.y - downY)
                if ((dx > touchSlop) || (dy > touchSlop)) {
                    handler.removeCallbacks(longPressRunnable)
                    if (dx > dy && dx > touchSlop) {
                        return true
                    }
                }
                return false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                return isLongPress
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (isAnnotationMode || isPlaybackActive) return false
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                isLongPress = false
                handler.postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(ev.x - downX) > touchSlop || abs(ev.y - downY) > touchSlop) {
                    handler.removeCallbacks(longPressRunnable)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                if (isLongPress) {
                    return true
                }

                val deltaX = ev.x - downX
                val deltaY = ev.y - downY

                val isHorizontalSwipe = abs(deltaX) > SWIPE_THRESHOLD && abs(deltaX) > abs(deltaY)
                if (isHorizontalSwipe) {
                    if (deltaX > 0) {
                        onSwipe(SwipeDirection.RIGHT)
                    } else {
                        onSwipe(SwipeDirection.LEFT)
                    }
                } else if (ev.action == MotionEvent.ACTION_UP) {
                    performClick()
                }
                return true
            }
        }
        return false
    }

    enum class SwipeDirection {
        LEFT, RIGHT
    }
}
