package com.tahaur.cubelauncher.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.util.Log
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.ViewConfiguration
import com.tahaur.cubelauncher.camera.CameraController
import com.tahaur.cubelauncher.data.InstalledApp
import com.tahaur.cubelauncher.data.db.WorldBlockEntity
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Full-screen OpenGL ES 3.0 surface view hosting the 3D voxel launcher scene
 * and routing swipe, orbit, pinch-to-zoom, tap, double-tap, and move gestures to [VoxelRenderer].
 */
class VoxelGLSurfaceView(context: Context) : GLSurfaceView(context) {

    private val voxelRenderer: VoxelRenderer
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val density = resources.displayMetrics.density
    private val swipeUpMinDistancePx = 56f * density
    private val swipeUpOrbitDistancePx = 96f * density

    private var onSwipeUpInventory: (() -> Unit)? = null

    private var velocityTracker: VelocityTracker? = null
    private var downX: Float = 0.0f
    private var downY: Float = 0.0f
    private var lastTouchX: Float = 0.0f
    private var lastTouchY: Float = 0.0f
    private var lastEventTimeNanos: Long = 0L
    private var hasDragged: Boolean = false
    private var isMovingBlock: Boolean = false
    private var wasPinching: Boolean = false
    private var cumulativePinchScale: Float = 1.0f

    private val scaleGestureDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                wasPinching = true
                cumulativePinchScale = 1.0f
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor
                cumulativePinchScale *= factor
                val cum = cumulativePinchScale
                queueEvent { voxelRenderer.onPinchZoom(factor, cum) }
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (!wasPinching && !scaleGestureDetector.isInProgress) {
                    val tx = e.x
                    val ty = e.y
                    queueEvent { voxelRenderer.onSingleTap(tx, ty) }
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!wasPinching && !scaleGestureDetector.isInProgress) {
                    val tx = e.x
                    val ty = e.y
                    queueEvent { voxelRenderer.onDoubleTap(tx, ty) }
                }
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (voxelRenderer.isBuildMode && !wasPinching && !scaleGestureDetector.isInProgress) {
                    isMovingBlock = true
                    val lx = e.x
                    val ly = e.y
                    queueEvent {
                        val picked = voxelRenderer.onLongPressStart(lx, ly)
                        if (!picked) {
                            post { isMovingBlock = false }
                        }
                    }
                }
            }
        }
    )

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        voxelRenderer = VoxelRenderer()
        setRenderer(voxelRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun setInstalledApps(apps: List<InstalledApp>) {
        voxelRenderer.setInstalledApps(apps)
    }

    fun setWorldBlocks(blocks: List<WorldBlockEntity>) {
        voxelRenderer.worldBlocks = blocks
    }

    fun setBuildMode(enabled: Boolean) {
        if (!enabled) isMovingBlock = false
        queueEvent { voxelRenderer.setBuildMode(enabled) }
    }

    fun setCameraMode(mode: CameraController.Mode) {
        queueEvent { voxelRenderer.setCameraMode(mode) }
    }

    fun setOnCameraModeChangedListener(listener: (CameraController.Mode) -> Unit) {
        voxelRenderer.onCameraModeChanged = listener
    }

    fun setHeldHotbarItem(
        packageName: String?,
        isWidget: Boolean,
        spanX: Int = 1,
        spanY: Int = 1,
        spanZ: Int = 1
    ) {
        voxelRenderer.heldHotbarPackage = packageName
        voxelRenderer.heldHotbarIsWidget = isWidget
        voxelRenderer.heldSpanX = spanX
        voxelRenderer.heldSpanY = spanY
        voxelRenderer.heldSpanZ = spanZ
    }

    fun setWidgetDataProvider(provider: com.tahaur.cubelauncher.widgets.WidgetDataProvider) {
        voxelRenderer.widgetDataProvider = provider
    }

    fun setEnvironmentTheme(theme: com.tahaur.cubelauncher.data.prefs.EnvironmentTheme) {
        voxelRenderer.setEnvironmentTheme(theme)
    }

    fun setBaseplateWidth(width: Int) {
        queueEvent { voxelRenderer.setBaseplateWidth(width) }
    }

    fun recenterCamera() {
        queueEvent { voxelRenderer.recenterCamera() }
    }

    fun release() {
        queueEvent { voxelRenderer.release() }
    }

    override fun onPause() {
        Log.i("VoxelGL", "GLSurfaceView paused (render loop stopped)")
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        Log.i("VoxelGL", "GLSurfaceView resumed (render loop active)")
    }

    fun setBuildCallbacks(callbacks: VoxelRenderer.BuildCallbacks) {
        voxelRenderer.callbacks = callbacks
    }

    fun setOnSwipeUpInventoryListener(listener: () -> Unit) {
        onSwipeUpInventory = listener
    }

    fun performSnapHaptic() {
        post { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }

    fun performInvalidHaptic() {
        post {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            performHapticFeedback(constant)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleGestureDetector.onTouchEvent(event)
        if (!scaleGestureDetector.isInProgress && event.pointerCount == 1) {
            gestureDetector.onTouchEvent(event)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply {
                    addMovement(event)
                }
                downX = event.x
                downY = event.y
                lastTouchX = event.x
                lastTouchY = event.y
                lastEventTimeNanos = System.nanoTime()
                hasDragged = false
                isMovingBlock = false
                wasPinching = false
                cumulativePinchScale = 1.0f
                val tx = event.x
                val ty = event.y
                queueEvent { voxelRenderer.onTouchDown(tx, ty) }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                hasDragged = true
                wasPinching = true
                lastTouchX = event.x
                lastTouchY = event.y
                queueEvent { voxelRenderer.onTouchRelease() }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val liftedIndex = event.actionIndex
                val nextIndex = if (liftedIndex == 0) 1 else 0
                if (nextIndex < event.pointerCount) {
                    lastTouchX = event.getX(nextIndex)
                    lastTouchY = event.getY(nextIndex)
                }
                velocityTracker?.clear()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (scaleGestureDetector.isInProgress || event.pointerCount > 1) {
                    lastTouchX = event.x
                    lastTouchY = event.y
                    return true
                }

                if (isMovingBlock) {
                    val mx = event.x
                    val my = event.y
                    queueEvent { voxelRenderer.onMoveDrag(mx, my) }
                    return true
                }

                velocityTracker?.addMovement(event)
                if (!hasDragged && hypot(event.x - downX, event.y - downY) > touchSlop) {
                    hasDragged = true
                    queueEvent { voxelRenderer.onTouchRelease() }
                }
                val now = System.nanoTime()
                val dx = event.x - lastTouchX
                val dy = event.y - lastTouchY
                val dt = ((now - lastEventTimeNanos) / 1_000_000_000f).coerceIn(1f / 120f, 0.05f)
                lastTouchX = event.x
                lastTouchY = event.y
                lastEventTimeNanos = now
                if (hasDragged && !wasPinching && (dx != 0.0f || dy != 0.0f)) {
                    queueEvent { voxelRenderer.onDrag(dx, dy, dt) }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (isMovingBlock) {
                    isMovingBlock = false
                    velocityTracker?.recycle()
                    velocityTracker = null
                    queueEvent {
                        voxelRenderer.onTouchRelease()
                        voxelRenderer.onMoveDragEnd()
                    }
                    return true
                }

                queueEvent { voxelRenderer.onTouchRelease() }

                val totalDx = event.x - downX
                val totalDy = event.y - downY
                val wasDrag = hasDragged
                val pinched = wasPinching
                velocityTracker?.let { tracker ->
                    tracker.addMovement(event)
                    tracker.computeCurrentVelocity(1000)
                    val vx = tracker.xVelocity
                    val vy = tracker.yVelocity
                    tracker.recycle()
                    velocityTracker = null

                    val isTrackMode = voxelRenderer.currentCameraMode == CameraController.Mode.TRACK_1D
                    val isSwipeUp = !pinched && !scaleGestureDetector.isInProgress && if (isTrackMode) {
                        totalDy < -swipeUpMinDistancePx && abs(totalDy) > abs(totalDx) * 1.25f
                    } else {
                        vy < -1100f && totalDy < -swipeUpOrbitDistancePx && abs(totalDy) > abs(totalDx) * 1.5f
                    }

                    if (isSwipeUp) {
                        onSwipeUpInventory?.invoke()
                    } else if (wasDrag && !pinched && !scaleGestureDetector.isInProgress) {
                        queueEvent { voxelRenderer.onFling(vx) }
                    }
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (isMovingBlock) {
                    isMovingBlock = false
                    queueEvent { voxelRenderer.onMoveDragEnd() }
                }
                queueEvent { voxelRenderer.onTouchRelease() }
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
