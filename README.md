# DuoView

Android-App, die ein **Amazon Fire HD 8 (10. Gen, Fire OS 7 / Android 9)** zu einem festen Anzeigegerät für zwei Webseiten macht. Die beiden Seiten laufen im Querformat nebeneinander im Vollbild, getrennt durch einen verschiebbaren Balken. DuoView läuft als Launcher und erholt sich selbst von WLAN-Aussetzern, Server-Neustarts und abgestürzten WebView-Prozessen.

![Hauptansicht mit eingeblendeter Werkzeugleiste links](screenshots/hauptansicht-werkzeugleiste.png)

| Fehler mit automatischem Neuladen | Einstellungen |
|---|---|
| ![Fehler-Overlay](screenshots/fehler-overlay.png) | ![Einstellungen](screenshots/einstellungen.png) |

*Aufgenommen im Emulator mit Fire-HD-8-Profil (Android 9, 1280×800, 213 dpi) und zwei lokalen Testseiten.*

## Funktionen

- Zwei WebViews links/rechts, **Trennbalken** ziehbar (20–80 %), Doppeltipp = 50/50, Verhältnis wird gespeichert
- **Vollbild** (Immersive Sticky), Querformat, Bildschirm bleibt an
- **Werkzeugleiste pro Seite** über den kleinen Griff unten in der äußeren Ecke: Zurück, Vor, Neu laden, Neu laden ohne Cache, Startseite, Zoom −/+, Beide neu laden, Einstellungen. Modi: automatisch ausblenden, immer sichtbar, nie
- **Robust:** Auto-Reload bei Ladefehlern (5 s → 10 s → … → max. 60 s), bei HTTP 5xx und wenn das WLAN zurückkommt; optional periodischer Reload; abgestürzte Renderer werden neu aufgebaut statt die App zu crashen
- Optional pro Seite: selbstsignierte Zertifikate akzeptieren, HTTP-Basic-Auth, Desktop-Ansicht, Zoom, Textgröße
- Einstellungen auf Deutsch, optional mit **PIN**; Konfiguration als JSON exportieren/importieren
- **Ausbruch:** Fire-Launcher öffnen, Standard-Launcher ändern, Android-Einstellungen, App beenden
- Startet nach dem Booten von selbst (abschaltbar)

## Installieren

Fertige, signierte APK: unter [Releases](../../releases) die neueste `duoview-x.y.z.apk` herunterladen.

```bash
adb install -r duoview-1.0.0.apk
```

> Release- und Debug-APK sind unterschiedlich signiert. Wer von der einen zur anderen wechselt, muss vorher deinstallieren: `adb uninstall app.duoview`.

### Als Launcher setzen

```bash
adb shell cmd package set-home-activity app.duoview/.MainActivity
```

Danach führt die Home-Taste zu DuoView. Ohne adb geht es auch auf dem Tablet: Drückt man nach der Installation Home, bietet Android beide Launcher zur Auswahl an. Fire OS unterdrückt diese Auswahl aber oft, dann bleibt der adb-Weg. Auch ohne diesen Schritt startet DuoView nach dem Einschalten von selbst. Das übernimmt der Boot-Receiver, abschaltbar unter Einstellungen → Verhalten.

### Zurück zum Fire-Launcher

Auf dem Tablet: Einstellungen → System / Ausbruch → **Fire-Launcher öffnen** (einmalig) oder **Standard-Launcher ändern** (dauerhaft).

Per adb:

```bash
adb shell cmd package set-home-activity com.amazon.firelauncher/.Launcher
```

DuoView deaktiviert oder versteckt den Fire-Launcher nie.

## Notausgang

**5× schnell (innerhalb von 3 s) oben rechts in die Ecke tippen** öffnet die Einstellungen. Das funktioniert immer, auch wenn die Werkzeugleiste auf „nie“ steht.

PIN vergessen? `adb shell pm clear app.duoview` setzt die App komplett zurück, alle Einstellungen gehen dabei verloren.

## Bauen

Voraussetzungen: JDK 17+, Android-SDK (Platform 36). Pfad in `local.properties` (`sdk.dir=…`) oder `ANDROID_HOME`.

```bash
./gradlew test assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Release-Build lokal (Keystore über Umgebungsvariablen):

```bash
DUOVIEW_KEYSTORE_PATH=… DUOVIEW_KEYSTORE_PASSWORD=… DUOVIEW_KEY_ALIAS=… DUOVIEW_KEY_PASSWORD=… \
DUOVIEW_VERSION_NAME=1.0.0 ./gradlew assembleRelease
```

GitHub Actions baut bei jedem Push Tests und Debug-APK (als Artefakt). Bei einem Tag `v*` entsteht zusätzlich eine signierte Release-APK als GitHub-Release. Dafür braucht es die Secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` und `ANDROID_KEY_PASSWORD`.

### Aufbau

| Pfad | Inhalt |
|---|---|
| `logic/` | Reine Logik mit Unit-Tests: Teilungsrechnung, URL-Prüfung, Backoff, Eckentipp-Erkennung, PIN-Hash, Desktop-UA |
| `config/` | `ConfigSchema` (Schlüssel, Typen, Defaults), `ConfigJson` (Export/Import, getestet), `Config` (SharedPreferences) |
| `ui/` | `SplitLayout` + `DividerView` (Balken), `PaneView` (WebView, Leiste, Fehler/Retry), `NetworkWatcher` |
| `settings/` | Einstellungsseite (`PreferenceFragmentCompat`) mit PIN-Sperre |
| `MainActivity`, `BootReceiver` | Launcher-Activity und Autostart |

Fehlersuche auf dem Gerät: Die Debug-APK erlaubt Remote-Debugging der WebViews über `chrome://inspect` am PC (Tablet per USB mit adb).

## Checkliste für den Test auf dem Tablet

1. **Erster Start:** Einstellungen öffnen sich automatisch. Beide Adressen und Beschriftungen eintragen, zurück: Beide Seiten laden nebeneinander, ohne Status- und Navigationsleiste.
2. **Balken:** Ziehen ändert die Teilung (beim Loslassen), Doppeltipp setzt 50/50. Nach App-Neustart bleibt die Teilung erhalten. Optional „Live-Ziehen“ ausprobieren und schauen, ob es ruckelt.
3. **Werkzeugleiste:** Griff unten links bzw. rechts antippen. Zurück/Vor, Neu laden, Startseite und Zoom −/+ funktionieren. Die Leiste blendet sich nach 5 s aus.
4. **Live-Daten:** Beide Seiten bleiben über längere Zeit (Stunden) aktuell, die WebSockets laufen weiter.
5. **WLAN aus/an:** WLAN ausschalten, eine Seite neu laden → Fehler-Overlay mit Countdown. WLAN an → die Seite lädt sofort von selbst.
6. **Server-Neustart:** Planer- oder Waage-Server neu starten → Overlay → die Seite kommt automatisch zurück. Lädt die Seite nach dem Neustart nicht neu, „Regelmäßig neu laden“ aktivieren.
7. **Neustart des Tablets:** DuoView startet von selbst, mit und ohne gesetzten Launcher.
8. **Home-Taste** (wenn Launcher gesetzt): führt zu DuoView, offene Einstellungen schließen sich.
9. **Zurück-Taste:** navigiert in der zuletzt berührten Seite zurück und verlässt die App nie.
10. **Ausbruch:** Notausgang-Geste → Einstellungen → „Fire-Launcher öffnen“ und „Standard-Launcher ändern“ testen. PIN setzen, Einstellungen erneut öffnen → PIN wird abgefragt.
11. **Export/Import:** Konfiguration exportieren, eine Adresse ändern, wieder importieren.
