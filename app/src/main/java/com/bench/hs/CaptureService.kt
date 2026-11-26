package com.bench.hs

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import kotlin.math.max

class CaptureService : Service() {

    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        private const val CHANNEL = "bench_capture"
    }

    private val main = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    @Volatile private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var overlay: OverlayView? = null
    private var capW = 0
    private var capH = 0
    private var dpi = 0
    private var lastMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must run first: a foreground service has to call startForeground quickly.
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Capture", NotificationManager.IMPORTANCE_LOW))
        val note = Notification.Builder(this, CHANNEL)
            .setContentTitle("Bench Aim running")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()
        startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)

        val code = intent?.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data = intent?.getParcelableExtra<Intent>(EXTRA_DATA)
        if (code != Activity.RESULT_OK || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        teardown()
        val mp = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, main)
        projection = mp

        val t = HandlerThread("bench-capture").also { it.start() }
        thread = t
        val h = Handler(t.looper)
        handler = h

        dpi = resources.displayMetrics.densityDpi
        val (sw, sh) = screenSize()
        capW = max(1, sw / Config.CAPTURE_DIV)
        capH = max(1, sh / Config.CAPTURE_DIV)
        val r = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
        reader = r
        display = mp.createVirtualDisplay(
            "bench", capW, capH, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, h)
        r.setOnImageAvailableListener({ onFrame(it) }, h)

        addOverlay()
        return START_NOT_STICKY
    }

    private fun screenSize(): Pair<Int, Int> {
        val b = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        return b.width() to b.height()
    }

    private fun addOverlay() {
        if (!Config.espOn) return
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "No draw-over-apps permission, ESP is off", Toast.LENGTH_LONG).show()
            return
        }
        val v = OverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        lp.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        getSystemService(WindowManager::class.java).addView(v, lp)
        overlay = v
    }

    private fun rebuild(w: Int, h: Int) {
        val old = reader
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        r.setOnImageAvailableListener({ onFrame(it) }, handler)
        display?.resize(w, h, dpi)
        display?.surface = r.surface
        reader = r
        capW = w
        capH = h
        old?.close()
    }

    private fun onFrame(r: ImageReader) {
        if (r !== reader) return
        val img = try { r.acquireLatestImage() } catch (e: IllegalStateException) { null } ?: return
        try {
            val now = SystemClock.uptimeMillis()
            if (now - lastMs < Config.LOOP_MS) return
            lastMs = now

            val (sw, sh) = screenSize()
            val nw = max(1, sw / Config.CAPTURE_DIV)
            val nh = max(1, sh / Config.CAPTURE_DIV)
            if (nw != capW || nh != capH) {   // rotation or resize
                rebuild(nw, nh)
                return
            }

            val plane = img.planes[0]
            val buf = plane.buffer
            val rs = plane.rowStride
            val ps = plane.pixelStride
            val w = img.width
            val h = img.height
            if (ps != 4 || (h - 1).toLong() * rs + (w - 1).toLong() * 4 + 3 >= buf.limit()) return
            val px = IntArray(w * h)
            for (y in 0 until h) {
                val row = y * rs
                for (x in 0 until w) {
                    val i = row + x * 4
                    px[y * w + x] = ((buf.get(i).toInt() and 0xFF) shl 16) or
                        ((buf.get(i + 1).toInt() and 0xFF) shl 8) or
                        (buf.get(i + 2).toInt() and 0xFF)
                }
            }

            val raw = Detect.colourBoxes(
                px, w, h, Config.targetRgb, Config.tol, Config.DILATE_ITER,
                Config.MIN_BLOB_CELLS, (w * h * Config.MAX_MASK_FRAC).toInt(), Config.MAX_BOX_FRAC)
            val fx = sw.toFloat() / w
            val fy = sh.toFloat() / h
            val boxes = raw.map {
                Box((it.x1 * fx).toInt(), (it.y1 * fy).toInt(),
                    (it.x2 * fx).toInt(), (it.y2 * fy).toInt(), it.score)
            }
            val cx = sw / 2f
            val cy = sh / 2f
            val tgt = Detect.pickTarget(boxes, cx, cy)

            overlay?.update(if (Config.espOn) boxes else emptyList(), tgt)

            if (Config.aimOn && tgt != null) {
                val (dx, dy) = Detect.aimDelta(
                    tgt, cx, cy, Config.sens, Config.AIM_Y_FRAC, Config.MAX_STEP_PX)
                AimService.instance?.swipe(dx, dy, sw, sh)
            }
        } finally {
            img.close()
        }
    }

    private fun teardown() {
        reader = null   // late frames see this and return
        display?.release()
        display = null
        projection?.stop()
        projection = null
        thread?.quitSafely()
        thread = null
        handler = null
        overlay?.let {
            try { getSystemService(WindowManager::class.java).removeView(it) } catch (e: IllegalArgumentException) { }
        }
        overlay = null
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }
}
