package app.duoview

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.duoview.config.Config
import app.duoview.config.Side
import app.duoview.logic.CornerTapDetector
import app.duoview.settings.SettingsActivity
import app.duoview.ui.DividerView
import app.duoview.ui.NetworkWatcher
import app.duoview.ui.PaneView
import app.duoview.ui.SplitLayout

/**
 * Hauptansicht und Launcher: zwei Panes nebeneinander im Vollbild.
 * configChanges im Manifest verhindert, dass Drehen o. Ä. die Activity und damit die WebViews neu erzeugt.
 */
class MainActivity : AppCompatActivity(), PaneView.Host {

    private lateinit var config: Config
    private lateinit var split: SplitLayout
    private lateinit var divider: DividerView
    private lateinit var panes: Map<Side, PaneView>
    private lateinit var lastTouched: PaneView

    private val mainHandler = Handler(Looper.getMainLooper())
    private val cornerTaps = CornerTapDetector(requiredTaps = 5, windowMs = 3_000)
    private var network: NetworkWatcher? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        config = Config.of(this)
        config.ensureDefaults()

        val left = PaneView(this, Side.LEFT)
        val right = PaneView(this, Side.RIGHT)
        panes = mapOf(Side.LEFT to left, Side.RIGHT to right)
        panes.values.forEach { it.host = this }
        lastTouched = left

        divider = DividerView(this)
        split = SplitLayout(this, left, right, divider)
        split.onRatioCommitted = { percent -> config.setSplitPercent(percent) }
        setContentView(split)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Als Launcher nie verlassen: nur im zuletzt berührten Pane zurück.
                lastTouched.goBack()
            }
        })

        applyConfig()

        if (config.isFirstRun) {
            config.markFirstRunDone()
            if (panes.keys.all { config.pane(it).url.isEmpty() }) openSettings()
        }
    }

    override fun onStart() {
        super.onStart()
        panes.values.forEach { it.setActive(true) }
        network = NetworkWatcher(this) {
            if (config.reloadOnNetwork) panes.values.forEach { it.onNetworkAvailable() }
        }.also { it.start() }
    }

    override fun onResume() {
        super.onResume()
        // Änderungen aus den Einstellungen sofort übernehmen; lädt nur neu, was sich geändert hat.
        applyConfig()
        if (config.consumeReloadAll()) reloadAll()
        enterImmersive()
    }

    override fun onStop() {
        super.onStop()
        network?.stop()
        network = null
        panes.values.forEach { it.setActive(false) }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        panes.values.forEach { it.destroy() }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersive()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            val corner = (CORNER_DP * resources.displayMetrics.density).toInt()
            val width = window.decorView.width
            val inCorner = CornerTapDetector.isInTopRightCorner(ev.rawX, ev.rawY, width, corner)
            if (cornerTaps.onTap(ev.eventTime, inCorner)) openSettings()
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun applyConfig() {
        requestedOrientation = when (config.orientation) {
            "sensor_landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "sensor" -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            else -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        if (config.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val density = resources.displayMetrics.density
        split.lineWidthPx = (config.dividerWidthDp * density).toInt().coerceAtLeast(1)
        split.liveDrag = config.liveDrag
        split.setPercent(config.splitPercent)
        divider.lineColor = config.dividerColor

        val ui = config.paneUi()
        panes.forEach { (side, pane) -> pane.applyConfig(config.pane(side), ui) }
    }

    private fun enterImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // ---- PaneView.Host -------------------------------------------------------------------

    override fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun reloadAll() {
        panes.values.forEach { it.reload() }
    }

    override fun onPaneTouched(pane: PaneView) {
        lastTouched = pane
    }

    private val applyZoomRunnable = Runnable { applyConfig() }

    override fun onZoomChanged(side: Side, zoom: Int) {
        config.setZoom(side, zoom)
        // Entprellen: mehrere Tipps auf +/− führen zu einem einzigen Neuladen.
        mainHandler.removeCallbacks(applyZoomRunnable)
        mainHandler.postDelayed(applyZoomRunnable, 800)
    }

    companion object {
        private const val CORNER_DP = 72
    }
}
