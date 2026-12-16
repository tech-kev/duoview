package app.duoview.settings

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.InputType
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.preference.EditTextPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreferenceCompat
import app.duoview.BuildConfig
import app.duoview.R
import app.duoview.config.Config
import app.duoview.config.ConfigImportException
import app.duoview.config.ConfigJson
import app.duoview.config.Keys
import app.duoview.config.Side
import app.duoview.logic.PinHasher
import app.duoview.logic.SplitMath
import app.duoview.logic.UrlCheck
import app.duoview.logic.UrlInput
import java.io.File

class SettingsFragment : PreferenceFragmentCompat() {

    private val config by lazy { Config.of(requireContext()) }

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) writeExport(uri)
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) readImport { requireContext().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)
        setupPages()
        setupLayout()
        setupConnections()
        setupData()
        setupPin()
        setupSystem()
    }

    // ---- Seiten --------------------------------------------------------------------------

    private fun setupPages() {
        for (side in Side.entries) {
            pref<EditTextPreference>(side.key(Keys.URL)).apply {
                setOnBindEditTextListener {
                    it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                    it.setSelection(it.text.length)
                }
                setSummaryProvider { p -> (p as EditTextPreference).text?.takeIf { it.isNotBlank() } ?: "Nicht eingestellt" }
                setOnPreferenceChangeListener { p, value -> validateUrl(p as EditTextPreference, value as String) }
            }
            pref<EditTextPreference>(side.key(Keys.LABEL)).setSummaryProvider { p ->
                (p as EditTextPreference).text?.takeIf { it.isNotBlank() } ?: "Keine (zeigt „${sideName(side)}“)"
            }
        }
        onClick("swap_panes") {
            config.swapPanes()
            Toast.makeText(requireContext(), "Seiten getauscht", Toast.LENGTH_SHORT).show()
            (activity as? SettingsActivity)?.reloadSettings()
        }
    }

    private fun validateUrl(pref: EditTextPreference, value: String): Boolean = when (val check = UrlInput.check(value)) {
        UrlCheck.Empty -> {
            if (value.isNotEmpty()) pref.text = ""
            value.isEmpty()
        }
        is UrlCheck.Valid -> {
            if (check.url == value) {
                true
            } else {
                pref.text = check.url // normalisiert speichern, z. B. mit ergänztem http://
                false
            }
        }
        is UrlCheck.Invalid -> {
            AlertDialog.Builder(requireContext())
                .setTitle("Ungültige Adresse")
                .setMessage(check.reason)
                .setPositiveButton(R.string.ok, null)
                .show()
            false
        }
    }

    // ---- Layout --------------------------------------------------------------------------

    private fun setupLayout() {
        onClick("split_reset") {
            config.setSplitPercent(SplitMath.DEFAULT_PERCENT)
            pref<SeekBarPreference>(Keys.SPLIT_PERCENT).value = SplitMath.DEFAULT_PERCENT
        }
    }

    // ---- Verbindung ----------------------------------------------------------------------

    private fun setupConnections() {
        for (side in Side.entries) {
            pref<SwitchPreferenceCompat>(side.key(Keys.ACCEPT_INSECURE_CERTS)).setOnPreferenceChangeListener { p, value ->
                if (value == true) {
                    AlertDialog.Builder(requireContext())
                        .setTitle("Zertifikatsprüfung abschalten?")
                        .setMessage("Die Seite ${sideName(side).lowercase()} akzeptiert dann jedes Zertifikat ihres Servers, " +
                            "auch gefälschte. Nur für eigene Server mit selbstsigniertem Zertifikat im Heimnetz verwenden.")
                        .setPositiveButton("Einschalten") { _, _ -> (p as SwitchPreferenceCompat).isChecked = true }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                    false
                } else {
                    true
                }
            }
            pref<EditTextPreference>(side.key(Keys.AUTH_USER)).setSummaryProvider { p ->
                (p as EditTextPreference).text?.takeIf { it.isNotBlank() } ?: "Keine Anmeldung"
            }
            pref<EditTextPreference>(side.key(Keys.AUTH_PASSWORD)).apply {
                setOnBindEditTextListener {
                    it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                }
                setSummaryProvider { p -> if ((p as EditTextPreference).text.isNullOrEmpty()) "Nicht gesetzt" else "••••••" }
            }
        }
    }

    // ---- Daten ---------------------------------------------------------------------------

    private fun setupData() {
        onClick("clear_cache") {
            try {
                WebView(requireContext()).apply {
                    clearCache(true)
                    destroy()
                }
                config.requestReloadAll()
                toast("Cache geleert")
            } catch (t: Throwable) {
                Log.w(TAG, "Cache leeren fehlgeschlagen", t)
                toast("Cache konnte nicht geleert werden: ${t.message}")
            }
        }
        onClick("clear_cookies") {
            confirm("Cookies und Speicher löschen?", "Anmeldungen und lokal gespeicherte Daten beider Seiten gehen verloren.") {
                try {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    WebStorage.getInstance().deleteAllData()
                    WebViewDatabase.getInstance(requireContext()).clearHttpAuthUsernamePassword()
                    config.requestReloadAll()
                    toast("Cookies und Speicher gelöscht")
                } catch (t: Throwable) {
                    Log.w(TAG, "Löschen fehlgeschlagen", t)
                    toast("Löschen fehlgeschlagen: ${t.message}")
                }
            }
        }
        onClick("export_config") {
            try {
                exportLauncher.launch("duoview-config.json")
            } catch (_: ActivityNotFoundException) {
                // Fire OS ohne Dateiauswahl: in den App-Ordner auf dem Gerätespeicher schreiben.
                val file = fallbackFile()
                runCatching { file.writeText(config.exportJson()) }
                    .onSuccess { toast("Gespeichert unter ${file.absolutePath}") }
                    .onFailure { toast("Export fehlgeschlagen: ${it.message}") }
            }
        }
        onClick("import_config") {
            try {
                importLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
            } catch (_: ActivityNotFoundException) {
                val file = fallbackFile()
                if (file.exists()) readImport { file.readText() } else toast("Keine Dateiauswahl verfügbar. Datei nach ${file.absolutePath} kopieren.")
            }
        }
    }

    private fun fallbackFile() = File(requireContext().getExternalFilesDir(null) ?: requireContext().filesDir, "duoview-config.json")

    private fun writeExport(uri: Uri) {
        try {
            requireContext().contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(config.exportJson()) }
            toast("Konfiguration exportiert")
        } catch (t: Throwable) {
            Log.w(TAG, "Export fehlgeschlagen", t)
            toast("Export fehlgeschlagen: ${t.message}")
        }
    }

    private fun readImport(read: () -> String?) {
        val result = try {
            ConfigJson.import(read() ?: throw ConfigImportException("Datei konnte nicht gelesen werden."))
        } catch (e: ConfigImportException) {
            toast(e.message ?: "Import fehlgeschlagen")
            return
        } catch (t: Throwable) {
            Log.w(TAG, "Import fehlgeschlagen", t)
            toast("Import fehlgeschlagen: ${t.message}")
            return
        }
        val message = buildString {
            append("${result.values.size} Einstellungen werden übernommen und ersetzen die aktuellen Werte.")
            if (result.warnings.isNotEmpty()) {
                append("\n\nÜbersprungen:\n")
                append(result.warnings.joinToString("\n") { "• $it" })
            }
        }
        confirm("Konfiguration importieren?", message) {
            config.importValues(result.values)
            toast("Konfiguration importiert")
            (activity as? SettingsActivity)?.reloadSettings()
        }
    }

    // ---- PIN -----------------------------------------------------------------------------

    private fun setupPin() {
        updatePinSummary()
        onClick("pin_set") { showSetPinDialog() }
        onClick("pin_remove") {
            config.setPinHash("")
            updatePinSummary()
            toast("PIN entfernt")
        }
    }

    private fun updatePinSummary() {
        findPreference<Preference>("pin_set")?.summary =
            if (config.hasPin) "PIN ist gesetzt – tippen zum Ändern" else "Aus – Einstellungen sind frei zugänglich"
        findPreference<Preference>("pin_remove")?.isEnabled = config.hasPin
    }

    private fun showSetPinDialog() {
        val ctx = requireContext()
        fun pinField(hint: String) = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            this.hint = hint
            setSingleLine()
        }
        val first = pinField("Neue PIN (4–12 Ziffern)")
        val second = pinField("PIN wiederholen")
        val pad = (20 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(first)
            addView(second)
        }
        AlertDialog.Builder(ctx)
            .setTitle("PIN festlegen")
            .setMessage("Vergessen? Dann hilft nur adb (siehe README).")
            .setView(layout)
            .setPositiveButton(R.string.ok) { _, _ ->
                val pin = first.text.toString()
                when {
                    !PinHasher.isValidPin(pin) -> toast("Die PIN muss aus 4 bis 12 Ziffern bestehen.")
                    pin != second.text.toString() -> toast("Die PINs stimmen nicht überein.")
                    else -> {
                        config.setPinHash(PinHasher.hash(pin))
                        updatePinSummary()
                        toast("PIN gesetzt")
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---- System / Ausbruch ---------------------------------------------------------------

    private fun setupSystem() {
        onClick("open_fire_launcher") { openFireLauncher() }
        findPreference<Preference>("change_launcher")?.summary =
            "Öffnet die Android-Auswahl für den Startbildschirm. Falls Fire OS sie nicht anbietet, per adb zurücksetzen:\n" +
                "adb shell cmd package set-home-activity $FIRE_LAUNCHER_PACKAGE/.Launcher"
        onClick("change_launcher") {
            if (!tryStart(Intent(Settings.ACTION_HOME_SETTINGS)) && !tryStart(Intent(Settings.ACTION_SETTINGS))) {
                toast("Keine passende Einstellungsseite gefunden")
            }
        }
        onClick("open_android_settings") {
            if (!tryStart(Intent(Settings.ACTION_SETTINGS))) toast("Android-Einstellungen nicht gefunden")
        }
        onClick("exit_app") {
            confirm("DuoView beenden?", "Beide Seiten werden geschlossen.") {
                requireActivity().finishAffinity()
                // Prozess beenden, damit auch die WebView-Renderer ihren Speicher freigeben.
                view?.postDelayed({ Process.killProcess(Process.myPid()) }, 300)
            }
        }
        findPreference<Preference>("version")?.summary = buildString {
            append("DuoView ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            WebView.getCurrentWebViewPackage()?.let { append("\nWebView: ${it.packageName} ${it.versionName}") }
        }
    }

    private fun openFireLauncher() {
        val explicit = Intent(Intent.ACTION_MAIN)
            .setComponent(ComponentName(FIRE_LAUNCHER_PACKAGE, "$FIRE_LAUNCHER_PACKAGE.Launcher"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (tryStart(explicit)) return
        val fallback = requireContext().packageManager.getLaunchIntentForPackage(FIRE_LAUNCHER_PACKAGE)
        if (fallback != null && tryStart(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) return
        toast("Fire-Launcher nicht gefunden")
    }

    private fun tryStart(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Start verweigert: $intent", e)
        false
    }

    // ---- Hilfen --------------------------------------------------------------------------

    private fun <T : Preference> pref(key: String): T = requireNotNull(findPreference(key)) { "Preference $key fehlt" }

    private fun onClick(key: String, action: () -> Unit) {
        findPreference<Preference>(key)?.setOnPreferenceClickListener {
            action()
            true
        }
    }

    private fun confirm(title: String, message: String, onOk: () -> Unit) {
        AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(R.string.ok) { _, _ -> onOk() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun toast(text: String) = Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show()

    private fun sideName(side: Side) = getString(if (side == Side.LEFT) R.string.side_left else R.string.side_right)

    private companion object {
        const val TAG = "DuoView"
        const val FIRE_LAUNCHER_PACKAGE = "com.amazon.firelauncher"
    }
}
