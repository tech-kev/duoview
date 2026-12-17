package de.techkev.duoview.settings

import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import de.techkev.duoview.R
import de.techkev.duoview.config.Config
import de.techkev.duoview.logic.PinHasher

/** Einstellungen. Ist eine PIN gesetzt, wird sie vor dem Anzeigen abgefragt. */
class SettingsActivity : AppCompatActivity() {

    private var unlocked = false
    private var pinDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply { id = R.id.settings_container })
        supportActionBar?.apply {
            setTitle(R.string.settings_title)
            setDisplayHomeAsUpEnabled(true)
        }
        val config = Config.of(this)
        config.ensureDefaults()
        unlocked = savedInstanceState?.getBoolean(STATE_UNLOCKED) ?: !config.hasPin

        if (unlocked) {
            if (savedInstanceState == null) showSettings()
        } else {
            askPin(config)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_UNLOCKED, unlocked)
    }

    override fun onDestroy() {
        pinDialog?.dismiss()
        super.onDestroy()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun showSettings() {
        supportFragmentManager.beginTransaction()
            .replace(R.id.settings_container, SettingsFragment())
            .commit()
    }

    /** Lädt die Einstellungsseite neu, z. B. nach Import oder Seitentausch. */
    fun reloadSettings() = showSettings()

    private fun askPin(config: Config) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setSingleLine()
        }
        pinDialog = AlertDialog.Builder(this)
            .setTitle(R.string.pin_title)
            .setView(FrameLayout(this).apply {
                val pad = (20 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad / 2, pad, 0)
                addView(input)
            })
            .setCancelable(false)
            .setPositiveButton(R.string.ok) { _, _ ->
                if (PinHasher.verify(input.text.toString(), config.pinHash)) {
                    unlocked = true
                    showSettings()
                } else {
                    Toast.makeText(this, R.string.pin_wrong, Toast.LENGTH_SHORT).show()
                    askPin(config)
                }
            }
            .setNegativeButton(R.string.cancel) { _, _ -> finish() }
            .show()
    }

    private companion object {
        const val STATE_UNLOCKED = "unlocked"
    }
}
