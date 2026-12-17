package de.techkev.duoview

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import de.techkev.duoview.config.Config
import de.techkev.duoview.config.Side
import de.techkev.duoview.logic.CornerTapDetector
import de.techkev.duoview.logic.ScreenOffTimer
import de.techkev.duoview.settings.SettingsActivity
import de.techkev.duoview.ui.DividerView
import de.techkev.duoview.ui.NetworkWatcher
import de.techkev.duoview.ui.PaneView
import de.techkev.duoview.ui.SplitLayout
import java.util.Locale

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
    private lateinit var clockBar: View

    private val mainHandler = Handler(Looper.getMainLooper())
    private val cornerTaps = CornerTapDetector(requiredTaps = 5, windowMs = 3_000)
    private var network: NetworkWatcher? = null
    private val screenOff = ScreenOffTimer()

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
        clockBar = layoutInflater.inflate(R.layout.view_clock_bar, null)
        setupClockFormats()
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(clockBar)
            addView(split, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Als Launcher nie verlassen: nur im zuletzt berührten Pane zurück.
                lastTouched.goBack()
            }
        })

        applyConfig()
        // Für die ganze Lebensdauer, nicht nur onStart/onStop: Beim Ausschalten wird die Activity gestoppt.
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        })

        if (config.isFirstRun) {
            config.markFirstRunDone()
            if (panes.keys.all { config.pane(it).url.isEmpty() }) openSettings()
        }
    }

    override fun onStart() {
        super.onStart()
        panes.values.forEach { it.setActive(true) }
        // Sticky-Broadcast: liefert den aktuellen Stand sofort, danach jede Änderung.
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::showBattery)
        network = NetworkWatcher(this) {
            if (config.reloadOnNetwork) panes.values.forEach { it.onNetworkAvailable() }
        }.also { it.start() }
    }

    override fun onResume() {
        super.onResume()
        // Änderungen aus den Einstellungen sofort übernehmen; lädt nur neu, was sich geändert hat.
        applyConfig()
        // DuoView ist wieder vorne: Home-Taste leitet ab jetzt wieder hierher um.
        if (config.fireLauncherAllowed) config.setFireLauncherAllowed(false)
        HomeRedirectService.onDuoViewShown()
        if (config.consumeReloadAll()) reloadAll()
        enterImmersive()
    }

    override fun onPause() {
        super.onPause()
        HomeRedirectService.onDuoViewHidden()
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(batteryReceiver)
        network?.stop()
        network = null
        panes.values.forEach { it.setActive(false) }
    }

    override fun onDestroy() {
        unregisterReceiver(screenReceiver)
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
        clockBar.visibility = if (config.clockBar) View.VISIBLE else View.GONE

        val ui = config.paneUi()
        panes.forEach { (side, pane) -> pane.applyConfig(config.pane(side), ui) }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = showBattery(intent)
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val now = SystemClock.elapsedRealtime()
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> screenOff.onScreenOff(now)
                // Nach längerem Aus sind WebSockets oft still abgerissen, ohne dass die Seite einen Fehler zeigt.
                Intent.ACTION_SCREEN_ON -> if (screenOff.onScreenOn(now) && config.reloadOnScreenOn) reloadAll()
            }
        }
    }

    private fun showBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val view = clockBar.findViewById<TextView>(R.id.battery)
        if (level < 0 || scale <= 0) {
            view.visibility = View.GONE
            return
        }
        val percent = level * 100 / scale
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        view.visibility = View.VISIBLE
        view.text = getString(R.string.battery_level, percent)
        // Rot, wenn der Akku bald leer ist und nicht lädt.
        val color = if (!charging && percent <= LOW_BATTERY_PERCENT) 0xFFFF6E6E.toInt() else 0xCCFFFFFF.toInt()
        view.setTextColor(color)
        val icon = getDrawable(if (charging) R.drawable.ic_battery_charging else R.drawable.ic_battery)?.mutate()
        val size = (16 * resources.displayMetrics.density).toInt()
        icon?.setBounds(0, 0, size, size)
        icon?.setTint(color)
        view.setCompoundDrawables(icon, null, null, null)
    }

    /** Formate nach Gerätesprache, z. B. „Mittwoch, 17. Dezember 2026“ und „17:45“. */
    private fun setupClockFormats() {
        val locale = Locale.getDefault()
        val date = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMMyyyy")
        val time = DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(this)) "Hm" else "hma")
        clockBar.findViewById<TextClock>(R.id.clock_date).apply {
            format12Hour = date
            format24Hour = date
        }
        clockBar.findViewById<TextClock>(R.id.clock_time).apply {
            format12Hour = time
            format24Hour = time
        }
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

    override fun onHandleMoved(side: Side, x: Int, y: Int) {
        config.setHandlePosition(side, x, y)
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
        private const val LOW_BATTERY_PERCENT = 15
    }
}
