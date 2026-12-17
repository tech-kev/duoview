package de.techkev.duoview

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import de.techkev.duoview.config.Config

/**
 * Fire OS lässt keinen fremden Standard-Launcher zu: Die Home-Taste öffnet immer den Fire-Launcher.
 * Diese Bedienungshilfe sieht nur Fensterwechsel des Fire-Launchers (Filter in accessibility_home.xml)
 * und holt DuoView zurück, sobald er erscheint.
 *
 * Nach der Home-Taste hält Android Activity-Starts von Apps 5 s zurück (stopAppSwitches). Ausgenommen
 * sind Starts durch die App, die gerade vorne ist. Deshalb tippt der Dienst das DuoView-Symbol im
 * Fire-Launcher an: Der Launcher startet DuoView sofort (gemessen rund 0,5 s).
 *
 * Kein eigener Start parallel zum Klick: Android würde ihn zurückhalten und nach dem Launcher-Start
 * doch noch ausführen. Dieser zweite Start auf die schon sichtbare Activity hinterlässt auf Fire OS ein
 * Standbild (SnapshotStartingWindow), das nie verschwindet. Deshalb startet der Dienst DuoView nur als
 * Rückfall selbst, wenn es nach dem Klick nicht vorne ist; dann deckt ein Overlay den Fire-Launcher
 * ab, bis der zurückgehaltene Start durchkommt.
 *
 * Ausnahme: Nach „Fire-Launcher öffnen“ ruht die Umleitung, bis DuoView wieder angezeigt wird.
 */
class HomeRedirectService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private var lastRedirect = 0L

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (event.packageName?.toString() != FIRE_LAUNCHER_PACKAGE) return
        val config = Config.of(this)
        if (!config.redirectHome || config.fireLauncherAllowed) return
        // Der Fire-Launcher meldet beim Aufbau mehrere Fensterwechsel; einmal umleiten reicht.
        val now = SystemClock.uptimeMillis()
        if (now - lastRedirect < 500) return
        lastRedirect = now
        handler.removeCallbacksAndMessages(FALLBACK_TOKEN)
        handler.removeCallbacksAndMessages(CLICK_RETRY_TOKEN)
        // Der Baum des Launchers ist beim ersten Ereignis evtl. noch nicht fertig: mehrmals versuchen.
        for (delay in CLICK_DELAYS_MS) {
            handler.postAtTime({
                if (clickDuoViewIcon()) {
                    handler.removeCallbacksAndMessages(CLICK_RETRY_TOKEN)
                    // Klick hat gegriffen: Rückfall nur, falls DuoView auch nach längerer Zeit nicht vorne ist.
                    scheduleFallback(SystemClock.uptimeMillis() + FALLBACK_AFTER_CLICK_MS)
                }
            }, CLICK_RETRY_TOKEN, now + delay)
        }
        scheduleFallback(now + FALLBACK_MS)
    }

    private fun scheduleFallback(atUptimeMs: Long) {
        handler.removeCallbacksAndMessages(FALLBACK_TOKEN)
        handler.postAtTime(::fallbackStart, FALLBACK_TOKEN, atUptimeMs)
    }

    /** Rückfall ohne Symbol-Klick: eigener Start, kommt nach Androids 5-s-Sperre durch. */
    private fun fallbackStart() {
        handler.removeCallbacksAndMessages(CLICK_RETRY_TOKEN)
        if (duoViewResumed) return
        val config = Config.of(this)
        if (!config.redirectHome || config.fireLauncherAllowed) return
        showOverlay()
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Umleitung zu DuoView fehlgeschlagen", t)
            removeOverlay()
        }
    }

    /** Tippt im Fire-Launcher das DuoView-Symbol an. true, wenn ein Klick ausgelöst wurde. */
    private fun clickDuoViewIcon(): Boolean {
        val label = getString(R.string.app_name)
        val roots = windows.mapNotNull { it.root }.ifEmpty { listOfNotNull(rootInActiveWindow) }
        for (root in roots) {
            if (root.packageName?.toString() != FIRE_LAUNCHER_PACKAGE) continue
            // Treffer enthalten auch abgeschnittene, nicht klickbare Bilder: nur klickbare, sichtbare
            // Knoten, die genau DuoView heißen („DuoView“ oder „DuoView, Element 1 von 2“).
            val target = root.findAccessibilityNodeInfosByText(label).firstOrNull { node ->
                val name = (node.text ?: node.contentDescription)?.toString().orEmpty()
                node.isClickable && node.isVisibleToUser && (name == label || name.startsWith("$label,"))
            } ?: continue
            if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        }
        return false
    }

    private fun showOverlay() {
        handler.removeCallbacks(removeOverlayRunnable)
        // Sicherheitsnetz, falls DuoView nicht erscheint: Overlay nie dauerhaft stehen lassen.
        handler.postDelayed(removeOverlayRunnable, OVERLAY_MAX_MS)
        if (overlay != null) return
        val view = LayoutInflater.from(this).inflate(R.layout.view_home_overlay, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // NOT_FOCUSABLE: Der Fire-Launcher bleibt aktives Fenster, damit sein Symbol erreichbar ist.
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.OPAQUE,
        )
        try {
            getSystemService(WindowManager::class.java).addView(view, params)
            overlay = view
        } catch (t: Throwable) {
            Log.w(TAG, "Overlay nicht möglich", t)
        }
    }

    private val removeOverlayRunnable = Runnable { removeOverlay() }

    private fun removeOverlay() {
        handler.removeCallbacks(removeOverlayRunnable)
        handler.removeCallbacksAndMessages(FALLBACK_TOKEN)
        handler.removeCallbacksAndMessages(CLICK_RETRY_TOKEN)
        val view = overlay ?: return
        overlay = null
        try {
            getSystemService(WindowManager::class.java).removeView(view)
        } catch (t: Throwable) {
            Log.w(TAG, "Overlay entfernen fehlgeschlagen", t)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        removeOverlay()
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DuoView"
        private const val OVERLAY_MAX_MS = 8_000L
        private val CLICK_DELAYS_MS = longArrayOf(0, 150, 400, 800)
        private const val FALLBACK_MS = 1_000L
        private const val FALLBACK_AFTER_CLICK_MS = 3_000L

        /** Rückfall-Start einer Umleitung. */
        private val FALLBACK_TOKEN = Any()

        /** Klickversuche einer Umleitung. */
        private val CLICK_RETRY_TOKEN = Any()
        const val FIRE_LAUNCHER_PACKAGE = "com.amazon.firelauncher"

        private var instance: HomeRedirectService? = null

        /** Ist MainActivity gerade im Vordergrund? Verhindert einen zweiten Start auf die sichtbare Activity. */
        private var duoViewResumed = false

        /** Von MainActivity.onResume: DuoView ist vorne, Overlay und Rückfall können weg. */
        fun onDuoViewShown() {
            duoViewResumed = true
            instance?.removeOverlay()
        }

        /** Von MainActivity.onPause. */
        fun onDuoViewHidden() {
            duoViewResumed = false
        }

        /** Ist die Bedienungshilfe in den Android-Einstellungen eingeschaltet? */
        fun isEnabled(context: Context): Boolean {
            val me = ComponentName(context, HomeRedirectService::class.java)
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
