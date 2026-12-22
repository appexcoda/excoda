package app.excoda.ui.reader.alphatab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.SurfaceHolder
import android.view.SurfaceView
import app.excoda.ui.SpinnerMotion

@Suppress("ViewConstructor")
internal class OwnThreadSpinnerView(
    context: Context,
    private val backgroundColor: Int,
    private val spinnerColor: Int,
) : SurfaceView(context),
    SurfaceHolder.Callback,
    Runnable {

    @Volatile
    private var running = false
    private var worker: Thread? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var radiusPx = 0f
    private var strokeWidthPx = 0f

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val density = resources.displayMetrics.density
        strokeWidthPx = STROKE_WIDTH_DP * density
        radiusPx = (DIAMETER_DP * density - strokeWidthPx) / 2f
        paint.color = spinnerColor
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = strokeWidthPx
        running = true
        worker = Thread(this).also { it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        running = false
        worker?.interrupt()
        worker?.join()
        worker = null
    }

    override fun run() {
        val start = SystemClock.elapsedRealtime()
        while (running) {
            if (!drawOnce(start)) return
            if (!sleepFrame()) return
        }
    }

    private fun drawOnce(start: Long): Boolean {
        val canvas = try {
            holder.lockCanvas()
        } catch (_: Exception) {
            null
        } ?: return false
        val drew = try {
            drawFrame(canvas, start)
            true
        } catch (_: Exception) {
            false
        }
        val posted = try {
            holder.unlockCanvasAndPost(canvas)
            true
        } catch (_: Exception) {
            false
        }
        return drew && posted
    }

    private fun sleepFrame(): Boolean = try {
        Thread.sleep(FRAME_INTERVAL_MS)
        true
    } catch (_: InterruptedException) {
        false
    }

    private fun drawFrame(canvas: Canvas, start: Long) {
        canvas.drawColor(backgroundColor)
        val centerX = canvas.width / 2f
        val centerY = canvas.height / 2f
        val elapsed = (SystemClock.elapsedRealtime() - start).toDouble()
        val startAngle = SpinnerMotion.angleDegrees(elapsed).toFloat() - START_OFFSET_DEGREES
        canvas.drawArc(
            centerX - radiusPx,
            centerY - radiusPx,
            centerX + radiusPx,
            centerY + radiusPx,
            startAngle,
            SpinnerMotion.SWEEP_DEGREES.toFloat(),
            false,
            paint,
        )
    }

    private companion object {
        val DIAMETER_DP = SpinnerMotion.DIAMETER_DP.toFloat()
        val STROKE_WIDTH_DP = SpinnerMotion.STROKE_WIDTH_DP.toFloat()
        val FRAME_INTERVAL_MS = SpinnerMotion.FRAME_INTERVAL_MS
        val START_OFFSET_DEGREES = SpinnerMotion.START_OFFSET_DEGREES.toFloat()
    }
}
