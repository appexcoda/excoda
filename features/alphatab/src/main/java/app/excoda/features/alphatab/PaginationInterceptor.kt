package app.excoda.features.alphatab

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.webkit.WebView
import kotlin.math.abs

class PaginationInterceptor(
    context: Context,
    private val onLongPress: () -> Unit,
    private val onSwipe: (SwipeDirection) -> Unit,
) : View.OnTouchListener {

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

    override fun onTouch(v: View, event: MotionEvent): Boolean {
        val webView = v as? WebView ?: return false

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                isLongPress = false
                handler.postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                    handler.removeCallbacks(longPressRunnable)
                }
                webView.onTouchEvent(event)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                if (isLongPress) {
                    return true
                }

                val deltaX = event.x - downX
                val deltaY = event.y - downY

                val isTap = abs(deltaX) < touchSlop && abs(deltaY) < touchSlop
                if (isTap) {
                    val downEvent = MotionEvent.obtain(event)
                    downEvent.action = MotionEvent.ACTION_DOWN
                    downEvent.setLocation(downX, downY)
                    webView.onTouchEvent(downEvent)
                    downEvent.recycle()

                    webView.onTouchEvent(event)
                    v.performClick()
                    return true
                }

                val isHorizontalSwipe = abs(deltaX) > SWIPE_THRESHOLD && abs(deltaX) > abs(deltaY)
                if (isHorizontalSwipe) {
                    if (deltaX > 0) {
                        onSwipe(SwipeDirection.RIGHT)
                    } else {
                        onSwipe(SwipeDirection.LEFT)
                    }
                    val cancelEvent = MotionEvent.obtain(event)
                    cancelEvent.action = MotionEvent.ACTION_CANCEL
                    webView.onTouchEvent(cancelEvent)
                    cancelEvent.recycle()
                    return true
                }

                webView.onTouchEvent(event)
                return true
            }
        }
        return false
    }

    enum class SwipeDirection {
        LEFT, RIGHT
    }
}
